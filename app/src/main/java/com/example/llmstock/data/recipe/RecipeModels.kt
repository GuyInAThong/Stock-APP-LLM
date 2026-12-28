package com.example.llmstock.data.recipe

/** The 14 allergens EU Regulation 1169/2011 requires on labels. */
enum class Allergen {
    GLUTEN, CRUSTACEANS, EGGS, FISH, PEANUTS, SOY, MILK, TREE_NUTS, CELERY, MUSTARD, SESAME, SULPHITES, LUPIN, MOLLUSCS
}

/** What kind of animal product an ingredient is, which is all the diet rules need. */
enum class AnimalSource { NONE, DAIRY_EGG, FISH, MEAT }

enum class Diet(private val allowed: Set<AnimalSource>) {
    VEGAN(setOf(AnimalSource.NONE)),
    VEGETARIAN(setOf(AnimalSource.NONE, AnimalSource.DAIRY_EGG)),
    PESCATARIAN(setOf(AnimalSource.NONE, AnimalSource.DAIRY_EGG, AnimalSource.FISH));

    fun allows(source: AnimalSource): Boolean = source in allowed
}

enum class Dimension { MASS, VOLUME, COUNT, AMBIGUOUS }

/**
 * Recipe units. Only metric mass, metric volume and pieces convert to a base unit (g, ml, piece).
 * Spoons, cups, pinches and "to taste" are [Dimension.AMBIGUOUS] on purpose: a cup of flour and a cup of milk weigh
 * different amounts, so no equivalence is invented.
 */
enum class RecipeUnit(val dimension: Dimension, val toBase: Double?) {
    G(Dimension.MASS, 1.0),
    KG(Dimension.MASS, 1000.0),
    ML(Dimension.VOLUME, 1.0),
    L(Dimension.VOLUME, 1000.0),
    PIECE(Dimension.COUNT, 1.0),
    TSP(Dimension.AMBIGUOUS, null),
    TBSP(Dimension.AMBIGUOUS, null),
    CUP(Dimension.AMBIGUOUS, null),
    PINCH(Dimension.AMBIGUOUS, null),
    TO_TASTE(Dimension.AMBIGUOUS, null)
}

/** An amount in its dimension's base unit (g, ml or pieces). */
data class NormalizedAmount(val value: Double, val dimension: Dimension) {
    /** Sum of two amounts, or null when their dimensions differ. */
    operator fun plus(other: NormalizedAmount): NormalizedAmount? =
        if (dimension == other.dimension) NormalizedAmount(value + other.value, dimension) else null

    companion object {
        /** Null for ambiguous units, a missing amount, or a negative/non-finite amount. */
        fun of(amount: Double?, unit: RecipeUnit): NormalizedAmount? {
            val factor = unit.toBase ?: return null
            if (amount == null || amount < 0 || amount.isNaN() || amount.isInfinite()) return null
            return NormalizedAmount(amount * factor, unit.dimension)
        }
    }
}

/**
 * A canonical ingredient. [aliases] are matched against stock item names after [IngredientCatalog.normalize]
 * (lowercase, accents removed), as whole words. A [staple] (salt, oil, ...) is often not tracked in stock, so a
 * missing staple reads as "uncertain" rather than "missing".
 *
 * [blockers] are normalized whole words that, when present in the item name, disqualify this ingredient from
 * matching. Needed because "milk" is a whole word in "milk mouse" (a candy) and "honey" in "Cashew Honey &
 * Salt" (a flavoured nut mix): the alias is correct but the item is not the ingredient itself. Blockers are
 * accent-free and matched the same way as aliases.
 */
data class Ingredient(
    val id: String,
    val nameEn: String,
    val namePt: String,
    val aliases: List<String>,
    val allergens: Set<Allergen> = emptySet(),
    val animal: AnimalSource = AnimalSource.NONE,
    val staple: Boolean = false,
    /** Seeds a new shopping-list item's category; rooms are user-defined now, so no default location. */
    val category: String = "pantry",
    val blockers: List<String> = emptyList()
) {
    fun localizedName(language: String): String = if (language.startsWith("pt")) namePt else nameEn
}

data class RecipeIngredient(
    val ingredientId: String,
    val amount: Double? = null,
    val unit: RecipeUnit = RecipeUnit.TO_TASTE,
    val optional: Boolean = false
) {
    val normalized: NormalizedAmount?
        get() = NormalizedAmount.of(amount, unit)
}

/** [source] records provenance for every recipe; recipes are never scraped or copied from other apps. */
data class Recipe(
    val id: String,
    val nameEn: String,
    val namePt: String,
    val minutes: Int,
    val servings: Int,
    val ingredients: List<RecipeIngredient>,
    val stepsEn: List<String>,
    val stepsPt: List<String>,
    val source: String
) {
    fun localizedName(language: String): String = if (language.startsWith("pt")) namePt else nameEn
    fun localizedSteps(language: String): List<String> = if (language.startsWith("pt")) stepsPt else stepsEn
}
