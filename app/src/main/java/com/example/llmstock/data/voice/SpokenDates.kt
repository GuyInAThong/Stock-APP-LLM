package com.example.llmstock.data.voice

import com.example.llmstock.data.model.FreshPeriod
import com.example.llmstock.util.IsoDate
import java.util.Locale

/** Reads numbers and dates out of folded words (see [foldWord]). */
internal class SpokenDates(
    private val keys: List<String>,
    private val words: SpokenWords,
    private val today: String
) {
    /** The number starting at [i] and how many words it takes. */
    fun numberAt(i: Int): Pair<Int, Int>? {
        val key = keys.getOrNull(i) ?: return null
        key.toIntOrNull()?.let { return it to 1 }
        words.tens[key]?.let { tens ->
            val j = if (words.tensJoiner != null && keys.getOrNull(i + 1) == words.tensJoiner) i + 2 else i + 1
            val unit = words.numbers[keys.getOrNull(j)]?.takeIf { it in 1..9 }
            return if (unit != null) (tens + unit) to (j - i + 1) else tens to 1
        }
        return words.numbers[key]?.let { it to 1 }
    }

    fun matches(i: Int, phrase: List<String>) = phrase.indices.all { keys.getOrNull(i + it) == phrase[it] }

    /** The date (ISO) starting at [i] and how many words it takes. */
    fun dateAt(i: Int): Pair<String, Int>? {
        val key = keys.getOrNull(i) ?: return null
        words.relativeDays.entries.firstOrNull { matches(i, it.key) }?.let { (phrase, days) ->
            return IsoDate.addDays(today, days)?.let { it to phrase.size }
        }
        numericDate(key)?.let { return it to 1 }
        weekdayAt(i)?.let { return it }
        monthOf(key)?.let { return monthFirst(i, it) }
        // "next week", after the filler word was skipped. Not for days: "dia" in "no dia 5" is a filler.
        if (key !in words.days) {
            periodDays(key, 1)?.let { days -> return IsoDate.addDays(today, days)?.let { it to 1 } }
        }

        val ordinal = ORDINAL.matchEntire(key)?.groupValues?.get(1)?.toInt()
        val (number, length) = ordinal?.let { it to 1 } ?: numberAt(i) ?: return null
        var j = i + length
        periodDays(keys.getOrNull(j), number)?.let { days ->
            return IsoDate.addDays(today, days)?.let { it to (j + 1 - i) }
        }
        if (keys.getOrNull(j) in words.of) j++
        val month = monthOf(keys.getOrNull(j))
        if (month != null) {
            val year = yearAt(j + 1)
            return dateOf(year?.first, month, number)?.let { it to (j + 1 + (year?.second ?: 0) - i) }
        }
        val isDayOfMonth = ordinal != null || keys.getOrNull(i - 1) == "dia"
        return if (isDayOfMonth) nextDayOfMonth(number)?.let { it to length } else null
    }

    private fun weekdayAt(i: Int): Pair<String, Int>? {
        val target = words.weekdays.indexOf(keys[i].removeSuffix("-feira")).takeIf { it >= 0 } ?: return null
        val length = if (keys.getOrNull(i + 1) == "feira") 2 else 1
        // "Friday 15 January": the full date is more exact.
        val next = keys.getOrNull(i + length)
        if (next != null && (next.first().isDigit() || monthOf(next) != null)) {
            dateAt(i + length)?.let { return it.first to it.second + length }
        }
        val epoch = IsoDate.parse(today) ?: return null
        val weekday = Math.floorMod(epoch + 3, 7L).toInt() // 1970-01-01 was a Thursday
        val days = Math.floorMod(target - weekday, 7).let { if (it == 0) 7 else it }
        return IsoDate.addDays(today, days)?.let { it to length }
    }

    private fun monthFirst(i: Int, month: Int): Pair<String, Int>? {
        yearAt(i + 1)?.let { (year, length) -> return dateOf(year, month, 1)?.let { it to 1 + length } }
        val next = keys.getOrNull(i + 1)
        val day = (next?.let { ORDINAL.matchEntire(it)?.groupValues?.get(1) } ?: next)?.toIntOrNull()
            ?: return dateOf(null, month, 1)?.let { it to 1 }
        val year = yearAt(i + 2)
        return dateOf(year?.first, month, day)?.let { it to 2 + (year?.second ?: 0) }
    }

    private fun yearAt(i: Int): Pair<Int, Int>? {
        val j = if (keys.getOrNull(i) in words.of) i + 1 else i
        return keys.getOrNull(j)?.toIntOrNull()?.takeIf { it in 2000..2099 }?.let { it to (j + 1 - i) }
    }

    private fun periodDays(unit: String?, count: Int): Int? = when (unit) {
        null -> null
        in words.days -> count.coerceAtMost(MAX_DAYS)
        in words.weeks -> count.coerceAtMost(MAX_DAYS / 7) * 7
        in words.monthUnits -> FreshPeriod.monthsToDays(count.coerceAtMost(FreshPeriod.MAX_MONTHS))
        in words.years -> count.coerceAtMost(MAX_DAYS / 365) * 365
        else -> null
    }

    private fun monthOf(key: String?): Int? =
        words.months.indexOfFirst { it == key || it.take(3) == key }.takeIf { it >= 0 }?.plus(1)

    private fun numericDate(key: String): String? {
        if (IsoDate.isValid(key)) return key
        val (day, month, year) = NUMERIC_DATE.matchEntire(key)?.destructured ?: return null
        val fullYear = year.toIntOrNull()?.let { if (it < 100) 2000 + it else it }
        return dateOf(fullYear, month.toInt(), day.toInt())
    }

    /** Without a year, the next time that date comes around. */
    private fun dateOf(year: Int?, month: Int, day: Int): String? {
        val thisYear = today.take(4).toInt()
        val first = iso(year ?: thisYear, month, day)
        val dated = if (year == null && first < today) iso(thisYear + 1, month, day) else first
        return dated.takeIf(IsoDate::isValid)
    }

    private fun nextDayOfMonth(day: Int): String? {
        val year = today.take(4).toInt()
        val month = today.substring(5, 7).toInt()
        return (0..12).asSequence()
            .map { iso(year + (month - 1 + it) / 12, (month - 1 + it) % 12 + 1, day) }
            .firstOrNull { it >= today && IsoDate.isValid(it) }
    }

    private fun iso(year: Int, month: Int, day: Int) = String.format(Locale.US, "%04d-%02d-%02d", year, month, day)

    private companion object {
        const val MAX_DAYS = 3650
        val ORDINAL = Regex("""(\d{1,2})(?:st|nd|rd|th)""")
        val NUMERIC_DATE = Regex("""(\d{1,2})[/\-](\d{1,2})(?:[/\-](\d{4}|\d{2}))?""")
    }
}
