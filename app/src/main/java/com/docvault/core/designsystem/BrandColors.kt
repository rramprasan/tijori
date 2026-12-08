package com.docvault.core.designsystem

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Brand colors that are not Material roles, so "Match wallpaper colors" never replaces them
 * (section 15, Midnight Vault).
 *
 * The **signature** is the "secure" emerald. Used **only for brand moments** — the vault status dot
 * on Home, the lock / unlock keyhole, onboarding, the "saved" seal, the selected-tab dot — never on
 * data or urgency (red / amber keep that meaning), at most one signature thing per screen.
 *
 * The **ink** is the deep navy of the Home vault card and the payment-card face; [onInk] is text
 * and icons on it.
 *
 * Every tone keeps ≥ 3:1 contrast against what it sits on:
 * @property signature on the theme's surfaces (light 5.2:1, dark 9.8:1).
 * @property onSignature text / icons on a [signature] fill.
 * @property signatureSoft a quiet emerald container (badges, the seal's halo).
 * @property signatureOnInk on [ink] (6:1).
 */
@Immutable
data class BrandColors(
    val signature: Color,
    val onSignature: Color,
    val signatureSoft: Color,
    val signatureOnInk: Color,
    val ink: Color,
    val inkDeep: Color,
    val onInk: Color,
)

internal val LightBrandColors = BrandColors(
    signature = Color(0xFF047857),
    onSignature = Color(0xFFFFFFFF),
    signatureSoft = Color(0xFFD1FAE5),
    signatureOnInk = Color(0xFF34D399),
    ink = Color(0xFF1E3A5F),
    inkDeep = Color(0xFF16304F),
    onInk = Color(0xFFFFFFFF),
)

/** Brighter emerald for the dark theme; the ink stays navy and steps down to the background. */
internal val DarkBrandColors = BrandColors(
    signature = Color(0xFF34D399),
    onSignature = Color(0xFF052E1F),
    signatureSoft = Color(0xFF0F3B2E),
    signatureOnInk = Color(0xFF34D399),
    ink = Color(0xFF1E3A5F),
    inkDeep = Color(0xFF111A2E),
    onInk = Color(0xFFE8EDF4),
)

/** Brand colors of the current theme; set by [DocVaultTheme]. */
val LocalBrandColors = staticCompositionLocalOf { LightBrandColors }
