package com.docvault.core.designsystem

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.docvault.R

private val Base = Typography()

/** Headlines sit slightly tighter; quieter, more "set" than the defaults. */
private val HeadlineLetterSpacing = (-0.25).sp

/**
 * Fraunces settings shared by every weight: optical size tuned for headline sizes, a little
 * softness for a calmer, rounder serif, and no "wonky" alternates (D59).
 */
private fun frauncesSettings(weight: FontWeight) = FontVariation.Settings(
    FontVariation.weight(weight.weight),
    FontVariation.Setting("opsz", 48f),
    FontVariation.Setting("SOFT", 50f),
    FontVariation.Setting("WONK", 0f),
)

/**
 * Fraunces (SIL OFL 1.1, bundled in `res/font`, D59): the variable font, instanced at the weights
 * the display and headline styles use. Only the wordmark, display and headline styles use it;
 * everything else stays on the system font. (`Font` with `variationSettings` is still marked
 * experimental; variable fonts in resources are fully supported from API 26, our minSdk.)
 */
@OptIn(ExperimentalTextApi::class)
private val Fraunces = FontFamily(
    Font(R.font.fraunces, weight = FontWeight.Normal, variationSettings = frauncesSettings(FontWeight.Normal)),
    Font(R.font.fraunces, weight = FontWeight.SemiBold, variationSettings = frauncesSettings(FontWeight.SemiBold)),
)

private fun TextStyle.headline(weight: FontWeight): TextStyle =
    copy(fontFamily = Fraunces, fontWeight = weight, letterSpacing = HeadlineLetterSpacing)

/**
 * Material 3 type scale ("editorial type", section 11): Fraunces for display and headline styles
 * and for `titleLarge` (top bar / screen titles); the system font for everything you read or type.
 *
 * The styles the app uses, by role (two weights per screen at most):
 * 1. Wordmark — `displaySmall` ("Tijori" on Home).
 * 2. Numerals — [numeralLarge] / [numeralMedium] (days left, counts, amounts in hero spots).
 * 3. Screen titles — `headlineMedium` (expanded top bars, lock screen), `titleLarge` (collapsed
 *    bars), `headlineSmall` (dialogs, empty states).
 * 4. Section and card titles — `titleMedium` / `titleSmall` (system, semibold).
 * 5. Body — `bodyLarge` / `bodyMedium`.
 * 6. Supporting text — `bodySmall`.
 * 7. Labels — `labelLarge` / `labelMedium` / `labelSmall` (chips, pills, captions).
 * Sizes come from these styles only; no ad-hoc `copy(fontSize = …)` (auto-size min/max excepted).
 */
internal val DocVaultTypography = Typography(
    displayLarge = Base.displayLarge.headline(FontWeight.Normal),
    displayMedium = Base.displayMedium.headline(FontWeight.Normal),
    displaySmall = Base.displaySmall.headline(FontWeight.Normal),
    headlineLarge = Base.headlineLarge.headline(FontWeight.SemiBold),
    headlineMedium = Base.headlineMedium.headline(FontWeight.SemiBold),
    headlineSmall = Base.headlineSmall.headline(FontWeight.SemiBold),
    titleLarge = Base.titleLarge.headline(FontWeight.SemiBold),
    titleMedium = Base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    titleSmall = Base.titleSmall,
    bodyLarge = Base.bodyLarge,
    bodyMedium = Base.bodyMedium,
    bodySmall = Base.bodySmall,
    labelLarge = Base.labelLarge,
    labelMedium = Base.labelMedium,
    labelSmall = Base.labelSmall.copy(letterSpacing = (Base.labelSmall.letterSpacing.value + 0.5f).sp),
)

/** Big Fraunces figures for hero spots (Home stats). Tabular, so changing counts don't jiggle. */
private val NumeralLarge = TextStyle(
    fontFamily = Fraunces,
    fontWeight = FontWeight.Normal,
    fontSize = 40.sp,
    lineHeight = 44.sp,
    letterSpacing = (-0.5).sp,
    fontFeatureSettings = "tnum",
)

/** Medium Fraunces figures (days left on the "Expiring soon" cards). */
private val NumeralMedium = TextStyle(
    fontFamily = Fraunces,
    fontWeight = FontWeight.SemiBold,
    fontSize = 28.sp,
    lineHeight = 32.sp,
    letterSpacing = HeadlineLetterSpacing,
    fontFeatureSettings = "tnum",
)

/** Large Fraunces numerals (section 11): counts in the Home hero. */
@Suppress("UnusedReceiverParameter")
val Typography.numeralLarge: TextStyle get() = NumeralLarge

/** Medium Fraunces numerals (section 11): days left, amounts in hero spots. */
@Suppress("UnusedReceiverParameter")
val Typography.numeralMedium: TextStyle get() = NumeralMedium

/**
 * Same style with tabular (fixed-width) figures, so amounts, day counts and dates line up
 * in columns and don't jiggle when they change.
 */
fun TextStyle.tabularNumbers(): TextStyle = copy(fontFeatureSettings = "tnum")
