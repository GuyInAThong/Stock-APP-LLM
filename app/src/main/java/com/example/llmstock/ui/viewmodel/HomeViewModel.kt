package com.example.llmstock.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.llmstock.data.SettingsManager
import com.example.llmstock.data.local.LocationEntity
import com.example.llmstock.data.model.Category
import com.example.llmstock.data.model.DefaultLocations
import com.example.llmstock.data.model.ExpiryStatus
import com.example.llmstock.data.model.Item
import com.example.llmstock.data.repository.LocationRepository
import com.example.llmstock.data.repository.StockRepository
import com.example.llmstock.R
import com.example.llmstock.util.IsoDate
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LocationSummary(
    val location: LocationEntity,
    val totalCount: Int,
    val outOfStockCount: Int
)

data class HomeUiState(
    val locationSummaries: List<LocationSummary> = emptyList(),
    /** All user-defined rooms, so cards can resolve an item's location id to its display name. */
    val allLocations: List<LocationEntity> = emptyList(),
    /** Items with no matching room; shown as the synthetic "Undetermined" card when non-empty. */
    val undeterminedItems: List<Item> = emptyList(),
    val outOfStockCount: Int = 0,
    val totalItemsCount: Int = 0,
    val searchQuery: String = "",
    val searchResults: List<Item> = emptyList(),
    /** Expired or inside the warning window, soonest first. Shown above the rooms so it is seen first. */
    val useSoonItems: List<Item> = emptyList(),
    val expiryLeadDays: Int = ExpiryStatus.DEFAULT_LEAD_DAYS,
    /** Today as ISO text, carried in state so the cards and the filter agree on the same day. */
    val today: String = "",
    val isSyncing: Boolean = false,
    val syncMessage: UiMessage? = null,
    val hasB2Credentials: Boolean = false
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val repository: StockRepository,
    private val locationRepository: LocationRepository,
    settingsManager: SettingsManager
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    private val _isSyncing = MutableStateFlow(false)
    private val _syncMessage = MutableStateFlow<UiMessage?>(null)

    val uiState: StateFlow<HomeUiState> = combine(
        repository.getAllItems(),
        locationRepository.getLocations(),
        _searchQuery,
        combine(_isSyncing, _syncMessage, settingsManager.appSettingsFlow) { syncing, msg, settings ->
            Triple(syncing, msg, settings)
        }
    ) { items, locations, query, syncTriple ->
        val (isSyncing, syncMessage, settings) = syncTriple
        val activeIds = locations.map { it.id }.toSet()
        val summaries = locations.map { loc ->
            val locItems = items.filter { it.location == loc.id }
            LocationSummary(
                location = loc,
                totalCount = locItems.size,
                outOfStockCount = locItems.count { it.isOutOfStock }
            )
        }
        val undetermined = items.filter { DefaultLocations.isUndetermined(it.location, activeIds) }
        val trimmed = query.trim()
        val filtered = if (trimmed.isBlank()) {
            emptyList()
        } else {
            items.filter { item ->
                item.name.contains(trimmed, ignoreCase = true) ||
                    (item.barcode?.contains(trimmed, ignoreCase = true) == true) ||
                    Category.matches(item.category, trimmed)
            }
        }
        val today = IsoDate.today()
        val leadDays = settings.expiryLeadDays
        HomeUiState(
            locationSummaries = summaries,
            allLocations = locations,
            undeterminedItems = undetermined,
            outOfStockCount = items.count { it.isOutOfStock },
            totalItemsCount = items.size,
            searchQuery = query,
            searchResults = filtered,
            useSoonItems = items
                .filter { it.quantity > 0 && it.needsAttention(today, leadDays) }
                .sortedBySoonestExpiry(),
            expiryLeadDays = leadDays,
            today = today,
            isSyncing = isSyncing,
            syncMessage = syncMessage,
            hasB2Credentials = settings.hasB2Credentials
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState()
    )

    fun onSearchQueryChange(query: String) {
        _searchQuery.value = query
    }

    fun triggerSync() {
        if (_isSyncing.value) return
        viewModelScope.launch {
            _isSyncing.value = true
            _syncMessage.value = null
            _syncMessage.value = repository.syncWithBackblaze().toUiMessage()
            _isSyncing.value = false
        }
    }

    fun clearSyncMessage() {
        _syncMessage.value = null
    }
}
