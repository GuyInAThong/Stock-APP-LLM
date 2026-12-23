package com.example.llmstock.ui.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.llmstock.data.SettingsManager
import com.example.llmstock.data.recipe.Recipe
import com.example.llmstock.data.recipe.RecipeMatch
import com.example.llmstock.data.recipe.RecipeMatcher
import com.example.llmstock.data.recipe.StarterRecipes
import com.example.llmstock.data.recipe.plannedShoppingItems
import com.example.llmstock.data.repository.StockRepository
import com.example.llmstock.util.IsoDate
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class RecipeDetailUiState(
    val match: RecipeMatch? = null,
    val today: String = "",
    /** After "add missing to shopping list": how many new items were created (0 = all already there). */
    val addedToShopping: Int? = null,
    /** After cooking: how many units were taken from stock. */
    val removedUnits: Int? = null
)

/** Opening a recipe never changes stock; only [addMissingToShoppingList] and a confirmed [cook] write. */
@HiltViewModel
class RecipeDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: StockRepository,
    settingsManager: SettingsManager
) : ViewModel() {
    private val recipe: Recipe? = StarterRecipes.ALL.firstOrNull { it.id == savedStateHandle.get<String>("recipeId") }
    private val addedToShopping = MutableStateFlow<Int?>(null)
    private val removedUnits = MutableStateFlow<Int?>(null)

    val uiState: StateFlow<RecipeDetailUiState> = combine(
        repository.getAllItems(),
        settingsManager.recipePreferencesFlow,
        settingsManager.expiryLeadDaysFlow,
        addedToShopping,
        removedUnits
    ) { items, prefs, leadDays, added, removed ->
        val today = IsoDate.today()
        RecipeDetailUiState(
            match = recipe?.let { RecipeMatcher.match(it, items, today, prefs, leadDays) },
            today = today,
            addedToShopping = added,
            removedUnits = removed
        )
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RecipeDetailUiState())

    fun addMissingToShoppingList(language: String) {
        val match = uiState.value.match ?: return
        viewModelScope.launch {
            val planned = plannedShoppingItems(match.missingIngredientIds, repository.getAllItems().first(), language)
            planned.forEach { repository.insertItem(it) }
            addedToShopping.value = planned.size
        }
    }

    /**
     * Takes one unit from each item in [itemIds], called only from the confirmation dialog. [batchChoices] holds the
     * batch picked for items with several sources (null value = the undated units); other items use
     * [StockRepository.removeOneUnit].
     */
    fun cook(itemIds: List<String>, batchChoices: Map<String, String?>) {
        viewModelScope.launch {
            var count = 0
            itemIds.forEach { id ->
                val before = repository.getItemById(id) ?: return@forEach
                val after = if (id in batchChoices) repository.removeUnitFromBatch(id, batchChoices[id])
                else repository.removeOneUnit(id)
                if (after != null && after.quantity < before.quantity) count++
            }
            removedUnits.value = count
        }
    }

    fun clearMessages() {
        addedToShopping.value = null
        removedUnits.value = null
    }
}
