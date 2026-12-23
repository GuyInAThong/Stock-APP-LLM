package com.example.llmstock.ui.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.llmstock.data.SettingsManager
import com.example.llmstock.data.local.LocationEntity
import com.example.llmstock.data.model.Category
import com.example.llmstock.data.model.DefaultLocations
import com.example.llmstock.data.model.ExpiryLevel
import com.example.llmstock.data.model.ExpiryStatus
import com.example.llmstock.data.model.expiryStatus
import com.example.llmstock.data.model.soonestExpiryDate
import com.example.llmstock.data.model.Item
import com.example.llmstock.data.repository.LocationRepository
import com.example.llmstock.data.repository.StockRepository
import com.example.llmstock.util.IsoDate
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class LocationItemsUiState(
    val location: LocationEntity? = null,
    /** All user-defined rooms/spots, so cards and the location dialog can show names, not ids. */
    val allLocations: List<LocationEntity> = emptyList(),
    val allSubLocations: List<com.example.llmstock.data.local.SubLocationEntity> = emptyList(),
    val isShoppingListMode: Boolean = false,
    val isUseSoonMode: Boolean = false,
    val isUndeterminedMode: Boolean = false,
    val items: List<Item> = emptyList(),
    val categories: List<Pair<Category, Int>> = emptyList(),
    val selectedCategory: Category? = null,
    val searchQuery: String = "",
    val showOnlyOutOfStock: Boolean = false,
    val expiryFilter: ExpiryFilter = ExpiryFilter.NONE,
    val expiryLeadDays: Int = ExpiryStatus.DEFAULT_LEAD_DAYS,
    /** Today as ISO text; carried in state so cards and filters agree and tests can supply a fixed day. */
    val today: String = ""
)

/** True for items that are expired or inside the warning window. */
fun Item.needsAttention(today: String, leadDays: Int): Boolean =
    when (expiryStatus(today, leadDays).level) {
        ExpiryLevel.EXPIRED, ExpiryLevel.TODAY, ExpiryLevel.SOON -> true
        ExpiryLevel.OK, ExpiryLevel.NONE -> false
    }

/** True only for stock that is already past its date. "Expires today" is not yet expired. */
fun Item.isExpired(today: String): Boolean =
    expiryStatus(today).level == ExpiryLevel.EXPIRED

/**
 * Which expiry filter the list is showing. The two are mutually exclusive: asking for "expired"
 * while "use soon" is on would be ambiguous, so picking one clears the other.
 */
enum class ExpiryFilter { NONE, USE_SOON, EXPIRED }

/** Result of tapping [tapped] while [current] is active: the same chip clears, a different one replaces. */
fun toggledExpiryFilter(current: ExpiryFilter, tapped: ExpiryFilter): ExpiryFilter =
    if (current == tapped) ExpiryFilter.NONE else tapped

/**
 * Sort key for "soonest first": items with a usable date come first, ordered by date; the rest keep name order.
 * Stable, so equal dates stay alphabetical (the source list is already name-sorted).
 */
fun List<Item>.sortedBySoonestExpiry(): List<Item> =
    sortedWith(compareBy<Item>({ it.soonestExpiryDate == null }, { it.soonestExpiryDate.orEmpty() }))

