package com.docvault.core.files

import java.io.IOException

/** Why a file could not be brought into the vault. The UI maps each case to a message. */
sealed class FileImportException(
    /** Name shown to the user (original file name, or a generic label). */
    val displayName: String,
    message: String,
    cause: Throwable? = null,
) : IOException(message, cause) {

    /** Larger than [limitBytes] (see [FileLimits.MAX_IMPORT_BYTES]). */
    class TooLarge(displayName: String, val limitBytes: Long) :
        FileImportException(displayName, "File is larger than $limitBytes bytes")

    /** Not a PDF or an image. */
    class UnsupportedType(displayName: String, val mimeType: String?) :
        FileImportException(displayName, "Unsupported file type: $mimeType")

    /** The source could not be opened or read, or the copy could not be written. */
    class Unreadable(displayName: String, cause: Throwable? = null) :
        FileImportException(displayName, "File could not be read", cause)
}

object FileLimits {
    /** Largest file accepted from the picker, the camera or another app. */
    const val MAX_IMPORT_BYTES: Long = 50L * 1024 * 1024
    const val MAX_IMPORT_MEGABYTES: Int = 50
}
