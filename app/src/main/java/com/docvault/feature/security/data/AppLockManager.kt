package com.docvault.feature.security.data

import android.os.SystemClock
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.docvault.feature.security.domain.SecuritySettings
import com.docvault.feature.security.domain.SecuritySettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

enum class LockState {
    /** Settings not loaded yet (first milliseconds of a cold start): show nothing. */
    CHECKING,
    LOCKED,
    UNLOCKED,
}

/**
 * Decides when the app is locked (D40). Process-wide, so it holds across activity recreation
 * and works no matter how the process was started (e.g. by the reminder worker).
 *
 * - Cold start: locked if the lock is on.
 * - Background: the time the app went to the background ([ProcessLifecycleOwner] ON_STOP) is
 *   noted; on return (ON_START) it locks if the timeout has passed. "Immediately" locks at ON_STOP.
 * - While a prompt is showing ([onAuthenticationStarted] … [onAuthenticationFinished]) the device
 *   credential screen sends the app to the background; that return must not lock again.
 *
 * Uses the monotonic [SystemClock.elapsedRealtime], so changing the clock can't skip the lock.
 * All calls on the main thread.
 */
@Singleton
class AppLockManager @Inject constructor(
    private val settingsRepository: SecuritySettingsRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(LockState.CHECKING)
    val state: StateFlow<LockState> = _state.asStateFlow()

    private var settings: SecuritySettings? = null
    private var backgroundSince: Long? = null
    private var authenticating = false
    private var started = false

    /** Call once from `Application.onCreate`. */
    fun start() {
        if (started) return
        started = true
        scope.launch {
            settingsRepository.settings.collect { new ->
                val first = settings == null
                settings = new
                when {
                    !new.lockEnabled -> _state.value = LockState.UNLOCKED
                    first -> _state.value = LockState.LOCKED
                    // Turned on while using the app: stay unlocked until the next timeout.
                }
            }
        }
        ProcessLifecycleOwner.get().lifecycle.addObserver(
            object : DefaultLifecycleObserver {
                override fun onStart(owner: LifecycleOwner) = onForeground()
                override fun onStop(owner: LifecycleOwner) = onBackground()
            },
        )
    }

    /** A biometric / screen-lock prompt is about to show. */
    fun onAuthenticationStarted() {
        authenticating = true
    }

    /** The prompt closed. On success the app unlocks and the background timer resets. */
    fun onAuthenticationFinished(success: Boolean) {
        authenticating = false
        if (success) {
            backgroundSince = null
            _state.value = LockState.UNLOCKED
        }
    }

    private fun onBackground() {
        backgroundSince = SystemClock.elapsedRealtime()
        val current = settings ?: return
        if (current.lockEnabled && current.lockTimeout.millis == 0L && !authenticating) {
            _state.value = LockState.LOCKED
        }
    }

    private fun onForeground() {
        // Back from the device credential screen: the prompt's result decides.
        if (authenticating) return
        val since = backgroundSince ?: return
        backgroundSince = null
        val current = settings ?: return
        if (current.lockEnabled && SystemClock.elapsedRealtime() - since >= current.lockTimeout.millis) {
            _state.value = LockState.LOCKED
        }
    }
}
