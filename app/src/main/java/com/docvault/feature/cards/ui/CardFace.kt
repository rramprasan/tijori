package com.docvault.feature.cards.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.docvault.R
import com.docvault.core.designsystem.Dimens
import com.docvault.core.designsystem.LocalReducedMotion
import com.docvault.core.designsystem.PreviewSurface
import com.docvault.core.designsystem.ThemePreviews
import com.docvault.core.designsystem.tabularNumbers
import com.docvault.core.util.CardNumberFormat
import com.docvault.feature.cards.domain.Card
import com.docvault.feature.cards.domain.CardNetwork
import com.docvault.feature.cards.domain.CardNumberState
import com.docvault.feature.cards.domain.CardType

/** ISO/IEC 7810 ID-1: 85.60 × 53.98 mm. */
private const val CARD_ASPECT = 1.586f

/**
 * The card at the top of a card's page (section 13): bank, number, `MM/YY`, holder and the
 * network written as text (no logos: they're trademarks), on the deep "ink" of the Home hero.
 * Keeps the card's proportions but grows taller for large text instead of cutting it off.
 *
 * @param revealedNumber the full number, grouped, while revealed (30 s); null shows it masked.
 */
@Composable
fun CardFace(
    card: Card,
    bank: String?,
    revealedNumber: String?,
    modifier: Modifier = Modifier,
) {
    val ink = if (MaterialTheme.colorScheme.isLight()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer
    val onInk = if (MaterialTheme.colorScheme.isLight()) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onPrimaryContainer
    val spoken = cardSpoken(card)
    val revealedLabel = stringResource(R.string.card_number_shown_cd)
    BoxWithConstraints(modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = maxWidth / CARD_ASPECT)
                .clip(MaterialTheme.shapes.large)
                .background(Brush.linearGradient(listOf(ink, lerpToward(ink, onInk, 0.12f))))
                .padding(20.dp)
                // TalkBack reads the summary, never the full number unless it is shown (then the
                // digits on screen are read like any text).
                .clearAndSetSemantics {
                    contentDescription = if (revealedNumber != null) "$spoken. $revealedLabel: $revealedNumber" else spoken
                    liveRegion = LiveRegionMode.Polite
                },
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = bank ?: stringResource(CardTexts.typeRes(card.cardType)),
                    style = MaterialTheme.typography.titleMedium,
                    color = onInk,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(Dimens.space12))
                Text(
                    text = stringResource(CardTexts.typeRes(card.cardType)),
                    style = MaterialTheme.typography.labelLarge,
                    color = onInk.copy(alpha = 0.8f),
                )
            }
            Spacer(Modifier.size(Dimens.space16))
            val reduced = LocalReducedMotion.current
            AnimatedContent(
                targetState = revealedNumber ?: CardNumberFormat.masked(card.last4, card.network),
                transitionSpec = { if (reduced) fadeIn(snapSpec()) togetherWith fadeOut(snapSpec()) else fadeIn() togetherWith fadeOut() },
                label = "card number",
            ) { number ->
                Text(
                    text = number,
                    style = MaterialTheme.typography.titleLarge.tabularNumbers(),
                    color = onInk,
                )
            }
            if (card.numberState == CardNumberState.NEEDS_REENTRY) {
                Text(
                    text = stringResource(R.string.card_number_reenter),
                    style = MaterialTheme.typography.bodySmall,
                    color = onInk.copy(alpha = 0.85f),
                    modifier = Modifier.padding(top = Dimens.space4),
                )
            }
            Spacer(Modifier.size(Dimens.space16))
            Row(verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.card_face_valid_thru),
                        style = MaterialTheme.typography.labelSmall,
                        color = onInk.copy(alpha = 0.7f),
                    )
                    Text(
                        text = CardTexts.expiryShort(card),
                        style = MaterialTheme.typography.titleSmall.tabularNumbers(),
                        color = onInk,
                    )
                    card.holderName?.let {
                        Text(
                            text = it.uppercase(),
                            style = MaterialTheme.typography.labelLarge,
                            color = onInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = Dimens.space4),
                        )
                    }
                }
                Spacer(Modifier.width(Dimens.space12))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        painter = painterResource(R.drawable.ic_category_card),
                        contentDescription = null,
                        tint = onInk.copy(alpha = 0.7f),
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(Dimens.space4))
                    Text(
                        text = stringResource(CardTexts.networkRes(card.network)),
                        style = MaterialTheme.typography.titleSmall,
                        color = onInk,
                    )
                }
            }
        }
    }
}

private fun <T> snapSpec() = androidx.compose.animation.core.snap<T>()

private fun androidx.compose.material3.ColorScheme.isLight(): Boolean = surface.luminance() > 0.5f

private fun lerpToward(from: Color, to: Color, fraction: Float): Color =
    androidx.compose.ui.graphics.lerp(from, to, fraction)

internal object CardPreviewSamples {
    val credit = Card(
        documentId = 1,
        cardType = CardType.CREDIT,
        network = CardNetwork.VISA,
        holderName = "Riya Sharma",
        last4 = "4821",
        numberState = CardNumberState.FULL,
        expiryMonth = 8,
        expiryYear = 2028,
        dueDay = 18,
        statementDay = 1,
        creditLimit = 15_000_000,
        helplinePhone = "1800 202 6161",
    )
    val amex = credit.copy(network = CardNetwork.AMEX, cardType = CardType.CREDIT, holderName = null, last4 = "1005")
    val lost = credit.copy(network = CardNetwork.RUPAY, cardType = CardType.DEBIT, numberState = CardNumberState.NEEDS_REENTRY)
}

@ThemePreviews
@Composable
private fun CardFacePreview() {
    PreviewSurface {
        Column(Modifier.padding(Dimens.screenPadding), verticalArrangement = Arrangement.spacedBy(Dimens.space16)) {
            CardFace(CardPreviewSamples.credit, bank = "HDFC Bank", revealedNumber = null)
            CardFace(CardPreviewSamples.amex, bank = "American Express", revealedNumber = "3782 822463 10005")
            CardFace(CardPreviewSamples.lost, bank = null, revealedNumber = null)
        }
    }
}
