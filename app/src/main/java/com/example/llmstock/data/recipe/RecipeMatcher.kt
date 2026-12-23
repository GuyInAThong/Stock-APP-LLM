package com.example.llmstock.data.recipe

import com.example.llmstock.data.model.ExpiryLevel
import com.example.llmstock.data.model.ExpiryStatus
import com.example.llmstock.data.model.Item
import com.example.llmstock.data.model.expiryStatus

/**
 * AVAILABLE: matching stock that is not expired. PARTIAL: matching stock, but fewer units than the pieces the recipe
 * needs (stock counts packages, so this may under-report, e.g. one box of 6 eggs). MISSING: no stock. OPTIONAL: an
 * optional ingredient with no stock. UNCERTAIN: only expired stock, or an untracked staple (salt, oil) with no stock.
 */
enum class MatchState { AVAILABLE, PARTIAL, MISSING, OPTIONAL, UNCERTAIN }

data class IngredientMatch(
    val line: RecipeIngredient,
    val ingredient: Ingredient?,
    val state: MatchState,
    /** Stock items that matched, so the UI can show what the match was based on. */
    val items: List<Item>,
    /** True when a usable matching item expires today or inside its warning window. */
    val urgent: Boolean
)

data class RecipePreferences(
    val diets: Set<Diet> = emptySet(),
    val allergies: Set<Allergen> = emptySet(),
    val dislikes: Set<String> = emptySet(),
    val servings: Int? = null
)

data class RecipeMatch(
    val recipe: Recipe,
    val ingredients: List<IngredientMatch>,
    /** Allergens from [RecipePreferences.allergies] the recipe contains, optional ingredients included. Non-empty = blocked. */
    val blockedBy: Set<Allergen>,
    /** Diets from [RecipePreferences.diets] the recipe breaks. Non-empty = filtered out. */
    val breaksDiets: Set<Diet>,
    /** Ingredient ids the user dislikes that the recipe uses. */
    val disliked: Set<String>
) {
    val requiredCount: Int = ingredients.count { !it.line.optional }
    val availableRequiredCount: Int = ingredients.count { !it.line.optional && it.state == MatchState.AVAILABLE }

    /** Share of required ingredients covered: available 1, partial or uncertain 0.5, missing 0. Empty recipe = 1. */
    val coverage: Double = if (requiredCount == 0) {
        1.0
    } else {
        ingredients.sumOf {
            if (it.line.optional) 0.0
            else when (it.state) {
                MatchState.AVAILABLE -> 1.0
                MatchState.PARTIAL, MatchState.UNCERTAIN -> 0.5
                else -> 0.0
            }
        } / requiredCount
    }

    val missingCount: Int = ingredients.count { !it.line.optional && it.state == MatchState.MISSING }
    val urgentCount: Int = ingredients.count { it.urgent }
    val allowed: Boolean = blockedBy.isEmpty() && breaksDiets.isEmpty()
    val missingIngredientIds: List<String> =
        ingredients.filter { !it.line.optional && it.state == MatchState.MISSING }.map { it.line.ingredientId }
}

/**
 * Pure, deterministic matching of recipes against stock. Allergen and diet filtering happen here in code, never in a
 * remote service. Opening or ranking a recipe never changes stock.
 */
object RecipeMatcher {

    private data class IndexedStockItem(val item: Item, val status: ExpiryStatus)

    private class StockIndex(stock: List<Item>, today: String, leadDays: Int) {
        val byIngredientId: Map<String, List<IndexedStockItem>> = buildMap<String, MutableList<IndexedStockItem>> {
            for (item in stock) {
                if (item.quantity <= 0) continue
                val ing = IngredientCatalog.bestMatch(item.name) ?: continue
                getOrPut(ing.id) { mutableListOf() }.add(IndexedStockItem(item, item.expiryStatus(today, leadDays)))
            }
        }
    }

