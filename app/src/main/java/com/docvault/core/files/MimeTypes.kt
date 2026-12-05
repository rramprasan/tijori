package com.docvault.core.files

import android.webkit.MimeTypeMap
import java.util.Locale

/** MIME helpers. DocVault stores PDFs and images only. */
object MimeTypes {
    const val PDF = "application/pdf"
    const val JPEG = "image/jpeg"
    const val PNG = "image/png"
    private const val IMAGE_PREFIX = "image/"
    private const val OCTET_STREAM = "application/octet-stream"

    /** MIME filter for the system file picker (`OpenMultipleDocuments`). */
    val PICKER_TYPES: Array<String> = arrayOf(PDF, "image/*")

    fun isPdf(mimeType: String?): Boolean = mimeType == PDF

    fun isImage(mimeType: String?): Boolean = mimeType?.startsWith(IMAGE_PREFIX) == true

    fun isSupported(mimeType: String?): Boolean = isPdf(mimeType) || isImage(mimeType)

    /**
     * Cleans a reported MIME type (lower case, no parameters). Falls back to the file name's
     * extension when the type is missing or generic (`application/octet-stream`).
     */
    fun normalize(reported: String?, displayName: String?): String? {
        val cleaned = reported?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT)
        if (!cleaned.isNullOrEmpty() && cleaned != OCTET_STREAM && cleaned != "*/*") return cleaned
        val extension = displayName?.extensionOrNull() ?: return null
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)
    }

    /** File extension (without dot) used for the stored copy: from the MIME type, else from the name. */
    fun extensionFor(mimeType: String, displayName: String?): String {
        val fromMime = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType)
        val raw = fromMime ?: displayName?.extensionOrNull() ?: "bin"
        return raw.filter { it.isLetterOrDigit() }.take(MAX_EXTENSION_LENGTH).ifEmpty { "bin" }
    }

    private fun String.extensionOrNull(): String? =
        substringAfterLast('.', missingDelimiterValue = "")
            .lowercase(Locale.ROOT)
            .takeIf { it.isNotEmpty() && it.length <= MAX_EXTENSION_LENGTH }

    private const val MAX_EXTENSION_LENGTH = 8
}
