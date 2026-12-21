package com.example.llmstock.util

import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.google.mlkit.vision.common.InputImage
import android.graphics.Bitmap
import kotlinx.coroutines.tasks.await

/**
 * Extracts expiry dates and freshness hints from product packaging text using ML Kit OCR.
 *
 * Date formats recognized: DD/MM/YYYY, DD-MM-YYYY, DD.MM.YYYY, YYYY-MM-DD
 * Keywords: EXPIRY, BEST BY, USE BY, CONSUMIR, VALIDADE (and EN/PT equivalents)
 * Freshness: "good for X days/months", "best before X days/months", "consumir dentro de X dias"
 *
 * TODO: Add support for text month names (e.g., "31 Dec 2026", "31 Dezembro"), other date locales.
 * TODO: Camera frame capture in BarcodeScannerScreen to trigger OCR on "Scan text" button (requires CameraX extension API or manual frame processing).
 */
object TextRecognitionUtil {
    private val textRecognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    /** Date patterns: DD/MM/YYYY, DD-MM-YYYY, YYYY-MM-DD, DD.MM.YYYY. Returns ISO yyyy-MM-dd or null. */
    private val datePatterns = listOf(
        Regex("""(\d{2})[/.-](\d{2})[/.-](\d{4})"""),  // DD/MM/YYYY or similar
        Regex("""(\d{4})[/.-](\d{2})[/.-](\d{2})""")   // YYYY/MM/DD
    )

    /** Returns expiry date in ISO format (yyyy-MM-dd), or null if not found or invalid. */
    suspend fun extractExpiryDate(bitmap: Bitmap): String? {
        return try {
            val image = InputImage.fromBitmap(bitmap, 0)
            val result = textRecognizer.process(image).await()
            val text = result.text.uppercase()
            if (text.isBlank()) return null

            // Look for explicit "EXPIRY", "BEST BY", "USE BY" patterns
            val expiryLine = text.split("\n").find { line ->
                line.contains("EXPIR") || line.contains("BEST BY") || 
                line.contains("USE BY") || line.contains("CONSUMIR") || line.contains("VALIDAD")
            } ?: text

            for (pattern in datePatterns) {
                val match = pattern.find(expiryLine)
                if (match != null) {
                    val groups = match.groupValues
                    return when {
                        groups[1].length == 4 -> {
                            // YYYY-MM-DD format
                            val y = groups[1]
                            val m = groups[2]
                            val d = groups[3]
                            if (m.toIntOrNull() in 1..12 && d.toIntOrNull() in 1..31) "$y-$m-$d" else null
                        }
                        else -> {
                            // DD/MM/YYYY format
                            val d = groups[1]
                            val m = groups[2]
                            val y = groups[3]
                            if (m.toIntOrNull() in 1..12 && d.toIntOrNull() in 1..31) "$y-$m-$d" else null
                        }
                    }
                }
            }
            null
        } catch (e: Exception) {
            android.util.Log.w("OCRUtil", "Failed to extract date", e)
            null
        }
    }

    /** Returns freshness hint in days if text mentions "good for X days/months", otherwise null. */
    suspend fun extractFreshnessDays(bitmap: Bitmap): Int? {
        return try {
            val image = InputImage.fromBitmap(bitmap, 0)
            val result = textRecognizer.process(image).await()
            val text = result.text.uppercase()
            if (text.isBlank()) return null

            // "GOOD FOR X DAYS", "BEST BEFORE X DAYS", "CONSUMIR DENTRO DE X DIAS", "VALÁVEL X DIAS"
            val daysPattern = Regex("""(?:GOOD\s+FOR|BEST\s+BEFORE|CONSUMIR\s+DENTRO\s+DE|VALÁVEL|USE\s+WITHIN)\s+(\d+)\s+(?:DAYS?|DIAS?)""", RegexOption.IGNORE_CASE)
            val daysMatch = daysPattern.find(text)
            if (daysMatch != null) {
                return daysMatch.groupValues[1].toIntOrNull()?.coerceIn(1, 3650)
            }

            // Month pattern: "X MONTHS" or "X MESES"
            val monthsPattern = Regex("""(?:GOOD\s+FOR|BEST\s+BEFORE|USE\s+WITHIN)\s+(\d+)\s+(?:MONTHS?|MESES?)""", RegexOption.IGNORE_CASE)
            val monthsMatch = monthsPattern.find(text)
            if (monthsMatch != null) {
                val months = monthsMatch.groupValues[1].toIntOrNull() ?: return null
                return (months * 30).coerceIn(1, 3650)
            }

            null
        } catch (e: Exception) {
            android.util.Log.w("OCRUtil", "Failed to extract freshness", e)
            null
        }
    }

}
