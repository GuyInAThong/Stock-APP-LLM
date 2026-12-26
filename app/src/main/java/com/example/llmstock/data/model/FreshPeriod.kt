package com.example.llmstock.data.model

/** Unit the user types a freshness period in. The stored value ([Item.freshDays]) is always days. */
enum class FreshUnit { DAYS, MONTHS }

/** Converts between what the user types and the stored number of days. Pure Kotlin, JVM-testable. */
object FreshPeriod {
    const val MAX_MONTHS = 120

    /** Average month length, rounded: 1 month = 30 days, 6 = 183, 12 = 365. */
    fun monthsToDays(months: Int): Int = (months * 365 + 6) / 12

    /** Whole months that convert to exactly [days], or null when it is not a whole number of months. */
    fun daysToMonths(days: Int): Int? = (1..MAX_MONTHS).firstOrNull { monthsToDays(it) == days }

    /** Keeps digits only and caps the number at the longest period allowed for [unit]. */
    fun cleanInput(text: String, unit: FreshUnit): String {
        val max = if (unit == FreshUnit.MONTHS) MAX_MONTHS else FreshnessDefaults.MAX_DAYS
        val number = text.filter { it.isDigit() }.take(4).toIntOrNull() ?: return ""
        return number.coerceAtMost(max).toString()
    }

    /** Days for the typed [text], or null when it is blank or zero. */
    fun toDays(text: String, unit: FreshUnit): Int? {
        val number = cleanInput(text, unit).toIntOrNull()?.takeIf { it > 0 } ?: return null
        return if (unit == FreshUnit.MONTHS) monthsToDays(number) else number
    }
}
