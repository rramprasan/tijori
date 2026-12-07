package com.docvault.feature.cards.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.docvault.R
import com.docvault.core.designsystem.Dimens
import com.docvault.core.designsystem.PreviewSurface
import com.docvault.core.designsystem.ThemePreviews
import com.docvault.feature.cards.domain.Card
import com.docvault.feature.cards.domain.CardNumberState

/**
 * The top of a card's page (section 13): the [CardFace], Show / Copy number (each behind a
 * fingerprint or PIN), a note when only the last 4 digits are kept, and "Card lost? Call the bank"
 * when a helpline is set (opens the dialer, so no permission is needed).
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun CardDetailSection(
    card: Card,
    bank: String?,
    revealedNumber: String?,
    onReveal: () -> Unit,
    onHide: () -> Unit,
    onCopy: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Dimens.space12)) {
        CardFace(card = card, bank = bank, revealedNumber = revealedNumber)
        when (card.numberState) {
            CardNumberState.FULL -> FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.space8)) {
                FilledTonalButton(
                    onClick = if (revealedNumber == null) onReveal else onHide,
                    modifier = Modifier.heightIn(min = Dimens.minTouchTarget),
                ) {
                    Text(stringResource(if (revealedNumber == null) R.string.card_reveal else R.string.card_hide))
                }
                OutlinedButton(onClick = onCopy, modifier = Modifier.heightIn(min = Dimens.minTouchTarget)) {
                    Text(stringResource(R.string.card_copy_number))
                }
            }
            CardNumberState.LAST4_ONLY -> CardNote(stringResource(R.string.card_last4_only_note))
            CardNumberState.NEEDS_REENTRY -> CardNote(stringResource(R.string.card_number_reenter_note))
        }
        card.helplinePhone?.let { phone ->
            OutlinedButton(
                onClick = { context.dial(phone) },
                modifier = Modifier.fillMaxWidth().heightIn(min = Dimens.minTouchTarget),
            ) {
                Icon(Icons.Filled.Phone, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(stringResource(R.string.card_block_call, phone), modifier = Modifier.padding(start = Dimens.space8))
            }
        }
    }
}

@Composable
private fun CardNote(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Opens the dialer with [phone] filled in (`ACTION_DIAL`: no CALL_PHONE permission). */
private fun Context.dial(phone: String) {
    val number = phone.filter { it.isDigit() || it == '+' }
    try {
        startActivity(Intent(Intent.ACTION_DIAL, "tel:$number".toUri()))
    } catch (_: ActivityNotFoundException) {
        android.widget.Toast.makeText(this, R.string.card_no_dialer, android.widget.Toast.LENGTH_LONG).show()
    }
}

/** "Don't add the back of the card: it shows the CVV." (Add / Edit, above the files of a card.) */
@Composable
fun CardBackWarning(modifier: Modifier = Modifier) {
    androidx.compose.foundation.layout.Row(modifier, horizontalArrangement = Arrangement.spacedBy(Dimens.space8)) {
        Icon(
            painter = painterResource(R.drawable.ic_category_card),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = stringResource(R.string.card_back_warning),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@ThemePreviews
@Composable
private fun CardDetailSectionPreview() {
    PreviewSurface {
        CardDetailSection(
            card = CardPreviewSamples.credit,
            bank = "HDFC Bank",
            revealedNumber = null,
            onReveal = {},
            onHide = {},
            onCopy = {},
            modifier = Modifier.padding(Dimens.screenPadding),
        )
    }
}
