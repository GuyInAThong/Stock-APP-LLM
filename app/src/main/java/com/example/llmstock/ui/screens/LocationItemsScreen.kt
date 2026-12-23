package com.example.llmstock.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.llmstock.R
import com.example.llmstock.data.local.LocationEntity
import com.example.llmstock.data.model.Category
import com.example.llmstock.data.model.Item
import com.example.llmstock.data.model.ExpiryLevel
import com.example.llmstock.data.model.expiryStatus
import com.example.llmstock.data.model.DefaultLocations
import com.example.llmstock.ui.components.EnlargedImageDialog
import com.example.llmstock.ui.components.ItemLocationDialog
import com.example.llmstock.ui.components.StockItemCard
import com.example.llmstock.ui.viewmodel.ExpiryFilter
import com.example.llmstock.ui.viewmodel.LocationItemsViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocationItemsScreen(
    onNavigateBack: () -> Unit,
    onNavigateToEditItem: (String) -> Unit,
    onNavigateToAddItem: (LocationEntity?) -> Unit,
    onNavigateToCategory: (String) -> Unit = {},
    onNavigateToCategories: () -> Unit = {},
    viewModel: LocationItemsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var itemToEnlarge by remember { mutableStateOf<Item?>(null) }
    var itemToLocate by remember { mutableStateOf<Item?>(null) }

    val title = when {
        uiState.isShoppingListMode -> stringResource(R.string.shopping_list)
        uiState.isUseSoonMode -> stringResource(R.string.use_soon)
        uiState.isUndeterminedMode -> stringResource(R.string.location_undetermined)
        uiState.selectedCategory != null -> uiState.selectedCategory!!.localizedName(java.util.Locale.getDefault().language)
        uiState.location != null -> uiState.location!!.name
        else -> stringResource(R.string.items)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                // The theme's titleLarge is 32sp, which cut long category names ("Conservas e
                // embalados") down to an ellipsis. 20sp fits those on one line, with a second
                // line available for anything longer.
                title = {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = if (uiState.selectedCategory != null) onNavigateToCategories else onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { onNavigateToAddItem(uiState.location) }) {
                Icon(Icons.Default.Add, contentDescription = stringResource(R.string.add_item))
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = viewModel::onSearchQueryChange,
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                placeholder = { Text(stringResource(R.string.search_hint)) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (uiState.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { viewModel.onSearchQueryChange("") }) {
                            Icon(Icons.Default.Clear, contentDescription = null)
                        }
                    }
                },
                singleLine = true
            )

            FlowRow(
                modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FilterChip(
                    selected = uiState.expiryFilter == ExpiryFilter.USE_SOON,
                    onClick = { viewModel.setExpiryFilter(ExpiryFilter.USE_SOON) },
                    label = { Text(stringResource(R.string.use_soon)) }
                )
                FilterChip(
                    selected = uiState.expiryFilter == ExpiryFilter.EXPIRED,
                    onClick = { viewModel.setExpiryFilter(ExpiryFilter.EXPIRED) },
                    label = { Text(stringResource(R.string.expired_only)) }
                )
                if (!uiState.isShoppingListMode) {
                    FilterChip(
                        selected = uiState.showOnlyOutOfStock,
                        onClick = viewModel::toggleOutOfStockFilter,
                        label = { Text(stringResource(R.string.out_of_stock)) }
                    )
                }
            }

            if (uiState.categories.isNotEmpty()) {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(vertical = 8.dp)) {
                    items(uiState.categories, key = { it.first.key }) { (category, count) ->
                        ElevatedCard(
                            onClick = { onNavigateToCategory(category.key) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(24.dp)
                        ) {
                            Row(Modifier.fillMaxWidth().padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Category, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(16.dp))
                                Text(category.localizedName(java.util.Locale.getDefault().language), modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                                Text(count.toString(), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            } else if (uiState.items.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = stringResource(R.string.no_items_found),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(vertical = 8.dp)
                ) {
                    items(uiState.items, key = { it.id }) { item ->
                        StockItemCard(
                            item = item,
                            showLocation = uiState.isShoppingListMode,
                            today = uiState.today,
                            leadDays = uiState.expiryLeadDays,
                            onEnlargeImage = { itemToEnlarge = item },
                            onShowLocation = { itemToLocate = item },
                            onEdit = { onNavigateToEditItem(item.id) },
                            locations = uiState.allLocations
                        )
                    }
                }
            }
        }
    }

    itemToEnlarge?.let { target ->
        EnlargedImageDialog(item = target, onDismiss = { itemToEnlarge = null })
    }

    itemToLocate?.let { target ->
        ItemLocationDialog(
            item = target,
            onDismiss = { itemToLocate = null },
            locations = uiState.allLocations,
            subLocations = uiState.allSubLocations
        )
    }
}
