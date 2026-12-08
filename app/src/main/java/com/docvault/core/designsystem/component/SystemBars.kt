package com.docvault.core.designsystem.component

import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/**
 * Light status / navigation bar icons while this is shown — for screens that put dark content
 * under the bars whatever the theme (the viewer's black, section 11 F). The previous icon colors
 * come back when it leaves the composition.
 */
@Composable
fun LightSystemBarIcons() {
    val view = LocalView.current
    val window = LocalActivity.current?.window ?: return
    DisposableEffect(window, view) {
        val controller = WindowCompat.getInsetsController(window, view)
        val lightStatus = controller.isAppearanceLightStatusBars
        val lightNavigation = controller.isAppearanceLightNavigationBars
        controller.isAppearanceLightStatusBars = false
        controller.isAppearanceLightNavigationBars = false
        onDispose {
            controller.isAppearanceLightStatusBars = lightStatus
            controller.isAppearanceLightNavigationBars = lightNavigation
        }
    }
}

/**
 * Hides the status and navigation bars while [hidden] (immersive viewing); a swipe from the edge
 * shows them for a moment. They are always shown again when this leaves the composition.
 */
@Composable
fun ImmersiveSystemBars(hidden: Boolean) {
    val view = LocalView.current
    val window = LocalActivity.current?.window ?: return
    DisposableEffect(window, view, hidden) {
        val controller = WindowCompat.getInsetsController(window, view)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (hidden) {
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
        onDispose { controller.show(WindowInsetsCompat.Type.systemBars()) }
    }
}

/** How many [LightStatusBarIcons] are shown right now (two overlap while tabs cross-fade). */
private var lightStatusBarRequests = 0

/**
 * Light status bar icons while this is shown — for a screen whose top runs dark content under the
 * status bar in both themes (the onyx bands of Home and Reminders, section 16). The navigation bar
 * is left alone. When the last one leaves, the icons go back to the theme's: dark on a light theme
 * ([lightTheme]). Counted, so Home leaving after Reminders arrived doesn't turn them dark again.
 */
@Composable
fun LightStatusBarIcons(lightTheme: Boolean) {
    val view = LocalView.current
    val window = LocalActivity.current?.window ?: return
    DisposableEffect(window, view, lightTheme) {
        val controller = WindowCompat.getInsetsController(window, view)
        lightStatusBarRequests++
        controller.isAppearanceLightStatusBars = false
        onDispose {
            lightStatusBarRequests--
            if (lightStatusBarRequests == 0) controller.isAppearanceLightStatusBars = lightTheme
        }
    }
}
