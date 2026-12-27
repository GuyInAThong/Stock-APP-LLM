package com.example.llmstock.data.voice

/** One item heard. [estimated] = the speaker gave a period ("good for a week"), not a stated expiry date. */
data class SpokenItem(
    val name: String,
    val quantity: Int = 1,
    val expiryDate: String? = null,
    val estimated: Boolean = false
)

/**
 * Turns a sentence such as "two bananas good for five days and milk expires on Friday" into items.
 * Rule based and offline. It will misread some sentences, so the result must always be confirmed by the user.
 */
class SpokenItemParser(private val today: String, language: String) {
    private val words = SpokenWords.forLanguage(language)

    fun parse(text: String): List<SpokenItem> = Pass(TOKEN.findAll(text).map { it.value }.toList()).run()

    private class Expiry(val date: String?, val estimated: Boolean, val length: Int)

    private inner class Pass(private val tokens: List<String>) {
        private val keys = tokens.map(::foldWord)
        private val dates = SpokenDates(keys, words, today)
        private val found = mutableListOf<SpokenItem>()
        private val name = mutableListOf<String>()
        private var quantity: Int? = null

        fun run(): List<SpokenItem> {
            var i = 0
            while (i < keys.size) i += step(i)
            flush()
            return found
        }

        /** Handles the word at [i]; returns how many words were used. */
        private fun step(i: Int): Int {
            expiryAt(i)?.let { applyExpiry(it); return it.length }
            val key = keys[i]
            if (isSeparator(key)) { flush(); return 1 }
            if (key in words.ignored) return 1
            dozenAt(i)?.let { (count, length) ->
                if (name.isNotEmpty()) flush()
                quantity = (quantity ?: 1) * count
                return length
            }
            dates.numberAt(i)?.let { (number, length) ->
                // "2 litres" belongs to the product name, it is not a count.
                if (keys.getOrNull(i + length) in words.measures) {
                    name += tokens.subList(i, i + length + 1)
                    return length + 1
                }
                if (name.isNotEmpty()) flush()
                quantity = number
                return length
            }
            if (name.isEmpty()) {
                if (key in words.leading || key in words.of) return 1
                if (key in words.containers && keys.getOrNull(i + 1) in words.of) return 2
            }
            name += tokens[i]
            return 1
        }

        private fun flush(expiry: Expiry? = null) {
            if (name.isNotEmpty()) {
                val text = name.joinToString(" ").replaceFirstChar { it.uppercase() }
                found += SpokenItem(
                    text, (quantity ?: 1).coerceIn(1, MAX_QUANTITY), expiry?.date, expiry?.estimated == true
                )
            }
            name.clear()
            quantity = null
        }

        private fun applyExpiry(expiry: Expiry) {
            if (name.isNotEmpty()) { flush(expiry); return }
            // "Milk, expires on Friday": the pause already closed the item.
            val last = found.lastOrNull() ?: return
            if (last.expiryDate == null) {
                found[found.lastIndex] = last.copy(expiryDate = expiry.date, estimated = expiry.estimated)
            }
        }

        private fun isSeparator(key: String) = key in PUNCTUATION || key in words.separators

        private fun expiryAt(i: Int): Expiry? {
            val stated = words.expiry.firstOrNull { dates.matches(i, it) }
            val phrase = stated ?: words.lasting.firstOrNull { dates.matches(i, it) } ?: return null
            var j = i + phrase.size
            // A date may start with a filler word ("depois de amanha"), so it is tried before each skip.
            while (dates.dateAt(j) == null && keys.getOrNull(j) in words.dateFillers) j++
            val date = dates.dateAt(j)
            if (date != null) return Expiry(date.first, stated == null, j + date.second - i)
            // Not understood: drop the rest of the phrase instead of turning it into an item.
            while (j < keys.size && !isSeparator(keys[j])) j++
            return Expiry(null, false, j - i)
        }

        private fun dozenAt(i: Int): Pair<Int, Int>? {
            if (keys[i] in words.dozen) return 12 to 1
            if (keys[i] !in words.half) return null
            val j = if (words.numbers[keys.getOrNull(i + 1)] == 1) i + 2 else i + 1
            return if (keys.getOrNull(j) in words.dozen) 6 to (j - i + 1) else null
        }
    }

    private companion object {
        const val MAX_QUANTITY = 999
        val PUNCTUATION = setOf(",", ";", ".", "\n")
        val TOKEN = Regex("""\d+[.,]\d+\p{L}*|[\p{L}\p{N}'\u2019%/\-]+|[,;.\n]""")
    }
}
