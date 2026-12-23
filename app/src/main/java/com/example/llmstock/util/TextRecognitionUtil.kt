package com.example.llmstock.util

import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.google.mlkit.vision.common.InputImage
import android.graphics.Bitmap
import kotlinx.coroutines.tasks.await

/**
 * Pure-Kotlin expiry date and freshness parsers — no Android dependencies, fully unit-testable.
 * [TextRecognitionUtil] wraps these with ML Kit OCR for real Bitmap frames.
 */
object ExpiryOcrParser {

    private val MONTH_ALIASES: Map<String, Int> = mapOf(
        "jan" to 1, "feb" to 2, "mar" to 3, "apr" to 4, "may" to 5, "jun" to 6,
        "jul" to 7, "aug" to 8, "sep" to 9, "oct" to 10, "nov" to 11, "dec" to 12,
        "fev" to 2, "abr" to 4, "mai" to 5, "ago" to 8, "set" to 9, "out" to 10, "dez" to 12
    )

    private val EXPIRY_KEYWORDS = Regex(
        """EXPIR|BEST.BY|USE.BY|BEST.BEFORE|GOOD.UNTIL|CONSUMIR|VALIDAD|VALÁVEL""",
        RegexOption.IGNORE_CASE
    )
    private val DMY   = Regex("""(\d{1,2})[/.\-](\d{2})[/.\-](\d{4})""")
    private val YMD   = Regex("""(\d{4})[/.\-](\d{2})[/.\-](\d{2})""")
    private val MY    = Regex("""(\d{2})[/\-](\d{4})""")
    private val TMON  = Regex("""(?:(\d{1,2})[\s.])?([A-Za-z]{3,4})[.,\s]?\s*(\d{4})""")

    private val FRESHNESS_DAYS = Regex(
        """(?:GOOD\s+FOR|BEST\s+BEFORE|CONSUMIR\s+DENTRO\s+DE|VALÁVEL|USE\s+WITHIN)\s+(\d+)\s+(?:DAYS?|DIAS?)""",
        RegexOption.IGNORE_CASE
    )
    private val FRESHNESS_MONTHS = Regex(
        """(?:GOOD\s+FOR|BEST\s+BEFORE|USE\s+WITHIN)\s+(\d+)\s+(?:MONTHS?|MESES?)""",
        RegexOption.IGNORE_CASE
    )

    fun parseExpiryDate(text: String): String? {
        val upper = text.uppercase()
        val lines = upper.lines()
        for (line in lines) {
            if (EXPIRY_KEYWORDS.containsMatchIn(line)) {
                extractDateFromLine(line)?.let { return it }
            }
        }
        lines.forEachIndexed { i, line ->
            if (EXPIRY_KEYWORDS.containsMatchIn(line) && extractDateFromLine(line) == null)
                lines.getOrNull(i + 1)?.let { extractDateFromLine(it)?.let { d -> return d } }
        }
        for (line in lines) extractDateFromLine(line)?.let { return it }
        return null
    }

    fun parseFreshnessDays(text: String): Int? {
        FRESHNESS_DAYS.find(text)?.groupValues?.get(1)?.toIntOrNull()?.coerceIn(1, 3650)?.let { return it }
        FRESHNESS_MONTHS.find(text)?.groupValues?.get(1)?.toIntOrNull()?.let { return (it * 30).coerceIn(1, 3650) }
        return null
    }

    internal fun extractDateFromLine(line: String): String? {
        YMD.find(line)?.let { m ->
            return isoOrNull(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt())
        }
        DMY.find(line)?.let { m ->
            return isoOrNull(m.groupValues[3].toInt(), m.groupValues[2].toInt(), m.groupValues[1].toInt())
        }
        TMON.find(line)?.let { m ->
            val d = m.groupValues[1].toIntOrNull() ?: 1
            val mon = MONTH_ALIASES[m.groupValues[2].lowercase().take(3)] ?: return@let null
            val y = m.groupValues[3].toIntOrNull() ?: return@let null
            return isoOrNull(y, mon, d)
        }
        MY.find(line)?.let { m ->
            val mo = m.groupValues[1].toIntOrNull() ?: return@let null
            val y  = m.groupValues[2].toIntOrNull() ?: return@let null
            return isoOrNull(y, mo, 1)
        }
        return null
    }

    private fun isoOrNull(year: Int, month: Int, day: Int): String? {
        if (year < 2000 || year > 2099) return null
        if (month !in 1..12) return null
        if (day !in 1..31) return null
        return "%04d-%02d-%02d".format(year, month, day)
    }
}

/**
 * ML Kit wrapper around [ExpiryOcrParser] for Bitmap frames. Requires Android / ML Kit at runtime.
 */
object TextRecognitionUtil {
    private val textRecognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    suspend fun extractExpiryDate(bitmap: Bitmap): String? = try {
        val image = InputImage.fromBitmap(bitmap, 0)
        val text = textRecognizer.process(image).await().text
        if (text.isBlank()) null else ExpiryOcrParser.parseExpiryDate(text)
    } catch (e: Exception) {
        android.util.Log.w("OCRUtil", "Failed to extract date", e); null
    }

    suspend fun extractFreshnessDays(bitmap: Bitmap): Int? = try {
        val image = InputImage.fromBitmap(bitmap, 0)
        val text = textRecognizer.process(image).await().text
        if (text.isBlank()) null else ExpiryOcrParser.parseFreshnessDays(text)
    } catch (e: Exception) {
        android.util.Log.w("OCRUtil", "Failed to extract freshness", e); null
    }

    /** Parse expiry date from text already extracted by an external OCR (e.g. CameraTextPreview). */
    fun parseExpiryDate(text: String): String? = ExpiryOcrParser.parseExpiryDate(text)
}
