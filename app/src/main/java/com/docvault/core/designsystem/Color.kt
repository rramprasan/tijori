package com.docvault.core.designsystem

import androidx.compose.ui.graphics.Color

// Brand palette: deep teal ("vault") with a warm amber accent for due/expiry highlights.

// Light
internal val PrimaryLight = Color(0xFF0B5563)
internal val OnPrimaryLight = Color(0xFFFFFFFF)
internal val PrimaryContainerLight = Color(0xFFB7EAF5)
internal val OnPrimaryContainerLight = Color(0xFF001F26)
internal val SecondaryLight = Color(0xFF4A6268)
internal val OnSecondaryLight = Color(0xFFFFFFFF)
internal val SecondaryContainerLight = Color(0xFFCDE7ED)
internal val OnSecondaryContainerLight = Color(0xFF051F24)
internal val TertiaryLight = Color(0xFF8A5100)
internal val OnTertiaryLight = Color(0xFFFFFFFF)
internal val TertiaryContainerLight = Color(0xFFFFDCBC)
internal val OnTertiaryContainerLight = Color(0xFF2C1600)
internal val ErrorLight = Color(0xFFBA1A1A)
internal val OnErrorLight = Color(0xFFFFFFFF)
internal val ErrorContainerLight = Color(0xFFFFDAD6)
internal val OnErrorContainerLight = Color(0xFF410002)
internal val BackgroundLight = Color(0xFFF6FAFB)
internal val OnBackgroundLight = Color(0xFF171D1E)
internal val SurfaceLight = Color(0xFFF6FAFB)
internal val OnSurfaceLight = Color(0xFF171D1E)
internal val SurfaceVariantLight = Color(0xFFDBE4E6)
internal val OnSurfaceVariantLight = Color(0xFF3F484A)
internal val OutlineLight = Color(0xFF6F797B)

// Dark — "midnight vault" (section 11): near-black teal background, surfaces stepping up
// ~4 % in tone, a slightly brighter teal primary, subtler outlines.
internal val PrimaryDark = Color(0xFF8ADCEE)
internal val OnPrimaryDark = Color(0xFF00363F)
internal val PrimaryContainerDark = Color(0xFF004E5A)
internal val OnPrimaryContainerDark = Color(0xFFB7EAF5)
internal val SecondaryDark = Color(0xFFB1CBD1)
internal val OnSecondaryDark = Color(0xFF1C3439)
internal val SecondaryContainerDark = Color(0xFF334A50)
internal val OnSecondaryContainerDark = Color(0xFFCDE7ED)
internal val TertiaryDark = Color(0xFFFFB86C)
internal val OnTertiaryDark = Color(0xFF4A2800)
internal val TertiaryContainerDark = Color(0xFF693C00)
internal val OnTertiaryContainerDark = Color(0xFFFFDCBC)
internal val ErrorDark = Color(0xFFFFB4AB)
internal val OnErrorDark = Color(0xFF690005)
internal val ErrorContainerDark = Color(0xFF93000A)
internal val OnErrorContainerDark = Color(0xFFFFDAD6)
internal val BackgroundDark = Color(0xFF0A1214)
internal val OnBackgroundDark = Color(0xFFDEE3E5)
internal val SurfaceDark = Color(0xFF0A1214)
internal val OnSurfaceDark = Color(0xFFDEE3E5)
internal val SurfaceVariantDark = Color(0xFF2A3639)
internal val OnSurfaceVariantDark = Color(0xFFBFC8CA)
internal val OutlineDark = Color(0xFF899294)

// Neutral roles (section 10, D56): teal-tinted greys from the same neutral palette as the
// surfaces above, so nothing falls back to Material's baseline (purple) colors when dynamic
// color is off or unavailable.

// Light
internal val SurfaceDimLight = Color(0xFFD5DBDC)
internal val SurfaceBrightLight = Color(0xFFF6FAFB)
internal val SurfaceContainerLowestLight = Color(0xFFFFFFFF)
internal val SurfaceContainerLowLight = Color(0xFFEFF5F6)
internal val SurfaceContainerLight = Color(0xFFE9EFF0)
internal val SurfaceContainerHighLight = Color(0xFFE3E9EA)
internal val SurfaceContainerHighestLight = Color(0xFFDEE3E5)
internal val OutlineVariantLight = Color(0xFFBFC8CA)
internal val InverseSurfaceLight = Color(0xFF2B3133)
internal val InverseOnSurfaceLight = Color(0xFFECF2F3)
internal val InversePrimaryLight = PrimaryDark
internal val ScrimLight = Color(0xFF000000)

// Dark
internal val SurfaceDimDark = Color(0xFF0A1214)
internal val SurfaceBrightDark = Color(0xFF2E3B3E)
internal val SurfaceContainerLowestDark = Color(0xFF060C0E)
internal val SurfaceContainerLowDark = Color(0xFF111A1D)
internal val SurfaceContainerDark = Color(0xFF162124)
internal val SurfaceContainerHighDark = Color(0xFF1D292C)
internal val SurfaceContainerHighestDark = Color(0xFF253235)
internal val OutlineVariantDark = Color(0xFF2C3A3D)
internal val InverseSurfaceDark = Color(0xFFDEE3E5)
internal val InverseOnSurfaceDark = Color(0xFF1D292C)
internal val InversePrimaryDark = PrimaryLight
internal val ScrimDark = Color(0xFF000000)
