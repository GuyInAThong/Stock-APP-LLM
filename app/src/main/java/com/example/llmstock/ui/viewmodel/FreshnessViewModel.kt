package com.example.llmstock.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.llmstock.data.AppSettings
import com.example.llmstock.data.SettingsManager
import com.example.llmstock.data.model.Category
import com.example.llmstock.data.model.ExpiryStatus
import com.example.llmstock.data.model.FreshnessDefaults
import com.example.llmstock.data.model.Item
import com.example.llmstock.data.repository.StockRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** One category and its items, for the Settings freshness list. */
data class FreshnessGroup(val category: Category, val items: List<Item>)

/** Groups items by category (in the Stock screen's category order), items sorted by name. Empty groups are dropped. */
fun groupItemsForFreshness(items: List<Item>): List<FreshnessGroup> {
    val byKey = items.groupBy { Category.keyForStoredValue(it.category) }
    return Category.ALL.mapNotNull { category ->
        byKey[category.key]?.takeIf { it.isNotEmpty() }
            ?.let { FreshnessGroup(category, it.sortedBy { item -> item.name.lowercase() }) }
    }
}

/** Parses the text field for a period: blank or 0 clears it (use the category default), otherwise clamps to the maximum. */
fun parseFreshDaysInput(text: String): Int? =
    text.filter { it.isDigit() }.take(4).toIntOrNull()?.takeIf { it > 0 }?.coerceAtMost(FreshnessDefaults.MAX_DAYS)

/**
 * Parses the per-item warning window: blank clears it (use the global setting), otherwise clamps to the maximum.
 * Unlike a freshness period, 0 is meaningful here: it means "warn only on the day it expires".
 */
fun parseWarnDaysInput(text: String): Int? =
    text.filter { it.isDigit() }.take(2).toIntOrNull()?.coerceIn(0, ExpiryStatus.MAX_LEAD_DAYS)

@HiltViewModel
class FreshnessViewModel @Inject constructor(
    private val repository: StockRepository,
    private val settingsManager: SettingsManager
) : ViewModel() {

    val groups: StateFlow<List<FreshnessGroup>> = repository.getAllItems()
        .map(::groupItemsForFreshness)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val expiryLeadDays: StateFlow<Int> = settingsManager.expiryLeadDaysFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings.DEFAULT_EXPIRY_LEAD_DAYS)

    /** Null until loaded, so the category fields never start from an empty value that is not real. */
    val categoryDefaults: StateFlow<Map<String, Int>?> = settingsManager.categoryFreshDaysFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setCategoryFreshDays(categoryKey: String, text: String) {
        viewModelScope.launch { settingsManager.updateCategoryFreshDays(categoryKey, parseFreshDaysInput(text)) }
    }

    fun setFreshDays(itemId: String, text: String) {
        viewModelScope.launch { repository.setFreshDays(itemId, parseFreshDaysInput(text)) }
    }

    fun setWarnDays(itemId: String, text: String) {
        viewModelScope.launch { repository.setWarnDays(itemId, parseWarnDaysInput(text)) }
    }

    fun setAutoRestock(itemId: String, enabled: Boolean) {
        viewModelScope.launch { repository.setAutoRestock(itemId, enabled) }
    }

    fun setExpiryLeadDays(days: Int) {
        viewModelScope.launch { settingsManager.updateExpiryLeadDays(days) }
    }
}
