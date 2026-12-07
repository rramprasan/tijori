package com.docvault.core.designsystem.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Screens that must never show up in screenshots or Recents, whatever "Hide in recent apps" says
 * (card detail and edit, section 13). `MainActivity` sets `FLAG_SECURE` while [requests] > 0 or the
 * setting is on, so the setting comes back by itself when those screens close.
 */
object SecureWindow {
    private val _requests = MutableStateFlow(0)
    val requests: StateFlow<Int> = _requests.asStateFlow()

    internal fun acquire() = _requests.update { it + 1 }

    internal fun release() = _requests.update { (it - 1).coerceAtLeast(0) }
}

/** Forces `FLAG_SECURE` while this is composed and [enabled]. */
@Composable
fun ForceSecureWindow(enabled: Boolean = true) {
    DisposableEffect(enabled) {
        if (enabled) SecureWindow.acquire()
        onDispose { if (enabled) SecureWindow.release() }
    }
}
