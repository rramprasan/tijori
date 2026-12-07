package com.docvault.core.util

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PersistableBundle
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import java.nio.CharBuffer
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Copies secrets (card numbers, section 13) marked as sensitive, so Android 13+ hides them in its
 * clipboard preview and keyboards don't suggest them, and clears them again after [CLEAR_AFTER_MS]
 * if the clip is still ours. Android 10+ may not let a background app look at the clipboard; the
 * clip is then left alone (Android 13+ clears it itself after a while).
 */
@Singleton
class SensitiveClipboard @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    private val handler = Handler(Looper.getMainLooper())
    private var pendingClear: Runnable? = null

    /** Copies [chars] (not kept; the caller wipes them) and schedules the clear. Call on the main thread. */
    fun copySecret(label: String, chars: CharArray) {
        val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return
        val clip = ClipData.newPlainText(label, CharBuffer.wrap(chars))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            clip.description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
        }
        clipboard.setPrimaryClip(clip)
        val stamp = try {
            clipboard.primaryClipDescription?.timestamp
        } catch (e: SecurityException) {
            null
        }
        pendingClear?.let(handler::removeCallbacks)
        val clear = Runnable { clearIfStill(stamp, label) }
        pendingClear = clear
        handler.postDelayed(clear, CLEAR_AFTER_MS)
    }

    private fun clearIfStill(stamp: Long?, label: String) {
        pendingClear = null
        val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return
        try {
            val description = clipboard.primaryClipDescription ?: return
            if (description.label?.toString() != label || (stamp != null && description.timestamp != stamp)) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                clipboard.clearPrimaryClip()
            } else {
                clipboard.setPrimaryClip(ClipData.newPlainText("", ""))
            }
        } catch (e: SecurityException) {
            Log.i(TAG, "Clipboard not available in the background; left as is")
        }
    }

    private companion object {
        const val TAG = "SensitiveClipboard"
        const val CLEAR_AFTER_MS = 60_000L
    }
}
