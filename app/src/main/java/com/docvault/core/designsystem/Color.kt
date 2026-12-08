package com.docvault.core.designsystem

import androidx.compose.ui.graphics.Color

// Brand palette — "Sapphire Ledger" (section 16): cool slate neutrals, sapphire blue as the action
// color and the brand signature in both themes, a deep navy ink for the bands. Blue is the most
// widely liked color and reads as calm and trustworthy (banks, password managers); it also stays
// clear of the amber / orange / red that mean "expiring". Every text pair is ≥ 4.5:1
// (outline ≥ 3:1).

// Light — cool paper page, white cards, sapphire actions.
internal val PrimaryLight = Color(0xFF1D4ED8)
internal val OnPrimaryLight = Color(0xFFFFFFFF)
internal val PrimaryContainerLight = Color(0xFFDBEAFE)
internal val OnPrimaryContainerLight = Color(0xFF1E3A8A)
internal val SecondaryLight = Color(0xFF475569)
internal val OnSecondaryLight = Color(0xFFFFFFFF)
internal val SecondaryContainerLight = Color(0xFFE2E8F0)
internal val OnSecondaryContainerLight = Color(0xFF1E293B)
internal val TertiaryLight = Color(0xFF4338CA)
internal val OnTertiaryLight = Color(0xFFFFFFFF)
internal val TertiaryContainerLight = Color(0xFFE0E7FF)
internal val OnTertiaryContainerLight = Color(0xFF312E81)
internal val ErrorLight = Color(0xFFB91C1C)
internal val OnErrorLight = Color(0xFFFFFFFF)
internal val ErrorContainerLight = Color(0xFFFEE2E2)
internal val OnErrorContainerLight = Color(0xFF7F1D1D)
internal val BackgroundLight = Color(0xFFF8FAFC)
internal val OnBackgroundLight = Color(0xFF0F172A)
internal val SurfaceLight = Color(0xFFF8FAFC)
internal val OnSurfaceLight = Color(0xFF0F172A)
internal val SurfaceVariantLight = Color(0xFFE2E8F0)
internal val OnSurfaceVariantLight = Color(0xFF475569)
internal val OutlineLight = Color(0xFF64748B)

// Dark — blue-black page, surfaces stepping up in cool slate, soft sapphire for actions.
internal val PrimaryDark = Color(0xFF8AB4F8)
internal val OnPrimaryDark = Color(0xFF0B2A5B)
internal val PrimaryContainerDark = Color(0xFF1E3A6E)
internal val OnPrimaryContainerDark = Color(0xFFDBEAFE)
internal val SecondaryDark = Color(0xFFB6C2D2)
internal val OnSecondaryDark = Color(0xFF1E293B)
internal val SecondaryContainerDark = Color(0xFF2A3442)
internal val OnSecondaryContainerDark = Color(0xFFE2E8F0)
internal val TertiaryDark = Color(0xFFA5B4FC)
internal val OnTertiaryDark = Color(0xFF1E1B4B)
internal val TertiaryContainerDark = Color(0xFF312E81)
internal val OnTertiaryContainerDark = Color(0xFFE0E7FF)
internal val ErrorDark = Color(0xFFF87171)
internal val OnErrorDark = Color(0xFF450A0A)
internal val ErrorContainerDark = Color(0xFF7F1D1D)
internal val OnErrorContainerDark = Color(0xFFFEE2E2)
internal val BackgroundDark = Color(0xFF0B0F14)
internal val OnBackgroundDark = Color(0xFFE8ECF2)
internal val SurfaceDark = Color(0xFF0B0F14)
internal val OnSurfaceDark = Color(0xFFE8ECF2)
internal val SurfaceVariantDark = Color(0xFF273140)
internal val OnSurfaceVariantDark = Color(0xFF9CA8B8)
internal val OutlineDark = Color(0xFF6B7685)

// Neutral roles (D56): cool slate greys from the same neutral palette as the surfaces above, so
// nothing falls back to Material's baseline (purple) colors when dynamic color is off or unavailable.

// Light
internal val SurfaceDimLight = Color(0xFFD9DFE7)
internal val SurfaceBrightLight = Color(0xFFF8FAFC)
internal val SurfaceContainerLowestLight = Color(0xFFFFFFFF)
internal val SurfaceContainerLowLight = Color(0xFFF1F5F9)
internal val SurfaceContainerLight = Color(0xFFEBEFF5)
internal val SurfaceContainerHighLight = Color(0xFFE5EAF0)
internal val SurfaceContainerHighestLight = Color(0xFFE2E8F0)
internal val OutlineVariantLight = Color(0xFFDFE5EC)
internal val InverseSurfaceLight = Color(0xFF1E293B)
internal val InverseOnSurfaceLight = Color(0xFFF1F5F9)
internal val InversePrimaryLight = PrimaryDark
internal val ScrimLight = Color(0xFF000000)

// Dark
internal val SurfaceDimDark = Color(0xFF0B0F14)
internal val SurfaceBrightDark = Color(0xFF303844)
internal val SurfaceContainerLowestDark = Color(0xFF070A0E)
internal val SurfaceContainerLowDark = Color(0xFF12171E)
internal val SurfaceContainerDark = Color(0xFF171D25)
internal val SurfaceContainerHighDark = Color(0xFF1F2630)
internal val SurfaceContainerHighestDark = Color(0xFF273140)
internal val OutlineVariantDark = Color(0xFF252C36)
internal val InverseSurfaceDark = Color(0xFFE2E8F0)
internal val InverseOnSurfaceDark = Color(0xFF171D25)
// The soft dark primary would vanish on the light inverse surface; the light theme's sapphire keeps
// the snackbar action on brand (5.6:1).
internal val InversePrimaryDark = PrimaryLight
internal val ScrimDark = Color(0xFF000000)
