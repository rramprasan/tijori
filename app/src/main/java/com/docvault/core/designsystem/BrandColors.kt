package com.docvault.core.designsystem

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * The brand's "metal" (section 11, rule 1): brass from the app icon's clasp (D60). Not a Material
 * role, so "Match wallpaper colors" never replaces it. Used **only for brand moments** — the
 * wordmark hairline, the lock / unlock keyhole, onboarding, splash, the "saved" seal, the selected
 * tab dot — never on data or urgency, and at most one brass thing per screen.
 *
 * Every tone keeps ≥ 3:1 contrast against what it sits on:
 * @property brass on the theme's surfaces (light: a deeper brass, 3.9:1 on `surface`; dark: 9:1).
 * @property onBrass text / icons on a [brass] fill.
 * @property brassSoft a quiet brass-tinted container (badges, the seal's halo).
 * @property brassOnInk on the deep teal "ink" of the Home hero and the lock screen
 *  (light: 3.5:1 on `primary`; dark: 4.7:1 on `primaryContainer`).
 */
@Immutable
data class BrandColors(
    val brass: Color,
    val onBrass: Color,
    val brassSoft: Color,
    val brassOnInk: Color,
)

internal val LightBrandColors = BrandColors(
    brass = Color(0xFF9A7A16),
    onBrass = Color(0xFFFFFFFF),
    brassSoft = Color(0xFFF4E8C4),
    brassOnInk = Color(0xFFC9A227),
)

/** Slightly warmer brass for the midnight dark theme. */
internal val DarkBrandColors = BrandColors(
    brass = Color(0xFFD9B44A),
    onBrass = Color(0xFF2A2000),
    brassSoft = Color(0xFF3A3115),
    brassOnInk = Color(0xFFD9B44A),
)

/** Brand colors of the current theme; set by [DocVaultTheme]. */
val LocalBrandColors = staticCompositionLocalOf { LightBrandColors }