    fun matchIngredient(line: RecipeIngredient, stock: List<Item>, today: String, leadDays: Int): IngredientMatch {
        val ingredient = IngredientCatalog.byId(line.ingredientId)
        val items = if (ingredient == null) emptyList()
        else stock.filter { it.quantity > 0 && IngredientCatalog.matches(ingredient, it.name) }
        val indexed = items.map { IndexedStockItem(it, it.expiryStatus(today, leadDays)) }
        return buildIngredientMatch(line, ingredient, indexed)
    }

    private fun matchIngredient(line: RecipeIngredient, index: StockIndex): IngredientMatch {
        val ingredient = IngredientCatalog.byId(line.ingredientId)
        val indexed = if (ingredient == null) emptyList() else index.byIngredientId[ingredient.id].orEmpty()
        return buildIngredientMatch(line, ingredient, indexed)
    }

    private fun buildIngredientMatch(
        line: RecipeIngredient,
        ingredient: Ingredient?,
        indexed: List<IndexedStockItem>
    ): IngredientMatch {
        val usable = indexed.filter { it.status.level != ExpiryLevel.EXPIRED }
        val urgent = usable.any { it.status.level == ExpiryLevel.TODAY || it.status.level == ExpiryLevel.SOON }
        val state = when {
            usable.isNotEmpty() -> {
                val needed = line.normalized?.takeIf { line.unit == RecipeUnit.PIECE }?.value
                val have = usable.sumOf { it.item.quantity }
                if (needed != null && have < needed) MatchState.PARTIAL else MatchState.AVAILABLE
            }
            indexed.isNotEmpty() -> MatchState.UNCERTAIN
            line.optional -> MatchState.OPTIONAL
            ingredient?.staple == true -> MatchState.UNCERTAIN
            else -> MatchState.MISSING
        }
        return IngredientMatch(line, ingredient, state, indexed.map { it.item }, urgent)
    }

    fun match(
        recipe: Recipe,
        stock: List<Item>,
        today: String,
        prefs: RecipePreferences = RecipePreferences(),
        leadDays: Int = ExpiryStatus.DEFAULT_LEAD_DAYS
    ): RecipeMatch = match(recipe, StockIndex(stock, today, leadDays), prefs)

    private fun match(
        recipe: Recipe,
        index: StockIndex,
        prefs: RecipePreferences
    ): RecipeMatch {
        val lines = recipe.ingredients.map { matchIngredient(it, index) }
        // An unknown ingredient id has no allergen data; bundled recipes are safe only because
        // RecipeCatalogTests checks that every id exists.
        val known = lines.mapNotNull { it.ingredient }
        val allergens = known.flatMap { it.allergens }.toSet()
        return RecipeMatch(
            recipe = recipe,
            ingredients = lines,
            blockedBy = allergens intersect prefs.allergies,
            breaksDiets = prefs.diets.filter { diet -> known.any { !diet.allows(it.animal) } }.toSet(),
            disliked = known.map { it.id }.toSet() intersect prefs.dislikes
        )
    }

    /**
     * Allowed recipes, best first: coverage, fewest missing, fewest disliked, most urgent stock used, quickest,
     * closest to the wanted servings, then id so equal recipes always come out in the same order.
     */
    fun rank(
        recipes: List<Recipe>,
        stock: List<Item>,
        today: String,
        prefs: RecipePreferences = RecipePreferences(),
        leadDays: Int = ExpiryStatus.DEFAULT_LEAD_DAYS
    ): List<RecipeMatch> {
        val index = StockIndex(stock, today, leadDays)
        return recipes.map { match(it, index, prefs) }
            .filter { it.allowed }
            .sortedWith(
                compareByDescending<RecipeMatch> { it.coverage }
                    .thenBy { it.missingCount }
                    .thenBy { it.disliked.size }
                    .thenByDescending { it.urgentCount }
                    .thenBy { it.recipe.minutes }
                    .thenBy { m -> prefs.servings?.let { kotlin.math.abs(m.recipe.servings - it) } ?: 0 }
                    .thenBy { it.recipe.id }
            )
    }
}
