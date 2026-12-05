package com.docvault.feature.documents.ui.components

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.net.Uri
import com.docvault.R
import com.docvault.core.files.FileImportException
import com.docvault.core.files.FileLimits

/** User-facing message for a failed import. */
fun Resources.messageFor(error: FileImportException): String = when (error) {
    is FileImportException.TooLarge ->
        getString(R.string.file_error_too_large, error.displayName, FileLimits.MAX_IMPORT_MEGABYTES)
    is FileImportException.UnsupportedType -> getString(R.string.file_error_unsupported, error.displayName)
    is FileImportException.Unreadable -> getString(R.string.file_error_unreadable, error.displayName)
}

/** First failure's message, plus "and N more" when several files failed; null if none failed. */
fun Resources.summaryFor(failures: List<FileImportException>): String? {
    val first = failures.firstOrNull() ?: return null
    val message = messageFor(first)
    val others = failures.size - 1
    return if (others == 0) message else getQuantityString(R.plurals.file_error_and_more, others, message, others)
}

/**
 * Sends a vault file to another app on purpose: [view] = "Open with", otherwise "Share".
 * The receiver gets a temporary read grant for this one URI only. Returns false if no app can
 * handle it.
 */
fun Context.sendAttachment(uri: Uri, mimeType: String, view: Boolean): Boolean {
    val target = if (view) {
        Intent(Intent.ACTION_VIEW).setDataAndType(uri, mimeType)
    } else {
        Intent(Intent.ACTION_SEND).setType(mimeType).putExtra(Intent.EXTRA_STREAM, uri)
    }
    target.clipData = ClipData.newRawUri(null, uri)
    target.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    val title = getString(if (view) R.string.viewer_open_with else R.string.viewer_share)
    val chooser = Intent.createChooser(target, title).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    return try {
        startActivity(chooser)
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
}
