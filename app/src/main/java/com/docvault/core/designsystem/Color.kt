package com.docvault.core.designsystem

import androidx.compose.ui.graphics.Color

// Brand palette — "Onyx & Gold" (section 16): warm stone neutrals, onyx as the action color in light,
// gold as the action color in dark and as the brand signature in both. Every text pair is ≥ 4.5:1
// (outline ≥ 3:1).

// Light — warm ivory page, white cards, onyx actions (like a private bank's statement paper).
internal val PrimaryLight = Color(0xFF1C1917)
internal val OnPrimaryLight = Color(0xFFFFFFFF)
internal val PrimaryContainerLight = Color(0xFFF4E8C6)
internal val OnPrimaryContainerLight = Color(0xFF3A2C06)
internal val SecondaryLight = Color(0xFF6B5D45)
internal val OnSecondaryLight = Color(0xFFFFFFFF)
internal val SecondaryContainerLight = Color(0xFFEDE5D3)
internal val OnSecondaryContainerLight = Color(0xFF2B2418)
internal val TertiaryLight = Color(0xFF8A6514)
internal val OnTertiaryLight = Color(0xFFFFFFFF)
internal val TertiaryContainerLight = Color(0xFFF6EBCB)
internal val OnTertiaryContainerLight = Color(0xFF3A2C06)
internal val ErrorLight = Color(0xFFB91C1C)
internal val OnErrorLight = Color(0xFFFFFFFF)
internal val ErrorContainerLight = Color(0xFFFEE2E2)
internal val OnErrorContainerLight = Color(0xFF7F1D1D)
internal val BackgroundLight = Color(0xFFF7F5F0)
internal val OnBackgroundLight = Color(0xFF1C1917)
internal val SurfaceLight = Color(0xFFF7F5F0)
internal val OnSurfaceLight = Color(0xFF1C1917)
internal val SurfaceVariantLight = Color(0xFFE2DDD3)
internal val OnSurfaceVariantLight = Color(0xFF57534E)
internal val OutlineLight = Color(0xFF78716C)

// Dark — warm near-black onyx, surfaces stepping up in warm greys, gold for actions.
internal val PrimaryDark = Color(0xFFE2B857)
internal val OnPrimaryDark = Color(0xFF241A02)
internal val PrimaryContainerDark = Color(0xFF4A3810)
internal val OnPrimaryContainerDark = Color(0xFFF7E7BE)
internal val SecondaryDark = Color(0xFFCFC3AE)
internal val OnSecondaryDark = Color(0xFF2B2418)
internal val SecondaryContainerDark = Color(0xFF3A3328)
internal val OnSecondaryContainerDark = Color(0xFFEDE5D3)
internal val TertiaryDark = Color(0xFFEBC56A)
internal val OnTertiaryDark = Color(0xFF2E2103)
internal val TertiaryContainerDark = Color(0xFF4A3810)
internal val OnTertiaryContainerDark = Color(0xFFF7E7BE)
internal val ErrorDark = Color(0xFFF87171)
internal val OnErrorDark = Color(0xFF450A0A)
internal val ErrorContainerDark = Color(0xFF7F1D1D)
internal val OnErrorContainerDark = Color(0xFFFEE2E2)
internal val BackgroundDark = Color(0xFF0F0E0C)
internal val OnBackgroundDark = Color(0xFFF2EEE6)
internal val SurfaceDark = Color(0xFF0F0E0C)
internal val OnSurfaceDark = Color(0xFFF2EEE6)
internal val SurfaceVariantDark = Color(0xFF2E2A25)
internal val OnSurfaceVariantDark = Color(0xFFA8A29E)
internal val OutlineDark = Color(0xFF7C756E)

// Neutral roles (D56): warm stone greys from the same neutral palette as the surfaces above, so
// nothing falls back to Material's baseline (purple) colors when dynamic color is off or unavailable.

// Light
internal val SurfaceDimLight = Color(0xFFDCD6CB)
internal val SurfaceBrightLight = Color(0xFFF7F5F0)
internal val SurfaceContainerLowestLight = Color(0xFFFFFFFF)
internal val SurfaceContainerLowLight = Color(0xFFF3F0EA)
internal val SurfaceContainerLight = Color(0xFFEEEAE2)
internal val SurfaceContainerHighLight = Color(0xFFE8E4DB)
internal val SurfaceContainerHighestLight = Color(0xFFE2DDD3)
internal val OutlineVariantLight = Color(0xFFE5E0D6)
internal val InverseSurfaceLight = Color(0xFF292524)
internal val InverseOnSurfaceLight = Color(0xFFF5F2EC)
internal val InversePrimaryLight = PrimaryDark
internal val ScrimLight = Color(0xFF000000)

// Dark
internal val SurfaceDimDark = Color(0xFF0F0E0C)
internal val SurfaceBrightDark = Color(0xFF36322C)
internal val SurfaceContainerLowestDark = Color(0xFF0A0908)
internal val SurfaceContainerLowDark = Color(0xFF161412)
internal val SurfaceContainerDark = Color(0xFF1C1A17)
internal val SurfaceContainerHighDark = Color(0xFF25221E)
internal val SurfaceContainerHighestDark = Color(0xFF2E2A25)
internal val OutlineVariantDark = Color(0xFF2C2925)
internal val InverseSurfaceDark = Color(0xFFEDE8DF)
internal val InverseOnSurfaceDark = Color(0xFF1C1A17)
// Darker than PrimaryLight's onyx would be useless on the light inverse surface; a deep gold keeps
// the snackbar action on brand (5.2:1).
internal val InversePrimaryDark = Color(0xFF7A5A11)
internal val ScrimDark = Color(0xFF000000)
