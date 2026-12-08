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

/** Headlines sit slightly tighter; geometric type reads crisper a little closed up. */
private val HeadlineLetterSpacing = (-0.25).sp

/** One instance of a variable font ([res]) at [weight]. */
@OptIn(ExperimentalTextApi::class)
private fun variable(res: Int, weight: FontWeight) =
    Font(res, weight = weight, variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))

/**
 * Outfit (SIL OFL 1.1, bundled in `res/font`, section 15): a geometric sans for the wordmark,
 * display and headline styles, screen titles and big numerals. (`Font` with `variationSettings` is
 * still marked experimental; variable fonts in resources are fully supported from API 26, our
 * minSdk.)
 */
private val Outfit = FontFamily(
    variable(R.font.outfit, FontWeight.Normal),
    variable(R.font.outfit, FontWeight.Medium),
    variable(R.font.outfit, FontWeight.SemiBold),
    variable(R.font.outfit, FontWeight.Bold),
)

/** Work Sans (SIL OFL 1.1, section 15): everything you read or type. */
private val WorkSans = FontFamily(
    variable(R.font.work_sans, FontWeight.Normal),
    variable(R.font.work_sans, FontWeight.Medium),
    variable(R.font.work_sans, FontWeight.SemiBold),
)

private fun TextStyle.headline(weight: FontWeight): TextStyle =
    copy(fontFamily = Outfit, fontWeight = weight, letterSpacing = HeadlineLetterSpacing)

/**
 * Work Sans is already open-set, so body text drops Material's extra tracking (0.25–0.5 sp) to
 * 0 and labels keep only a touch (0.1 sp).
 */
private fun TextStyle.body(weight: FontWeight? = null, tracking: Float = 0f): TextStyle =
    copy(fontFamily = WorkSans, fontWeight = weight ?: fontWeight, letterSpacing = tracking.sp)

/**
 * Material 3 type scale ("Midnight Vault", section 15): Outfit for display and headline styles
 * and for `titleLarge` (top bar / screen titles); Work Sans for everything you read or type.
 *
 * The styles the app uses, by role (two weights per screen at most):
 * 1. Wordmark — `displaySmall` / `headlineSmall` ("Tijori" on Home).
 * 2. Numerals — [numeralLarge] / [numeralMedium] (days left, counts, amounts in hero spots).
 * 3. Screen titles — `headlineMedium` (expanded top bars, lock screen), `titleLarge` (collapsed
 *    bars), `headlineSmall` (dialogs, empty states).
 * 4. Section and card titles — `titleMedium` / `titleSmall` (Work Sans, semibold).
 * 5. Body — `bodyLarge` / `bodyMedium`.
 * 6. Supporting text — `bodySmall`.
 * 7. Labels — `labelLarge` / `labelMedium` / `labelSmall` (chips, pills, captions).
 * Sizes come from these styles only; no ad-hoc `copy(fontSize = …)` (auto-size min/max excepted).
 */
internal val DocVaultTypography = Typography(
    displayLarge = Base.displayLarge.headline(FontWeight.SemiBold),
    displayMedium = Base.displayMedium.headline(FontWeight.SemiBold),
    displaySmall = Base.displaySmall.headline(FontWeight.SemiBold),
    headlineLarge = Base.headlineLarge.headline(FontWeight.SemiBold),
    headlineMedium = Base.headlineMedium.headline(FontWeight.SemiBold),
    headlineSmall = Base.headlineSmall.headline(FontWeight.SemiBold),
    titleLarge = Base.titleLarge.headline(FontWeight.SemiBold),
    titleMedium = Base.titleMedium.body(FontWeight.SemiBold),
    titleSmall = Base.titleSmall.body(FontWeight.SemiBold),
    bodyLarge = Base.bodyLarge.body(),
    bodyMedium = Base.bodyMedium.body(),
    bodySmall = Base.bodySmall.body(),
    labelLarge = Base.labelLarge.body(FontWeight.SemiBold, tracking = 0.1f),
    labelMedium = Base.labelMedium.body(FontWeight.Medium, tracking = 0.1f),
    labelSmall = Base.labelSmall.body(FontWeight.Medium, tracking = 0.4f),
)

/** Big Outfit figures for hero spots (Home stats). Tabular, so changing counts don't jiggle. */
private val NumeralLarge = TextStyle(
    fontFamily = Outfit,
    fontWeight = FontWeight.SemiBold,
    fontSize = 36.sp,
    lineHeight = 40.sp,
    letterSpacing = (-0.5).sp,
    fontFeatureSettings = "tnum",
)

/** Medium Outfit figures (days left, amounts). */
private val NumeralMedium = TextStyle(
    fontFamily = Outfit,
    fontWeight = FontWeight.SemiBold,
    fontSize = 28.sp,
    lineHeight = 32.sp,
    letterSpacing = HeadlineLetterSpacing,
    fontFeatureSettings = "tnum",
)

/** Large Outfit numerals: counts in the Home vault card. */
@Suppress("UnusedReceiverParameter")
val Typography.numeralLarge: TextStyle get() = NumeralLarge

/** Medium Outfit numerals: days left, amounts in hero spots. */
@Suppress("UnusedReceiverParameter")
val Typography.numeralMedium: TextStyle get() = NumeralMedium

/**
 * Same style with tabular (fixed-width) figures, so amounts, day counts and dates line up
 * in columns and don't jiggle when they change.
 */
fun TextStyle.tabularNumbers(): TextStyle = copy(fontFeatureSettings = "tnum")
