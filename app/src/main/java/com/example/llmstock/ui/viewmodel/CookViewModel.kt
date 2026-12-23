package com.example.llmstock.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.llmstock.data.SettingsManager
import com.example.llmstock.data.model.Item
import com.example.llmstock.data.recipe.Allergen
import com.example.llmstock.data.recipe.Diet
import com.example.llmstock.data.recipe.IngredientCatalog
import com.example.llmstock.data.recipe.MatchState
import com.example.llmstock.data.recipe.Recipe
import com.example.llmstock.data.recipe.RecipeMatch
import com.example.llmstock.data.recipe.RecipeMatcher
import com.example.llmstock.data.recipe.RecipePreferences
import com.example.llmstock.data.recipe.StarterRecipes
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

private val recipeSearchTerms: Map<String, List<String>> by lazy {
    StarterRecipes.ALL.associate { recipe ->
        val terms = (listOf(recipe.nameEn, recipe.namePt) +
            recipe.ingredients.mapNotNull { IngredientCatalog.byId(it.ingredientId) }
                .flatMap { listOf(it.nameEn, it.namePt) })
            .map(IngredientCatalog::normalize)
            .filter { it.isNotEmpty() }
        recipe.id to terms
    }
}

/** True when [query] is blank or appears in the recipe name (either language) or one of its ingredient names. */
fun Recipe.matchesQuery(query: String): Boolean {
    val q = IngredientCatalog.normalize(query)
    if (q.isBlank()) return true
    val cached = recipeSearchTerms[id]
    if (cached != null) return cached.any { it.contains(q) }
    val names = listOf(nameEn, namePt) + ingredients.mapNotNull { IngredientCatalog.byId(it.ingredientId) }
        .flatMap { listOf(it.nameEn, it.namePt) }
    return names.any { IngredientCatalog.normalize(it).contains(q) }
}

fun <T> Set<T>.toggled(value: T): Set<T> = if (value in this) this - value else this + value

/**
 * Items the cook dialog offers: for each ingredient the recipe can use, the unexpired matched item that expires
 * first (so cooking uses up the oldest stock), each item once.
 */
fun RecipeMatch.cookCandidates(today: String): List<Item> =
    ingredients.filter { it.state == MatchState.AVAILABLE || it.state == MatchState.PARTIAL }
        .mapNotNull { m -> m.items.filter { it.quantity > 0 && !it.isExpired(today) }.sortedBySoonestExpiry().firstOrNull() }
        .distinctBy { it.id }

data class CookUiState(
    val matches: List<RecipeMatch> = emptyList(),
    /** Recipes hidden by an allergy or a diet, so the screen can say why the list is shorter. */
    val hiddenCount: Int = 0,
    val query: String = "",
    val prefs: RecipePreferences = RecipePreferences(),
    val isLoading: Boolean = false
)

@HiltViewModel
class CookViewModel @Inject constructor(
    repository: StockRepository,
    settingsManager: SettingsManager
) : ViewModel() {
    private val query = MutableStateFlow("")

    private val rankedAll = combine(
        repository.getAllItems(),
        settingsManager.recipePreferencesFlow,
        settingsManager.expiryLeadDaysFlow
    ) { items, prefs, leadDays ->
        RecipeMatcher.rank(StarterRecipes.ALL, items, IsoDate.today(), prefs, leadDays) to prefs
    }.flowOn(Dispatchers.Default)

    val uiState: StateFlow<CookUiState> = combine(rankedAll, query) { (ranked, prefs), q ->
        val filtered = if (q.isBlank()) ranked else ranked.filter { it.recipe.matchesQuery(q) }
        val candidateCount = if (q.isBlank()) StarterRecipes.ALL.size else StarterRecipes.ALL.count { it.matchesQuery(q) }
        CookUiState(filtered, candidateCount - filtered.size, q, prefs, isLoading = false)
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CookUiState(isLoading = true))

    fun onQueryChange(value: String) {
        query.value = value
    }
}

@HiltViewModel
class CookPreferencesViewModel @Inject constructor(
    private val settingsManager: SettingsManager
) : ViewModel() {
    val prefs: StateFlow<RecipePreferences> = settingsManager.recipePreferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RecipePreferences())

    private fun update(change: (RecipePreferences) -> RecipePreferences) {
        viewModelScope.launch {
            settingsManager.updateRecipePreferences(change(settingsManager.recipePreferencesFlow.first()))
        }
    }

    fun toggleDiet(diet: Diet) = update { it.copy(diets = it.diets.toggled(diet)) }
    fun toggleAllergen(allergen: Allergen) = update { it.copy(allergies = it.allergies.toggled(allergen)) }
    fun toggleDislike(ingredientId: String) = update { it.copy(dislikes = it.dislikes.toggled(ingredientId)) }
}
