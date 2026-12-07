package com.docvault.core.ocr

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.os.ParcelFileDescriptor
import android.util.Log
import com.docvault.core.files.MimeTypes
import com.docvault.core.util.CardNumberFormat
import com.docvault.core.files.PdfTools
import com.docvault.core.security.DecryptedFileDescriptors
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Reads the text in a document file on the device (section 12, D96): ML Kit Text Recognition v2
 * (Latin script) with its model bundled in the APK, so it works offline and without Play services.
 *
 * Works on staged (plain) files and vault (encrypted) files alike: both are opened through
 * [DecryptedFileDescriptors], so no plain copy of a vault file is written. Images are decoded
 * scaled down and turned upright from their EXIF orientation; PDF pages are rendered one at a time.
 *
 * One read at a time ([mutex]): the form's suggestions and the background index never hold
 * several large bitmaps at once.
 */
@Singleton
class TextReader @Inject constructor(
    private val pdfTools: PdfTools,
    private val descriptors: DecryptedFileDescriptors,
) {
    private val recognizer: TextRecognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    private val mutex = Mutex()

    /**
     * The text of [file] ([mimeType] says how to read it), pages separated by a blank line.
     * Reads at most [maxPdfPages] pages of a PDF. Returns "" for unsupported or unreadable files
     * and when no text was found; never throws except for cancellation.
     */
    suspend fun read(file: File, mimeType: String, maxPdfPages: Int): String = mutex.withLock {
        try {
            val text = when {
                MimeTypes.isImage(mimeType) -> readImage(file)
                MimeTypes.isPdf(mimeType) -> readPdf(file, maxPdfPages)
                else -> ""
            }
            // Section 13: a card number read from a photo of a card is never stored or suggested.
            CardNumberFormat.hideCardNumbers(text)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Could not read text from a ${mimeType.substringBefore('/')} file", e)
            ""
        } catch (e: OutOfMemoryError) {
            Log.w(TAG, "Out of memory reading text", e)
            ""
        }
    }

    private suspend fun readImage(file: File): String {
        val bitmap = withContext(Dispatchers.IO) { decodeUpright(file) } ?: return ""
        return try {
            recognize(bitmap)
        } finally {
            bitmap.recycle()
        }
    }

    private suspend fun readPdf(file: File, maxPages: Int): String {
        val renderer = withContext(Dispatchers.IO) { pdfTools.open(descriptors.open(file)) }
        return renderer.use {
            val pages = minOf(renderer.pageCount, maxPages)
            buildString {
                for (index in 0 until pages) {
                    kotlin.coroutines.coroutineContext.ensureActive()
                    val bitmap = withContext(Dispatchers.IO) {
                        renderer.openPage(index).use { page ->
                            // ~180 dpi for A4 (595 pt wide): small print stays readable; capped by PdfTools.
                            PdfTools.renderPage(page, (page.width * PDF_SCALE).roundToInt().coerceAtLeast(MIN_PDF_WIDTH_PX))
                        }
                    }
                    val text = try {
                        recognize(bitmap)
                    } finally {
                        bitmap.recycle()
                    }
                    if (text.isNotBlank()) {
                        if (isNotEmpty()) append("\n\n")
                        append(text.trim())
                    }
                }
            }
        }
    }

    /** Decodes [file] with its long side at most [MAX_IMAGE_SIDE_PX], rotated upright. Blocking. */
    private fun decodeUpright(file: File): Bitmap? {
        // Each pass gets its own descriptor: decoding moves the file position.
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        descriptors.open(file).use { BitmapFactory.decodeFileDescriptor(it.fileDescriptor, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_IMAGE_SIDE_PX) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = descriptors.open(file).use { BitmapFactory.decodeFileDescriptor(it.fileDescriptor, null, options) }
            ?: return null

        val rotation = descriptors.open(file).use(::exifRotation)
        if (rotation == 0) return decoded
        val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, Matrix().apply { postRotate(rotation.toFloat()) }, true)
        if (rotated !== decoded) decoded.recycle()
        return rotated
    }

    /** Clockwise rotation from the photo's EXIF orientation (flips are rare and ignored for reading). */
    private fun exifRotation(descriptor: ParcelFileDescriptor): Int = try {
        when (ExifInterface(descriptor.fileDescriptor).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90, ExifInterface.ORIENTATION_TRANSPOSE -> 90
            ExifInterface.ORIENTATION_ROTATE_180 -> 180
            ExifInterface.ORIENTATION_ROTATE_270, ExifInterface.ORIENTATION_TRANSVERSE -> 270
            else -> 0
        }
    } catch (_: Exception) {
        0
    }

    private suspend fun recognize(bitmap: Bitmap): String =
        recognizer.process(InputImage.fromBitmap(bitmap, 0)).await().text

    private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { continuation ->
        addOnSuccessListener { continuation.resume(it) }
        addOnFailureListener { continuation.resumeWithException(it) }
        addOnCanceledListener { continuation.cancel() }
    }

    companion object {
        private const val TAG = "TextReader"

        /** Long side of a decoded photo: enough for ~16 px letters on a full page, still a few MB. */
        private const val MAX_IMAGE_SIDE_PX = 2400

        /** Render scale for PDF pages (points → pixels) and the smallest page width. */
        private const val PDF_SCALE = 2.5f
        private const val MIN_PDF_WIDTH_PX = 1200

        /** Pages read for the form's suggestions (the first pages hold the key facts). */
        const val SUGGESTION_PDF_PAGES = 3

        /** Pages read for search; long statements beyond this aren't indexed. */
        const val INDEX_PDF_PAGES = 20
    }
}
