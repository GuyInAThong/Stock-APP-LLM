package com.example.llmstock.data.voice

import java.text.Normalizer
import java.util.Locale

/** Lower case without accents, so "Março" and "marco" compare equal. */
internal fun foldWord(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
        .replace('\u2019', '\'')
        .lowercase(Locale.ROOT)

/** Vocabulary of one language for [SpokenItemParser]. All entries are folded (lower case, no accents). */
internal class SpokenWords(
    val numbers: Map<String, Int>,
    val tens: Map<String, Int>,
    /** Word between tens and units: "vinte e cinco". */
    val tensJoiner: String?,
    val dozen: Set<String>,
    val half: Set<String>,
    val separators: Set<String>,
    /** Skipped before a name: "I bought the ...". */
    val leading: Set<String>,
    /** Skipped anywhere: "milk that expires ...". */
    val ignored: Set<String>,
    val containers: Set<String>,
    val of: Set<String>,
    val measures: Set<String>,
    /** Phrases that introduce a stated expiry date. */
    val expiry: List<List<String>>,
    /** Phrases that introduce a period or date the speaker judged themselves. */
    val lasting: List<List<String>>,
    val dateFillers: Set<String>,
    val relativeDays: Map<List<String>, Int>,
    val weekdays: List<String>,
    val months: List<String>,
    val days: Set<String>,
    val weeks: Set<String>,
    val monthUnits: Set<String>,
    val years: Set<String>
) {
    companion object {
        fun forLanguage(language: String): SpokenWords =
            if (language.startsWith("pt")) PortugueseWords else EnglishWords
    }
}

/** Longest phrase first, so "good until" wins over shorter ones. */
internal fun phrases(vararg text: String): List<List<String>> =
    text.map { it.split(' ') }.sortedByDescending { it.size }
