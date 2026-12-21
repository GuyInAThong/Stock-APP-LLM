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
    private val required get() = ingredients.filter { !it.line.optional }

    /** Share of required ingredients covered: available 1, partial or uncertain 0.5, missing 0. Empty recipe = 1. */
    val coverage: Double
        get() {
            val req = required
            if (req.isEmpty()) return 1.0
            return req.sumOf {
                when (it.state) {
                    MatchState.AVAILABLE -> 1.0
                    MatchState.PARTIAL, MatchState.UNCERTAIN -> 0.5
                    else -> 0.0
                }
            } / req.size
        }

    val missingCount: Int get() = required.count { it.state == MatchState.MISSING }
    val urgentCount: Int get() = ingredients.count { it.urgent }
    val allowed: Boolean get() = blockedBy.isEmpty() && breaksDiets.isEmpty()
    val missingIngredientIds: List<String> get() = required.filter { it.state == MatchState.MISSING }.map { it.line.ingredientId }
}

/**
 * Pure, deterministic matching of recipes against stock. Allergen and diet filtering happen here in code, never in a
 * remote service. Opening or ranking a recipe never changes stock.
 */
object RecipeMatcher {

    fun matchIngredient(line: RecipeIngredient, stock: List<Item>, today: String, leadDays: Int): IngredientMatch {
        val ingredient = IngredientCatalog.byId(line.ingredientId)
        val items = if (ingredient == null) emptyList()
        else stock.filter { it.quantity > 0 && IngredientCatalog.matches(ingredient, it.name) }
        val statuses = items.map { it to it.expiryStatus(today, leadDays) }
        val usable = statuses.filter { it.second.level != ExpiryLevel.EXPIRED }
        val urgent = usable.any { it.second.level == ExpiryLevel.TODAY || it.second.level == ExpiryLevel.SOON }
        val state = when {
            usable.isNotEmpty() -> {
                val needed = line.normalized?.takeIf { line.unit == RecipeUnit.PIECE }?.value
                val have = usable.sumOf { it.first.quantity }
                if (needed != null && have < needed) MatchState.PARTIAL else MatchState.AVAILABLE
            }
            items.isNotEmpty() -> MatchState.UNCERTAIN
            line.optional -> MatchState.OPTIONAL
            ingredient?.staple == true -> MatchState.UNCERTAIN
            else -> MatchState.MISSING
        }
        return IngredientMatch(line, ingredient, state, items, urgent)
    }

    fun match(
        recipe: Recipe,
        stock: List<Item>,
        today: String,
        prefs: RecipePreferences = RecipePreferences(),
        leadDays: Int = ExpiryStatus.DEFAULT_LEAD_DAYS
    ): RecipeMatch {
        val lines = recipe.ingredients.map { matchIngredient(it, stock, today, leadDays) }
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
    ): List<RecipeMatch> =
        recipes.map { match(it, stock, today, prefs, leadDays) }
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
