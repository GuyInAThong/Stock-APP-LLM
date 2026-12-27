package com.example.llmstock.data.model

import com.example.llmstock.util.IsoDate

/**
 * Starting "good for N days after opening or buying" periods for products that carry no printed date.
 *
 * UNVERIFIED: these are conservative rules of thumb written for this app, NOT taken from USDA FoodKeeper or any
 * cosmetics reference (those sources could not be downloaded when this was written). They exist only as a starting
 * point; the user overrides the period per item ([Item.freshDays]). Categories not listed have no default, so the
 * "no printed date" option is offered only after the user sets a period for that item.
 */
object FreshnessDefaults {
    private val DAYS_BY_CATEGORY = mapOf(
        "fresh_food" to 5,
        "dairy_chilled" to 7,
        "hair_care" to 365,
        "skin_care" to 365,
        "cosmetics" to 365,
        "oral_care" to 90
    )

    /** The user's own category periods (category key to days). Kept current from settings by the application. */
    @Volatile
    var overrides: Map<String, Int> = emptyMap()

    /** The user's period for this category if set, otherwise the built-in one, otherwise null. */
    fun forCategory(categoryKey: String?, userDefaults: Map<String, Int> = overrides): Int? {
        if (categoryKey.isNullOrBlank()) return null
        val key = Category.keyForStoredValue(categoryKey)
        return userDefaults[key] ?: DAYS_BY_CATEGORY[key]
    }

    fun builtIn(categoryKey: String): Int? = DAYS_BY_CATEGORY[categoryKey]

    /** Settings format: one "key=days" entry per category. Damaged entries are skipped. */
    fun encode(values: Map<String, Int>): Set<String> = values.map { "${it.key}=${it.value}" }.toSet()

    fun decode(entries: Set<String>): Map<String, Int> = entries.mapNotNull { entry ->
        val days = entry.substringAfter('=', "").toIntOrNull()?.takeIf { it in 1..MAX_DAYS }
        days?.let { entry.substringBefore('=') to it }
    }.toMap()

    /** Longest period a user may enter; keeps date arithmetic and the UI sane. */
    const val MAX_DAYS = 3650
}

/** The item's own period if set, otherwise its category default, otherwise null. */
val Item.effectiveFreshDays: Int?
    get() = freshDays?.takeIf { it in 1..FreshnessDefaults.MAX_DAYS } ?: FreshnessDefaults.forCategory(category)

/**
 * Adds one unit whose date is estimated: starts [today] and lasts [effectiveFreshDays]. Returns null when the item
 * has no period (neither its own nor a category default), so callers must ask for a printed date instead.
 */
fun Item.withEstimatedUnitAdded(today: String, amount: Int = 1): Item? {
    val days = effectiveFreshDays ?: return null
    val until = IsoDate.addDays(today, days) ?: return null
    return withBatchAdded(amount, until, DateType.ESTIMATED, today)
}
