package com.docvault

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import android.animation.ValueAnimator
import android.app.UiModeManager
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.window.SplashScreenView
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.core.content.IntentCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.docvault.core.datastore.ThemeMode
import com.docvault.core.designsystem.DocVaultTheme
import com.docvault.core.designsystem.LocalAppCovered
import com.docvault.core.designsystem.component.SecureWindow
import kotlinx.coroutines.flow.combine
import com.docvault.core.designsystem.LocalReducedMotion
import com.docvault.core.designsystem.Motion
import com.docvault.core.designsystem.isDarkTheme
import com.docvault.core.notifications.NotificationTarget
import com.docvault.feature.onboarding.ui.OnboardingScreen
import com.docvault.feature.onboarding.ui.VaultOpening
import com.docvault.feature.security.data.LockState
import com.docvault.feature.security.ui.AppLockGate
import com.docvault.feature.security.ui.LockScreen
import com.docvault.navigation.DocVaultNavHost
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Single activity; every screen is a Compose destination inside [DocVaultNavHost].
 *
 * A [FragmentActivity] because `BiometricPrompt` needs one. While the app is locked the
 * [LockScreen] covers the screens (they stay composed underneath and are hidden from
 * accessibility services), and "Hide in recent apps" sets `FLAG_SECURE`. [AppLockGate] animates
 * unlocking and locking (section 11, D2); [VaultOpening] continues the splash once (D1).
 */
@AndroidEntryPoint
class MainActivity : FragmentActivity() {

    private val viewModel: MainViewModel by viewModels()

    /** The opening overlay (D1) is showing; [splashView] is the system splash it replaces. */
    private var openingOverlay by mutableStateOf(false)
    private var splashView: SplashScreenView? = null

