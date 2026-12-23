package com.ptut.expense.platform.ocr

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.ptut.expense.domain.slip.KPlusThaiSlip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** A slip is a screenshot, so it is already the right way up. */
private const val UPRIGHT = 0

/**
 * FR-6 on Android, through ML Kit's bundled Latin model.
 *
 * Bundled and not the Play-services build: slips and their text never leave the phone, and the
 * sibling artifact downloads its model on first use. `verifyNoNetworkDependencies` holds to it.
 *
 * C-3: there is no Thai model, so a Thai merchant line comes back as noise or not at all. That is
 * an outcome the parser is expected to meet, not a failure to hide here.
 *
 * The recognizer is never closed. It is a `single` for the life of the process, and a reader closed
 * after one slip would reload the model for the next one.
 */
class MlKitSlipTextReader(
    /** #144: takes the noise out of a Thai slip's shop lines, so it is never filed as a shop. */
    private val readsThai: Boolean = false,
) : SlipTextReader {

    private val recognizer: TextRecognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    override suspend fun read(bytes: ByteArray): List<String> = withContext(Dispatchers.Default) {
        val slip = decodeForReading(bytes)
            ?: throw IllegalArgumentException("Those bytes are not a picture this phone can decode")

        val reading = try {
            recognizer.process(InputImage.fromBitmap(slip, UPRIGHT))
        } catch (failed: Throwable) {
            slip.recycle()
            throw failed
        }
        try {
            val lines = reading.await().linesTopToBottom()
            if (readsThai) KPlusThaiSlip.withoutNameNoise(lines) else lines
        } finally {
            // A cancelled read may still be in ML Kit, so the bitmap is freed once the task settles.
            if (reading.isComplete) slip.recycle() else reading.addOnCompleteListener { slip.recycle() }
        }
    }
}

/** Below this long side small slip digits stop reading, so sampling never goes under it. */
private const val MIN_READ_SIDE = 2000

private fun decodeForReading(bytes: ByteArray): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    val longer = maxOf(bounds.outWidth, bounds.outHeight)
    var sample = 1
    while (longer / (sample * 2) >= MIN_READ_SIDE) sample *= 2
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
}

/**
 * ML Kit groups lines into blocks and the block order is its own. The parser reads a slip the way
 * a person does — a label, then the value under it — so the lines are put back into the order they
 * sit on the page before it sees them.
 */
private fun Text.linesTopToBottom(): List<String> = textBlocks
    .flatMap { block -> block.lines }
    .sortedWith(compareBy({ it.boundingBox?.top ?: 0 }, { it.boundingBox?.left ?: 0 }))
    .map { it.text }
    .filter { it.isNotBlank() }

/**
 * Hand-rolled rather than `kotlinx-coroutines-play-services`, which would put another Play
 * services artifact on a classpath NFR-1 keeps deliberately short for one extension function.
 */
private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { waiting ->
    addOnSuccessListener { result -> waiting.resume(result) }
    addOnFailureListener { failure -> waiting.resumeWithException(failure) }
    addOnCanceledListener { waiting.cancel() }
}
