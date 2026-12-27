package com.example.llmstock.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Badge
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.llmstock.R
import com.example.llmstock.data.local.LocationEntity
import com.example.llmstock.data.model.Item
import com.example.llmstock.ui.components.EnlargedImageDialog
import com.example.llmstock.ui.components.ItemLocationDialog
import com.example.llmstock.ui.components.StockItemCard
import com.example.llmstock.data.model.DefaultLocations
import com.example.llmstock.ui.viewmodel.HomeViewModel
import com.example.llmstock.ui.viewmodel.LocationSummary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onNavigateToLocation: (LocationEntity) -> Unit,
    onNavigateToUndetermined: () -> Unit,
    onNavigateToAddItem: (LocationEntity?, String?) -> Unit,
    onNavigateToEditItem: (String) -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToUseSoon: () -> Unit,
    onNavigateToVoiceAdd: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    val resources = LocalResources.current
    LaunchedEffect(uiState.syncMessage) {
        val msg = uiState.syncMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg.text(resources))
            viewModel.clearSyncMessage()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                title = {
                    Column {
                        // titleMedium (20sp), not the theme's 32sp titleLarge, so the name and the
                        // item count keep room for the sync and settings actions beside them.
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = pluralStringResource(R.plurals.total_items_count, uiState.totalItemsCount, uiState.totalItemsCount),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.triggerSync() }, enabled = !uiState.isSyncing) {
                        if (uiState.isSyncing) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.Sync, contentDescription = stringResource(R.string.sync_now))
                        }
                    }
                    IconButton(onClick = onNavigateToSettings) {
                        Icon(Icons.Default.Settings, contentDescription = stringResource(R.string.settings))
                    }
                }
            )
        },
        floatingActionButton = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                SmallFloatingActionButton(onClick = onNavigateToVoiceAdd) {
                    Icon(Icons.Default.Mic, contentDescription = stringResource(R.string.voice_add))
                }
                Spacer(Modifier.height(12.dp))
                FloatingActionButton(onClick = { onNavigateToAddItem(null, null) }) {
                    Icon(Icons.Default.Add, contentDescription = stringResource(R.string.add_item))
                }
            }
        }
    ) { innerPadding ->
        HomeContent(
            uiState = uiState,
            onSearchQueryChange = viewModel::onSearchQueryChange,
            onNavigateToLocation = onNavigateToLocation,
            onNavigateToUndetermined = onNavigateToUndetermined,
            onNavigateToEditItem = onNavigateToEditItem,
            onNavigateToUseSoon = onNavigateToUseSoon,
            modifier = Modifier.padding(innerPadding)
        )
    }
}

@Composable
private fun HomeContent(
    uiState: com.example.llmstock.ui.viewmodel.HomeUiState,
    onSearchQueryChange: (String) -> Unit,
    onNavigateToLocation: (LocationEntity) -> Unit,
    onNavigateToUndetermined: () -> Unit,
    onNavigateToEditItem: (String) -> Unit,
    onNavigateToUseSoon: () -> Unit,
    modifier: Modifier = Modifier
) {
    var itemToEnlarge by remember { mutableStateOf<Item?>(null) }
    var itemToLocate by remember { mutableStateOf<Item?>(null) }

    itemToEnlarge?.let { target ->
        EnlargedImageDialog(item = target, onDismiss = { itemToEnlarge = null })
    }
    itemToLocate?.let { target ->
        ItemLocationDialog(
            item = target,
            onDismiss = { itemToLocate = null },
            locations = uiState.allLocations
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(vertical = 12.dp)
    ) {
        item {
            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = onSearchQueryChange,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(28.dp),
                placeholder = { Text(stringResource(R.string.search_hint)) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (uiState.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchQueryChange("") }) {
                            Icon(Icons.Default.Clear, contentDescription = null)
                        }
                    }
                },
                singleLine = true
            )
        }
        if (uiState.searchQuery.isNotBlank()) {
            if (uiState.searchResults.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.no_items_found),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                }
            } else {
                items(uiState.searchResults, key = { it.id }) { item ->
                    // The same card as the list screens, so search offers the identical three buttons.
                    StockItemCard(
                        item = item,
                        showLocation = true,
                        today = uiState.today,
                        leadDays = uiState.expiryLeadDays,
                        onEnlargeImage = { itemToEnlarge = item },
                        onShowLocation = { itemToLocate = item },
                        onEdit = { onNavigateToEditItem(item.id) },
                        locations = uiState.allLocations
                    )
                }
            }
        } else {
            if (uiState.useSoonItems.isNotEmpty()) {
                // One entry that opens the full list, rather than every item inline: the list screen
                // already has search, filters and the per-item buttons.
                item(key = "use_soon_card") {
                    UseSoonCard(
                        count = uiState.useSoonItems.size,
                        soonestName = uiState.useSoonItems.first().name,
                        onClick = onNavigateToUseSoon
                    )
                }
                item(key = "rooms_header") {
                    Text(
                        text = stringResource(R.string.rooms),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
            items(uiState.locationSummaries, key = { it.location.id }) { summary ->
                LocationCard(summary = summary, onClick = { onNavigateToLocation(summary.location) })
            }
            if (uiState.undeterminedItems.isNotEmpty()) {
                item(key = "undetermined_card") {
                    UndeterminedCard(count = uiState.undeterminedItems.size, onClick = onNavigateToUndetermined)
                }
            }
        }
    }
}

/** Opens the "Use soon" list. Shows the count and the most urgent name so it is useful at a glance. */
@Composable
private fun UseSoonCard(count: Int, soonestName: String, onClick: () -> Unit) {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier.padding(20.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.WarningAmber,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onError
                        )
                    }
                }
                Spacer(Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.use_soon),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = pluralStringResource(R.plurals.use_soon_count, count, count),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = soonestName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Icon(Icons.Default.ChevronRight, contentDescription = null)
        }
    }
}

@Composable
private fun UndeterminedCard(count: Int, onClick: () -> Unit) {
    val icon: ImageVector = Icons.Default.Inventory2
    ElevatedCard(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier.padding(20.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondary)
                    }
                }
                Spacer(Modifier.width(16.dp))
                Column {
                    Text(
                        text = stringResource(R.string.location_undetermined),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        pluralStringResource(R.plurals.items_count, count, count),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Icon(Icons.Default.ChevronRight, contentDescription = null)
        }
    }
}

@Composable
private fun LocationCard(summary: LocationSummary, onClick: () -> Unit) {
    // Rooms are user-defined now; every room gets the same neutral icon.
    val icon: ImageVector = Icons.Default.Inventory2
    ElevatedCard(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    ) {
        Row(
            modifier = Modifier.padding(20.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary)
                    }
                }
                Spacer(Modifier.width(16.dp))
                Column {
                    Text(
                        text = summary.location.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        pluralStringResource(R.plurals.items_count, summary.totalCount, summary.totalCount),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (summary.outOfStockCount > 0) {
                Badge(containerColor = MaterialTheme.colorScheme.error) {
                    Text(text = summary.outOfStockCount.toString(), modifier = Modifier.padding(horizontal = 4.dp))
                }
            } else {
                Icon(Icons.Default.ChevronRight, contentDescription = null)
            }
        }
    }
}
