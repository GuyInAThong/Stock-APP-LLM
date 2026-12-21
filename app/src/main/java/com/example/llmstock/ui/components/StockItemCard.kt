package com.example.llmstock.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.PinDrop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.llmstock.R
import com.example.llmstock.data.local.LocationEntity
import com.example.llmstock.data.local.SubLocationEntity
import com.example.llmstock.data.model.Category
import com.example.llmstock.data.model.ExpiryLevel
import com.example.llmstock.data.model.Item
import com.example.llmstock.data.model.expiryStatus
import com.example.llmstock.util.IsoDate
import com.example.llmstock.util.resolveImageModel
import java.io.File

/** What Coil should load for an item, or null when there is nothing loadable. See [resolveImageModel]. */
fun displayableImageModel(item: Item): Any? =
    resolveImageModel(item.imageUrl, item.onlineImageUrl) { File(it).exists() }
        ?.let { path -> File(path).takeIf { it.exists() } ?: path }

/**
 * One stock item with its three buttons: image and name enlarge the picture, a pin shows where it is,
 * a pencil opens the editor. Shared by the list screens and Home search so they cannot drift apart.
 */
@Composable
fun StockItemCard(
    item: Item,
    showLocation: Boolean,
    today: String,
    leadDays: Int,
    onEnlargeImage: () -> Unit,
    onShowLocation: () -> Unit,
    onEdit: () -> Unit,
    /** Used to resolve [item]'s location id to a display name; empty when not needed or not loaded yet. */
    locations: List<LocationEntity> = emptyList()
) {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp)
    ) {
        Row(
            modifier = Modifier.padding(12.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Image and name together are one button: they enlarge the picture.
            val imageModel = displayableImageModel(item)
            if (imageModel != null) {
                AsyncImage(
                    model = imageModel,
                    contentDescription = stringResource(R.string.item_enlarge_image),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onEnlargeImage)
                )
            } else {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.size(56.dp).clickable(onClick = onEnlargeImage)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.Inventory2,
                            contentDescription = stringResource(R.string.item_enlarge_image)
                        )
                    }
                }
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f).clickable(onClick = onEnlargeImage)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (item.isOutOfStock) {
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = stringResource(R.string.out_of_stock),
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                val metaParts = buildList {
                    if (showLocation) {
                        val loc = locations.firstOrNull { it.id == item.location }
                        if (loc != null) add(loc.name)
                    }
                    if (!item.category.isNullOrBlank()) {
                        add(
                            Category.categoryForStoredValue(item.category)
                                .localizedName(java.util.Locale.getDefault().language)
                        )
                    }
                    if (!item.barcode.isNullOrBlank()) add(item.barcode)
                }
                if (metaParts.isNotEmpty()) {
                    Text(
                        text = metaParts.joinToString(" • "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                val expiry = item.expiryStatus(today.ifBlank { IsoDate.today() }, leadDays)
                expiryStatusText(expiry)?.let { label ->
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (expiry.level == ExpiryLevel.EXPIRED) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.tertiary
                    )
                }
                Text(
                    text = "${stringResource(R.string.min_quantity)}: ${item.minQuantity}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (item.isOutOfStock) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = item.quantity.toString(),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (item.isOutOfStock) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.width(4.dp))
                IconButton(onClick = onShowLocation) {
                    Icon(Icons.Default.PinDrop, contentDescription = stringResource(R.string.item_show_location))
                }
                IconButton(onClick = onEdit) {
                    Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.item_edit_settings))
                }
            }
        }
    }
}

/** Shows the item picture at full width. Items without a picture say so instead of showing an empty box. */
@Composable
fun EnlargedImageDialog(item: Item, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(item.name) },
        text = {
            val imageModel = displayableImageModel(item)
            if (imageModel != null) {
                AsyncImage(
                    model = imageModel,
                    contentDescription = item.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth().height(320.dp).clip(RoundedCornerShape(12.dp))
                )
            } else {
                Text(
                    text = stringResource(R.string.no_image),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
        }
    )
}

/** Shows the room and, when it is set, the exact spot inside it. */
@Composable
fun ItemLocationDialog(
    item: Item,
    onDismiss: () -> Unit,
    locations: List<LocationEntity> = emptyList(),
    subLocations: List<SubLocationEntity> = emptyList()
) {
    val location = locations.firstOrNull { it.id == item.location }
    val subLocation = subLocations.firstOrNull { it.id == item.subLocation && it.locationId == location?.id }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.item_location_title)) },
        text = {
            Column {
                Text(item.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                Text(
                    text = location?.name ?: stringResource(R.string.sub_location_none),
                    style = MaterialTheme.typography.bodyLarge
                )
                Text(
                    text = subLocation?.name ?: stringResource(R.string.sub_location_none),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
        }
    )
}