    /** Home plays its entrance (D1) the next time it shows. */
    private var homeEntrance by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Only on a fresh start: after rotation or from Recents the files were already handled.
        val fromHistory = intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        if (savedInstanceState == null && !fromHistory) handleIntent(intent)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.CREATED) {
                // Card screens (section 13) force it on while they are open, whatever the setting says.
                combine(viewModel.hideInRecents, SecureWindow.requests) { hide, forced -> hide || forced > 0 }.collect { hide ->
                    if (hide) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    }
                }
            }
        }
        if (savedInstanceState == null) setUpOpening()
        setContent {
            val lockState by viewModel.lockState.collectAsStateWithLifecycle()
            val settings by viewModel.appSettings.collectAsStateWithLifecycle()
            val onboardingCompleted by viewModel.onboardingCompleted.collectAsStateWithLifecycle()
            val appearance = settings ?: return@setContent // read in a few ms; avoids a theme flash
            val themeMode = appearance.themeMode
            val darkTheme = isDarkTheme(themeMode)
            LaunchedEffect(themeMode) { applyAppNightMode(themeMode) }
            LaunchedEffect(darkTheme) { applySystemBarStyle(darkTheme) }
            DocVaultTheme(themeMode = themeMode, dynamicColor = appearance.dynamicColor) {
                Box(Modifier.fillMaxSize()) {
                    // CHECKING lasts only until the settings are read: show nothing rather than content.
                    if (lockState != LockState.CHECKING && onboardingCompleted != null) {
                        val locked = lockState == LockState.LOCKED
                        val focusManager = LocalFocusManager.current
                        // Keys must not reach the covered screens: drop focus (and the keyboard)
                        // when locking, and refuse focus into them while locked.
                        LaunchedEffect(locked) { if (locked) focusManager.clearFocus(force = true) }
                        // Unlock / lock motion (section 11, D2).
                        AppLockGate(
                            locked = locked,
                            lockScreen = { keyholeTurn, interactive ->
                                LockScreen(
                                    onAuthenticationStarted = viewModel::onAuthenticationStarted,
                                    onAuthenticationFinished = viewModel::onAuthenticationFinished,
                                    onContinueWithoutLock = viewModel::onContinueWithoutLock,
                                    keyholeTurn = keyholeTurn,
                                    interactive = interactive,
                                )
                            },
                        ) {
                            Box(if (locked) Modifier.hiddenWhileLocked() else Modifier) {
                                // One-time moments (Home's count-up) wait while the lock screen covers them.
                                CompositionLocalProvider(LocalAppCovered provides locked) {
                                    OnboardingOrApp(onboardingCompleted == true)
                                }
                            }
                        }
                    }
                    // The opening moment (D1) over everything, continuing the system splash.
                    if (openingOverlay) {
                        VaultOpening(
                            onShown = ::removeSplash,
                            onOpened = { homeEntrance = true },
                            onFinished = { openingOverlay = false },
                        )
                    }
                }
            }
        }
    }

    /**
     * Onboarding (first launch, section 8) or the app. Shared files / notification taps wait in
     * their channels until the NavHost shows. Finishing onboarding fades it out and Home plays its
     * entrance (D1, section 11 E) — also when the opening itself was skipped.
     */
    @Composable
    private fun OnboardingOrApp(completed: Boolean) {
        val reduced = LocalReducedMotion.current
        // Only a change from onboarding to the app (not a normal start) triggers the entrance.
        val wasOnboarding = remember { booleanArrayOf(!completed) }
        LaunchedEffect(completed) {
            if (completed && wasOnboarding[0]) {
                wasOnboarding[0] = false
                homeEntrance = true
            }
        }
        AnimatedContent(
            targetState = completed,
            transitionSpec = { Motion.fadeThroughEnter(reduced) togetherWith Motion.fadeThroughExit(reduced) },
            label = "onboarding",
        ) { appShown ->
            if (appShown) {
                DocVaultNavHost(
                    shareResults = viewModel.shareResults,
                    notificationTargets = viewModel.notificationTargets,
                    playHomeEntrance = homeEntrance,
                    onHomeEntrancePlayed = { homeEntrance = false },
                )
            } else {
                OnboardingScreen()
            }
        }
    }

    /**
     * The opening moment (section 11, D1), only on the first launch after an install or update (D70).
     *
     * Android 12+: the system splash (static icon) stays until it is decided; if the opening is
     * due, [VaultOpening] takes over with the same picture and animates it, else the splash fades
     * out quickly. Older Android has no icon splash: just Home's entrance. With "Remove animations"
     * on, nothing extra plays (the opening still counts as played).
     */
    private fun setUpOpening() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            splashScreen.setOnExitAnimationListener { view ->
                lifecycleScope.launch {
                    val due = viewModel.openingDue.filterNotNull().first()
                    val reduced = !ValueAnimator.areAnimatorsEnabled()
                    if (due) viewModel.onOpeningPlayed()
                    if (due && !reduced && view.iconView != null) {
                        splashView = view
                        openingOverlay = true // removes the splash once its first frame is drawn
                    } else {
                        if (due) homeEntrance = true
                        if (reduced) {
                            view.remove()
                        } else {
                            view.animate()
                                .alpha(0f)
                                .setDuration(Motion.DURATION_SHORT.toLong())
                                .withEndAction { view.remove() }
                        }
                    }
                }
            }
        } else {
            lifecycleScope.launch {
                if (viewModel.openingDue.filterNotNull().first()) {
                    viewModel.onOpeningPlayed()
                    homeEntrance = true
                }
            }
        }
    }

    private fun removeSplash() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) splashView?.remove()
        splashView = null
    }

    /**
     * Android 12+: tell the system the app's own light/dark choice, so the splash screen, window
     * background and dialogs outside Compose match it (a config change recreates the activity once).
     */
    private fun applyAppNightMode(mode: ThemeMode) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val uiModeManager = getSystemService(UiModeManager::class.java) ?: return
        val nightMode = when (mode) {
            ThemeMode.SYSTEM -> UiModeManager.MODE_NIGHT_AUTO
            ThemeMode.LIGHT -> UiModeManager.MODE_NIGHT_NO
            ThemeMode.DARK -> UiModeManager.MODE_NIGHT_YES
        }
        // Same value as before = same configuration: no recreation.
        uiModeManager.setApplicationNightMode(nightMode)
    }

    /** Status / navigation bar icons readable on the app's background, also when it differs from the phone's theme. */
    private fun applySystemBarStyle(darkTheme: Boolean) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { darkTheme },
            navigationBarStyle = SystemBarStyle.auto(LIGHT_NAV_SCRIM, DARK_NAV_SCRIM) { darkTheme },
        )
    }

    /** Covered by the lock screen: invisible to accessibility services and unreachable by keyboard focus. */
    private fun Modifier.hiddenWhileLocked(): Modifier =
        clearAndSetSemantics {}
            .focusProperties { onEnter = { cancelFocusChange() } }
            .focusGroup()

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent) {
        // A tapped reminder notification (see NotificationHelper), else maybe "Share to Tijori".
        val target = NotificationTarget.from(intent)
        if (target != null) viewModel.onNotificationOpened(target) else handleShareIntent(intent)
    }

    /** "Share to Tijori" from another app: PDFs and images (see the manifest intent filters). */
    private fun handleShareIntent(intent: Intent) {
        val uris: List<Uri> = when (intent.action) {
            Intent.ACTION_SEND ->
                listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
            Intent.ACTION_SEND_MULTIPLE ->
                IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
            else -> return
        }
        val fromClip = intent.clipData?.let { clip -> (0 until clip.itemCount).mapNotNull { clip.getItemAt(it).uri } }
        viewModel.onFilesShared((uris + fromClip.orEmpty()).distinct())
    }

    private companion object {
        // The same scrims enableEdgeToEdge() uses by default (3-button navigation only).
        val LIGHT_NAV_SCRIM = Color.argb(0xe6, 0xFF, 0xFF, 0xFF)
        val DARK_NAV_SCRIM = Color.argb(0x80, 0x1b, 0x1b, 0x1b)
    }
}
