package com.docvault.core.files

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.media.ExifInterface
import android.os.ParcelFileDescriptor
import java.io.File
import java.io.IOException
import java.io.OutputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Built-in, offline PDF helpers (`PdfRenderer` / `PdfDocument`). All calls block: use IO. */
@Singleton
class PdfTools @Inject constructor() {

    /**
     * Opens a PDF for rendering. Takes ownership of [descriptor] (closed with the renderer, or
     * right away on failure). Throws for damaged or password-protected PDFs.
     */
    fun open(descriptor: ParcelFileDescriptor): PdfRenderer = try {
        PdfRenderer(descriptor)
    } catch (e: Exception) {
        descriptor.close()
        throw e
    }

    /** Number of pages, or null if the PDF cannot be opened. Takes ownership of [descriptor]. */
    fun pageCount(descriptor: ParcelFileDescriptor): Int? = try {
        open(descriptor).use { it.pageCount }
    } catch (_: Exception) {
        null
    }

    /** Renders page 1 [widthPx] wide on a white background. Takes ownership of [descriptor]. */
    fun renderFirstPage(descriptor: ParcelFileDescriptor, widthPx: Int): Bitmap = open(descriptor).use { renderer ->
        if (renderer.pageCount == 0) throw IOException("PDF has no pages")
        renderer.openPage(0).use { page -> renderPage(page, widthPx) }
    }

    /**
     * Writes [images] as one PDF into [out] (not closed), one image per page. Each image is
     * EXIF-rotated, scaled down to [MAX_IMAGE_SIDE_PX] and fitted onto an A4 page in the image's
     * orientation.
     */
    fun writeImagesAsPdf(images: List<File>, out: OutputStream) {
        require(images.isNotEmpty()) { "No images to combine" }
        val document = PdfDocument()
        try {
            images.forEachIndexed { index, imageFile ->
                val bitmap = decodeForPdf(imageFile)
                try {
                    val landscape = bitmap.width > bitmap.height
                    val pageWidth = if (landscape) A4_HEIGHT_PT else A4_WIDTH_PT
                    val pageHeight = if (landscape) A4_WIDTH_PT else A4_HEIGHT_PT
                    val page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, index + 1).create())
                    val scale = min(pageWidth.toFloat() / bitmap.width, pageHeight.toFloat() / bitmap.height)
                    val drawWidth = bitmap.width * scale
                    val drawHeight = bitmap.height * scale
                    val left = (pageWidth - drawWidth) / 2f
                    val top = (pageHeight - drawHeight) / 2f
                    page.canvas.drawColor(Color.WHITE)
                    page.canvas.drawBitmap(bitmap, null, RectF(left, top, left + drawWidth, top + drawHeight), BITMAP_PAINT)
                    document.finishPage(page)
                } finally {
                    bitmap.recycle()
                }
            }
            document.writeTo(out)
        } finally {
            document.close()
        }
    }

    private fun decodeForPdf(file: File): Bitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw IOException("Not a decodable image: ${file.name}")

        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_IMAGE_SIDE_PX) sample *= 2
        val decoded = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: throw IOException("Could not decode ${file.name}")

        val matrix = exifMatrix(file)
        val longSide = max(decoded.width, decoded.height)
        if (longSide > MAX_IMAGE_SIDE_PX) {
            val factor = MAX_IMAGE_SIDE_PX.toFloat() / longSide
            matrix.postScale(factor, factor)
        }
        if (matrix.isIdentity) return decoded
        val transformed = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        if (transformed !== decoded) decoded.recycle()
        return transformed
    }

    /** Rotation/flip from the photo's EXIF orientation (camera apps often store it there). */
    private fun exifMatrix(file: File): Matrix {
        val matrix = Matrix()
        val orientation = try {
            ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        } catch (_: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
        }
        return matrix
    }

    companion object {
        /** A4 in PostScript points (1/72 inch). */
        private const val A4_WIDTH_PT = 595
        private const val A4_HEIGHT_PT = 842

        /** Long side of each image in a combined PDF; keeps text readable and the file small. */
        private const val MAX_IMAGE_SIDE_PX = 1600

        private val BITMAP_PAINT = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)

        /** Largest bitmap edge we ever render a page to (memory guard). */
        const val MAX_RENDER_SIDE_PX = 2400

        /** Renders [page] [widthPx] wide (height follows the page's aspect ratio), white background. */
        fun renderPage(page: PdfRenderer.Page, widthPx: Int): Bitmap {
            val pageWidth = max(page.width, 1)
            val pageHeight = max(page.height, 1)
            var width = widthPx.coerceIn(1, MAX_RENDER_SIDE_PX)
            var height = (width.toFloat() * pageHeight / pageWidth).roundToInt().coerceAtLeast(1)
            if (height > MAX_RENDER_SIDE_PX) {
                width = (width.toFloat() * MAX_RENDER_SIDE_PX / height).roundToInt().coerceAtLeast(1)
                height = MAX_RENDER_SIDE_PX
            }
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(Color.WHITE)
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            return bitmap
        }
    }
}