@HiltViewModel
class LocationItemsViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: StockRepository,
    private val locationRepository: LocationRepository,
    private val settingsManager: SettingsManager
) : ViewModel() {

    private val locationArg: String = savedStateHandle.get<String>("location") ?: ""
    private val isShoppingListMode: Boolean = locationArg.equals("OUT_OF_STOCK", ignoreCase = true)
    /** The "Use soon" list: every room, pre-filtered to stock that needs attention. */
    private val isUseSoonMode: Boolean = locationArg.equals("USE_SOON", ignoreCase = true)
    private val isUndeterminedMode: Boolean = locationArg.equals("UNDETERMINED", ignoreCase = true)
    private val locationIdArg: String? =
        if (isShoppingListMode || isUseSoonMode || isUndeterminedMode) null
        else locationArg.substringBefore("?").takeIf { it.isNotBlank() }
    private val selectedCategory: Category? = savedStateHandle.get<String>("category")?.let(Category::byKey)

    private val _searchQuery = MutableStateFlow("")
    private val _showOnlyOutOfStock = MutableStateFlow(false)
    // The "Use soon" list opens already filtered; elsewhere no expiry filter is on by default.
    private val _expiryFilter = MutableStateFlow(
        if (isUseSoonMode) ExpiryFilter.USE_SOON else ExpiryFilter.NONE
    )
    private val sourceFlow = when {
        isShoppingListMode -> repository.getOutOfStockItems()
        locationIdArg != null -> repository.getItemsByLocation(locationIdArg)
        else -> repository.getAllItems()
    }

    val uiState: StateFlow<LocationItemsUiState> = combine(
        sourceFlow,
        _searchQuery,
        _showOnlyOutOfStock,
        _expiryFilter,
        settingsManager.expiryLeadDaysFlow,
        locationRepository.getLocations(),
        locationRepository.getSubLocations()
    ) { flows ->
        @Suppress("UNCHECKED_CAST")
        val items = flows[0] as List<Item>
        val query = flows[1] as String
        val onlyOutOfStock = flows[2] as Boolean
        val expiryFilter = flows[3] as ExpiryFilter
        val leadDays = flows[4] as Int
        @Suppress("UNCHECKED_CAST")
        val allLocations = flows[5] as List<LocationEntity>
        @Suppress("UNCHECKED_CAST")
        val allSubLocations = flows[6] as List<com.example.llmstock.data.local.SubLocationEntity>
        val parsedLocation = allLocations.firstOrNull { it.id == locationIdArg }
        val activeIds = allLocations.map { it.id }.toSet()
        val trimmed = query.trim()
        val today = IsoDate.today()
        fun matchesExpiry(item: Item): Boolean = when (expiryFilter) {
            ExpiryFilter.NONE -> true
            ExpiryFilter.USE_SOON -> item.needsAttention(today, leadDays)
            ExpiryFilter.EXPIRED -> item.isExpired(today)
        }
        val filtered = items.filter { item ->
            if (isUndeterminedMode && !DefaultLocations.isUndetermined(item.location, activeIds)) return@filter false
            val matchesQuery = trimmed.isBlank() ||
                item.name.contains(trimmed, ignoreCase = true) ||
                (item.barcode?.contains(trimmed, ignoreCase = true) == true) ||
                Category.matches(item.category, trimmed)
            val matchesStock = !onlyOutOfStock || item.isOutOfStock
            matchesQuery && matchesStock && matchesExpiry(item) &&
                (selectedCategory == null || Category.keyForStoredValue(item.category) == selectedCategory.key)
        }.let { if (expiryFilter == ExpiryFilter.NONE) it else it.sortedBySoonestExpiry() }
        val categoryCounts = if (parsedLocation != null && selectedCategory == null) {
            items.filter { item ->
                val queryMatches = trimmed.isBlank() || item.name.contains(trimmed, true) || item.barcode?.contains(trimmed, true) == true || Category.matches(item.category, trimmed)
                val stockMatches = !onlyOutOfStock || item.isOutOfStock
                queryMatches && stockMatches && matchesExpiry(item)
            }.mapNotNull { item ->
                Category.keyForStoredValue(item.category)?.let(Category::byKey)?.let { it to 1 }
            }.groupBy({ it.first }, { it.second }).map { (category, counts) -> category to counts.size }
                .sortedBy { it.first.nameEn }
        } else emptyList()
        LocationItemsUiState(
            location = parsedLocation,
            allLocations = allLocations,
            allSubLocations = allSubLocations,
            isShoppingListMode = isShoppingListMode,
            isUseSoonMode = isUseSoonMode,
            isUndeterminedMode = isUndeterminedMode,
            items = filtered,
            categories = categoryCounts,
            selectedCategory = selectedCategory,
            searchQuery = query,
            showOnlyOutOfStock = onlyOutOfStock,
            expiryFilter = expiryFilter,
            expiryLeadDays = leadDays,
            today = today
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = LocationItemsUiState(
            location = null,
            isShoppingListMode = isShoppingListMode,
            isUseSoonMode = isUseSoonMode,
            isUndeterminedMode = isUndeterminedMode,
            expiryFilter = _expiryFilter.value
        )
    )

    fun onSearchQueryChange(query: String) {
        _searchQuery.value = query
    }

    fun toggleOutOfStockFilter() {
        _showOnlyOutOfStock.value = !_showOnlyOutOfStock.value
    }

    /** Turns a filter on, or off again when it is already the active one. */
    fun setExpiryFilter(filter: ExpiryFilter) {
        _expiryFilter.value = toggledExpiryFilter(_expiryFilter.value, filter)
    }

}
