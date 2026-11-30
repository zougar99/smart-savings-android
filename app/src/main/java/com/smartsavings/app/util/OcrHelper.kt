package com.smartsavings.app.util

import android.graphics.Bitmap
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

/** Structured result of reading a receipt photo. */
data class ReceiptScan(
    val amount: Double?,
    val merchant: String?,
    val category: String,
    val confidence: Float,
    val rawText: String
)

/**
 * On-device receipt OCR.
 *
 * ML Kit returns raw text lines; this helper then applies a small, deterministic
 * extraction pass:
 *  1. look for lines that explicitly mention a total ("total", "montant", "TTC"...)
 *  2. fall back to the largest plausible money value on the receipt
 *  3. take the first merchant-looking line as the label
 *  4. reuse [ExpenseCategorizer] for the category
 *
 * Everything happens offline and the image never leaves the device.
 */
object OcrHelper {
    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    private val totalKeywords = listOf(
        "total", "montant", "net a payer", "net à payer", "a payer", "à payer",
        "ttc", "somme", "amount", "balance", "espèces", "especes", "carte",
        "المجموع", "المبلغ", "الإجمالي", "الاجمالي"
    )

    private val amountRegex = Regex("""(\d{1,7}(?:[ .]\d{3})*(?:[.,]\d{1,2})?)""")
    private val dateLike = Regex("""\b\d{1,2}[/.-]\d{1,2}[/.-]\d{2,4}\b""")
    private val timeLike = Regex("""\b\d{1,2}:\d{2}(?::\d{2})?\b""")

    suspend fun scan(bitmap: Bitmap): ReceiptScan {
        val raw = runCatching {
            recognizer.process(InputImage.fromBitmap(bitmap, 0)).awaitTask().text
        }.getOrDefault("")

        val lines = raw.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) {
            return ReceiptScan(null, null, ExpenseCategorizer.suggest(""), 0f, raw)
        }

        val totalLine = lines.firstOrNull { line ->
            val lower = line.lowercase()
            totalKeywords.any { lower.contains(it) } && parseAmounts(line).isNotEmpty()
        }
        val amount = totalLine?.let { parseAmounts(it).maxOrNull() }
            ?: lines.asSequence()
                .flatMap { parseAmounts(it).asSequence() }
                .filter { it in 0.5..100_000.0 }
                .maxOrNull()

        val merchant = lines.asSequence()
            .map { it.trim(' ', '-', '*', ':', '.') }
            .firstOrNull { line ->
                line.length in 2..48 &&
                    line.any { it.isLetter() } &&
                    !dateLike.containsMatchIn(line) &&
                    !timeLike.containsMatchIn(line) &&
                    totalKeywords.none { line.lowercase().contains(it) } &&
                    line.toDoubleOrNull() == null
            }

        var confidence = 0.35f
        if (amount != null) confidence += 0.30f
        if (totalLine != null) confidence += 0.20f
        if (merchant != null) confidence += 0.10f
        if (lines.size >= 3) confidence += 0.05f

        return ReceiptScan(
            amount = amount,
            merchant = merchant,
            category = ExpenseCategorizer.suggest("${merchant.orEmpty()} $raw"),
            confidence = confidence.coerceIn(0f, 1f),
            rawText = raw
        )
    }

    /** Returns every plausible money value in a line, normalising French separators. */
    private fun parseAmounts(line: String): List<Double> {
        val cleaned = dateLike.replace(timeLike.replace(line, " "), " ")
        return amountRegex.findAll(cleaned).mapNotNull { match ->
            normalise(match.groupValues[1])
        }.toList()
    }

    /**
     * Handles "1 234,56" (French), "1.234,56" (European) and "1,234.56" (US).
     * Dots are only treated as thousands separators when every group after the
     * first has exactly three digits, so "12.50" stays twelve and a half.
     */
    private fun normalise(token: String): Double? {
        var value = token.replace(" ", "")
        value = if (value.contains(',')) {
            value.replace(".", "").replace(',', '.')
        } else {
            val groups = value.split('.')
            val thousands = groups.size > 1 && groups.drop(1).all { it.length == 3 }
            if (thousands) groups.joinToString("") else value
        }
        return value.toDoubleOrNull()?.takeIf { it > 0.0 }
    }
}

private suspend fun <T> Task<T>.awaitTask(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { if (cont.isActive) cont.resume(it) }
    addOnFailureListener { if (cont.isActive) cont.resumeWithException(it) }
}
