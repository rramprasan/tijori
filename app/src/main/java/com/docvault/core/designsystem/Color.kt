package com.docvault.core.designsystem

import androidx.compose.ui.graphics.Color

// Brand palette — "Midnight Vault" (section 15): slate-navy neutrals, emerald as the one action /
// "secure" accent, amber as tertiary. Every text pair is ≥ 4.5:1 (outline ≥ 3:1).

// Light
internal val PrimaryLight = Color(0xFF047857)
internal val OnPrimaryLight = Color(0xFFFFFFFF)
internal val PrimaryContainerLight = Color(0xFFD1FAE5)
internal val OnPrimaryContainerLight = Color(0xFF022C22)
internal val SecondaryLight = Color(0xFF1E3A5F)
internal val OnSecondaryLight = Color(0xFFFFFFFF)
internal val SecondaryContainerLight = Color(0xFFDBE6F3)
internal val OnSecondaryContainerLight = Color(0xFF0B1B30)
internal val TertiaryLight = Color(0xFFB45309)
internal val OnTertiaryLight = Color(0xFFFFFFFF)
internal val TertiaryContainerLight = Color(0xFFFEF3C7)
internal val OnTertiaryContainerLight = Color(0xFF451A03)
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

// Dark — the showcase theme: near-black navy background, surfaces stepping up in navy, emerald
// light instead of shadows.
internal val PrimaryDark = Color(0xFF34D399)
internal val OnPrimaryDark = Color(0xFF052E1F)
internal val PrimaryContainerDark = Color(0xFF065F46)
internal val OnPrimaryContainerDark = Color(0xFFD1FAE5)
internal val SecondaryDark = Color(0xFF9FB8D6)
internal val OnSecondaryDark = Color(0xFF0B1B30)
internal val SecondaryContainerDark = Color(0xFF1E3A5F)
internal val OnSecondaryContainerDark = Color(0xFFDBE6F3)
internal val TertiaryDark = Color(0xFFFBBF24)
internal val OnTertiaryDark = Color(0xFF3B2600)
internal val TertiaryContainerDark = Color(0xFF5C3D00)
internal val OnTertiaryContainerDark = Color(0xFFFEF3C7)
internal val ErrorDark = Color(0xFFF87171)
internal val OnErrorDark = Color(0xFF450A0A)
internal val ErrorContainerDark = Color(0xFF7F1D1D)
internal val OnErrorContainerDark = Color(0xFFFEE2E2)
internal val BackgroundDark = Color(0xFF0B1120)
internal val OnBackgroundDark = Color(0xFFE8EDF4)
internal val SurfaceDark = Color(0xFF0B1120)
internal val OnSurfaceDark = Color(0xFFE8EDF4)
internal val SurfaceVariantDark = Color(0xFF1C2640)
internal val OnSurfaceVariantDark = Color(0xFF94A3B8)
internal val OutlineDark = Color(0xFF64748B)

// Neutral roles (D56): slate greys from the same neutral palette as the surfaces above, so nothing
// falls back to Material's baseline (purple) colors when dynamic color is off or unavailable.

// Light
internal val SurfaceDimLight = Color(0xFFD8DEE6)
internal val SurfaceBrightLight = Color(0xFFF8FAFC)
internal val SurfaceContainerLowestLight = Color(0xFFFFFFFF)
internal val SurfaceContainerLowLight = Color(0xFFF4F7FA)
internal val SurfaceContainerLight = Color(0xFFEEF2F6)
internal val SurfaceContainerHighLight = Color(0xFFE8EDF3)
internal val SurfaceContainerHighestLight = Color(0xFFE2E8F0)
internal val OutlineVariantLight = Color(0xFFE2E8F0)
internal val InverseSurfaceLight = Color(0xFF1E293B)
internal val InverseOnSurfaceLight = Color(0xFFF1F5F9)
internal val InversePrimaryLight = PrimaryDark
internal val ScrimLight = Color(0xFF000000)

// Dark
internal val SurfaceDimDark = Color(0xFF0B1120)
internal val SurfaceBrightDark = Color(0xFF2A3550)
internal val SurfaceContainerLowestDark = Color(0xFF070C18)
internal val SurfaceContainerLowDark = Color(0xFF111A2B)
internal val SurfaceContainerDark = Color(0xFF151D2E)
internal val SurfaceContainerHighDark = Color(0xFF1C2640)
internal val SurfaceContainerHighestDark = Color(0xFF232E4A)
internal val OutlineVariantDark = Color(0xFF243049)
internal val InverseSurfaceDark = Color(0xFFE2E8F0)
internal val InverseOnSurfaceDark = Color(0xFF151D2E)
internal val InversePrimaryDark = PrimaryLight
internal val ScrimDark = Color(0xFF000000)
