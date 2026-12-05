package com.docvault.core.files

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.Closeable

/** Width / height of one PDF page in points. */
data class PdfPageSize(val width: Int, val height: Int) {
    val aspectRatio: Float get() = if (width > 0 && height > 0) width.toFloat() / height else A4_ASPECT

    private companion object {
        const val A4_ASPECT = 595f / 842f
    }
}

/**
 * An open PDF for page-by-page viewing. `PdfRenderer` allows only one open page at a time and
 * is not thread-safe, so every page render (and [close]) is serialised on one lock.
 *
 * Owned by one ViewModel; close it in `onCleared`.
 */
class PdfPageRenderer private constructor(
    private val renderer: PdfRenderer,
    val pageSizes: List<PdfPageSize>,
) : Closeable {

    private val lock = Any()
    private var closed = false

    val pageCount: Int get() = pageSizes.size

    /** Renders page [index] [widthPx] wide, or returns null once closed. */
    suspend fun render(index: Int, widthPx: Int): Bitmap? = withContext(Dispatchers.IO) {
        synchronized(lock) {
            if (closed || index !in pageSizes.indices) return@synchronized null
            renderer.openPage(index).use { page -> PdfTools.renderPage(page, widthPx) }
        }
    }

    override fun close() {
        synchronized(lock) {
            if (!closed) {
                closed = true
                renderer.close()
            }
        }
    }

    companion object {
        /**
         * Opens the PDF behind [descriptor] (owned from now on) and reads every page size.
         * Blocking: call on IO. Throws if the PDF can't be opened.
         */
        fun open(pdfTools: PdfTools, descriptor: android.os.ParcelFileDescriptor): PdfPageRenderer {
            val renderer = pdfTools.open(descriptor)
            return try {
                val sizes = (0 until renderer.pageCount).map { index ->
                    renderer.openPage(index).use { page -> PdfPageSize(page.width, page.height) }
                }
                PdfPageRenderer(renderer, sizes)
            } catch (e: Exception) {
                renderer.close()
                throw e
            }
        }
    }
}
