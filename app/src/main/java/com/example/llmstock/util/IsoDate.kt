package com.example.llmstock.util

import java.util.TimeZone

/**
 * Date-only helpers on ISO-8601 `yyyy-MM-dd` strings.
 *
 * `java.time` needs API 26 and this app supports API 23 without desugaring, so day arithmetic is done on
 * "epoch days" (days since 1970-01-01) using the proleptic Gregorian civil-date algorithms. Pure Kotlin, JVM-testable.
 */
object IsoDate {
    private val ISO = Regex("""^(\d{4})-(\d{2})-(\d{2})$""")
    private const val MILLIS_PER_DAY = 86_400_000L

    /** Epoch day for [iso], or null when it is not a real calendar date. */
    fun parse(iso: String?): Long? {
        val m = ISO.matchEntire(iso?.trim().orEmpty()) ?: return null
        val y = m.groupValues[1].toInt()
        val mo = m.groupValues[2].toInt()
        val d = m.groupValues[3].toInt()
        if (mo !in 1..12 || d < 1 || d > daysInMonth(y, mo)) return null
        return daysFromCivil(y, mo, d)
    }

    fun isValid(iso: String?): Boolean = parse(iso) != null

    fun format(epochDay: Long): String {
        val (y, m, d) = civilFromDays(epochDay)
        return "%04d-%02d-%02d".format(y, m, d)
    }

    /** Today's date in the device time zone. [nowMillis] and [zone] are parameters so tests are deterministic. */
    fun today(nowMillis: Long = System.currentTimeMillis(), zone: TimeZone = TimeZone.getDefault()): String =
        format(Math.floorDiv(nowMillis + zone.getOffset(nowMillis), MILLIS_PER_DAY))

    fun addDays(iso: String, days: Int): String? = parse(iso)?.let { format(it + days) }

    /** Whole days from [fromIso] to [toIso] (negative if [toIso] is earlier), or null if either is invalid. */
    fun daysBetween(fromIso: String?, toIso: String?): Int? {
        val a = parse(fromIso) ?: return null
        val b = parse(toIso) ?: return null
        return (b - a).toInt()
    }

    /** Material3 DatePicker reports the chosen day as UTC midnight milliseconds. */
    fun fromUtcMillis(millis: Long): String = format(Math.floorDiv(millis, MILLIS_PER_DAY))

    fun toUtcMillis(iso: String): Long? = parse(iso)?.times(MILLIS_PER_DAY)

    /** Portuguese date format (dd/MM/yyyy) for display; falls back to the raw text if invalid. */
    fun display(iso: String?, locale: java.util.Locale = java.util.Locale.getDefault()): String {
        val day = parse(iso) ?: return iso.orEmpty()
        val (y, m, d) = civilFromDays(day)
        return "%02d/%02d/%04d".format(d, m, y)
    }

    private fun isLeap(y: Int) = (y % 4 == 0 && y % 100 != 0) || y % 400 == 0

    private fun daysInMonth(y: Int, m: Int): Int = when (m) {
        2 -> if (isLeap(y)) 29 else 28
        4, 6, 9, 11 -> 30
        else -> 31
    }

    private fun daysFromCivil(year: Int, month: Int, day: Int): Long {
        val y = (if (month <= 2) year - 1 else year).toLong()
        val era = Math.floorDiv(y, 400L)
        val yoe = y - era * 400
        val mp = (month + (if (month > 2) -3 else 9)).toLong()
        val doy = (153 * mp + 2) / 5 + day - 1
        val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
        return era * 146097 + doe - 719468
    }

    private fun civilFromDays(epochDay: Long): Triple<Int, Int, Int> {
        val z = epochDay + 719468
        val era = Math.floorDiv(z, 146097L)
        val doe = z - era * 146097
        val yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365
        val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
        val mp = (5 * doy + 2) / 153
        val d = (doy - (153 * mp + 2) / 5 + 1).toInt()
        val m = (if (mp < 10) mp + 3 else mp - 9).toInt()
        val y = (yoe + era * 400 + (if (m <= 2) 1 else 0)).toInt()
        return Triple(y, m, d)
    }
}
