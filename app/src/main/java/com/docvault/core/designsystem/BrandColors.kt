package com.docvault.core.designsystem

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Brand colors that are not Material roles, so "Match wallpaper colors" never replaces them
 * (section 16, Sapphire Ledger).
 *
 * The **signature** is sapphire blue. Used **only for brand moments** — the vault status dot on
 * Home, the lock / unlock keyhole, onboarding, the "saved" seal, the selected-tab dot — never on data
 * or urgency (red / orange / amber keep that meaning), at most one signature thing per screen.
 *
 * The **ink** is the deep navy of the Home vault band and the payment-card face; [onInk] is text and
 * icons on it.
 *
 * Every tone keeps ≥ 3:1 contrast against what it sits on:
 * @property signature on the theme's surfaces (light 4.9:1, dark 8.6:1).
 * @property onSignature text / icons on a [signature] fill.
 * @property signatureSoft a quiet blue container (badges, the seal's halo).
 * @property signatureOnInk on [ink] (light 9.6:1, dark 7.1:1).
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

/** Sapphire on cool paper; the vault band is deep navy with a bright sky blue on it. */
internal val LightBrandColors = BrandColors(
    signature = Color(0xFF2563EB),
    onSignature = Color(0xFFFFFFFF),
    signatureSoft = Color(0xFFDBEAFE),
    signatureOnInk = Color(0xFF93C5FD),
    ink = Color(0xFF0F172A),
    inkDeep = Color(0xFF020617),
    onInk = Color(0xFFF8FAFC),
)

/** Soft sapphire for the dark theme; the ink lifts one cool step above the blue-black page. */
internal val DarkBrandColors = BrandColors(
    signature = Color(0xFF8AB4F8),
    onSignature = Color(0xFF0B2A5B),
    signatureSoft = Color(0xFF1E2A44),
    signatureOnInk = Color(0xFF8AB4F8),
    ink = Color(0xFF1A2333),
    inkDeep = Color(0xFF0D121A),
    onInk = Color(0xFFE8ECF2),
)

/** Brand colors of the current theme; set by [DocVaultTheme]. */
val LocalBrandColors = staticCompositionLocalOf { LightBrandColors }
