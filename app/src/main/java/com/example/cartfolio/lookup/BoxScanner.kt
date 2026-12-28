package com.example.cartfolio.lookup

import android.content.Context
import android.net.Uri
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Reads a photo of a game's box on-device with ML Kit.
 * - If a product barcode is visible, we use it: that's the most exact match.
 * - Otherwise we keep the largest lines of text, which are usually the
 *   title and the platform.
 */
object BoxScanner {

    /** [text] is the largest lines, to search with. [everything] is all the text, to compare with known titles. */
    data class Result(val barcode: String?, val text: String, val everything: String = "")

    private val noise = listOf(
        "warning", "seizure", "epilepsy", "made in", "www.", ".com", "all rights", "copyright", "licensed", "official",
        "seal of quality", "rated", "esrb", "pegi", "everyone", "teen", "mature", "content", "compatible with", "only on",
        "only for", "players", "memory card", "instruction", "for sale", "not for resale",
    )

    suspend fun scan(context: Context, uri: Uri): Result {
        val image = InputImage.fromFilePath(context, uri)

        val barcodeClient = BarcodeScanning.getClient(
            BarcodeScannerOptions.Builder()
                .setBarcodeFormats(Barcode.FORMAT_EAN_13, Barcode.FORMAT_UPC_A, Barcode.FORMAT_EAN_8)
                .build()
        )
        val barcode = try {
            barcodeClient.process(image).await()
                .mapNotNull { it.rawValue }
                .firstOrNull { it.length in 8..13 && it.all(Char::isDigit) }
        } catch (e: Exception) {
            null
        } finally {
            barcodeClient.close()
        }

        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val text = try {
            recognizer.process(image).await()
        } catch (e: Exception) {
            // A barcode is enough on its own
            if (barcode != null) return Result(barcode, "") else throw e
        } finally {
            recognizer.close()
        }

        val bestLines = text.textBlocks
            .flatMap { it.lines }
            .filter { line -> noise.none { n -> line.text.lowercase().contains(n) } }
            .map { clean(it.text) to (it.boundingBox?.height() ?: 0) }
            .filter { (t, _) -> t.count(Char::isLetter) >= 2 }
            .sortedByDescending { it.second }
            .map { it.first }
            .distinctBy { it.lowercase() }
            .take(4)

        return Result(barcode, bestLines.joinToString(" ").take(120), text.text)
    }

    private fun clean(s: String): String =
        s.replace(Regex("""[^\p{L}\p{N}'&\-!./ ]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
}

private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { cont.resume(it) }
    addOnFailureListener { cont.resumeWithException(it) }
}
