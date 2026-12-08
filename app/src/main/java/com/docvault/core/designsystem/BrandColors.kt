package com.docvault.core.designsystem

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Brand colors that are not Material roles, so "Match wallpaper colors" never replaces them
 * (section 16, Onyx & Gold).
 *
 * The **signature** is gold. Used **only for brand moments** — the vault status dot on Home, the
 * lock / unlock keyhole, onboarding, the "saved" seal, the selected-tab dot — never on data or
 * urgency (red / amber keep that meaning), at most one signature thing per screen.
 *
 * The **ink** is the onyx of the Home vault card and the payment-card face; [onInk] is text and
 * icons on it.
 *
 * Every tone keeps ≥ 3:1 contrast against what it sits on:
 * @property signature on the theme's surfaces (light 4.1:1, dark 9.3:1).
 * @property onSignature text / icons on a [signature] fill.
 * @property signatureSoft a quiet gold container (badges, the seal's halo).
 * @property signatureOnInk on [ink] (light 9.4:1, dark 7.5:1).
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

/** Deep antique gold on ivory; the vault card is solid onyx with bright gold on it. */
internal val LightBrandColors = BrandColors(
    signature = Color(0xFF9A7113),
    onSignature = Color(0xFFFFFFFF),
    signatureSoft = Color(0xFFF4E8C6),
    signatureOnInk = Color(0xFFE2B857),
    ink = Color(0xFF1C1917),
    inkDeep = Color(0xFF0C0A09),
    onInk = Color(0xFFFAF7F0),
)

/** Bright gold for the dark theme; the ink lifts one warm step above the onyx page. */
internal val DarkBrandColors = BrandColors(
    signature = Color(0xFFE2B857),
    onSignature = Color(0xFF241A02),
    signatureSoft = Color(0xFF3A2D0E),
    signatureOnInk = Color(0xFFE2B857),
    ink = Color(0xFF302B24),
    inkDeep = Color(0xFF151311),
    onInk = Color(0xFFF2EEE6),
)

/** Brand colors of the current theme; set by [DocVaultTheme]. */
val LocalBrandColors = staticCompositionLocalOf { LightBrandColors }
