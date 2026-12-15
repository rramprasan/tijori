package com.docvault.feature.home.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.docvault.R
import com.docvault.core.designsystem.Dimens
import com.docvault.core.designsystem.PreviewSurface
import com.docvault.core.designsystem.ThemePreviews
import com.docvault.core.designsystem.component.RollingText
import com.docvault.core.designsystem.component.rememberRollDirection
import com.docvault.core.designsystem.numeralMedium
import com.docvault.core.designsystem.tabularNumbers
import com.docvault.core.designsystem.urgencyColors
import com.docvault.feature.documents.domain.ExpiryUrgency
import com.docvault.feature.money.domain.BillTotal
import com.docvault.feature.money.ui.MoneyText

/** Home's money card (section 17): "Spent this month ₹42,300" and what is due; tap for the Money tab. */
@Composable
internal fun HomeMoneyCard(money: HomeMoney, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = 72.dp)
                .padding(horizontal = Dimens.cardPadding, vertical = Dimens.space12)
                .semantics(mergeDescendants = true) {},
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painterResource(R.drawable.ic_payments),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp),
            )
            Spacer(Modifier.width(Dimens.space16))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    stringResource(R.string.home_money_spent),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                RollingText(
                    text = MoneyText.amount(money.spentMinor, money.currencyCode),
                    rollUp = rememberRollDirection(money.spentMinor),
                    style = MaterialTheme.typography.numeralMedium.tabularNumbers(),
                )
                Text(
                    pluralStringResource(R.plurals.money_transaction_count, money.transactionCount, money.transactionCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                dueThisWeek(money)?.let { text ->
                    Text(
                        text,
                        style = MaterialTheme.typography.bodyMedium.tabularNumbers(),
                        modifier = Modifier.padding(top = Dimens.space4),
                    )
                }
                if (money.overdueCount > 0) {
                    Text(
                        pluralStringResource(R.plurals.home_money_overdue, money.overdueCount, money.overdueCount),
                        style = MaterialTheme.typography.bodyMedium,
                        color = urgencyColors(ExpiryUrgency.EXPIRED).accent,
                    )
                }
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * "₹18,450 due this week · 3". Bills that vary or are in another currency have no known amount:
 * "At least ₹…", or only how many there are (D173). Null when nothing is due.
 */
@Composable
private fun dueThisWeek(money: HomeMoney): String? {
    val due = money.dueThisWeek
    val amount = MoneyText.amount(due.knownMinor, money.currencyCode)
    return when {
        due.count == 0 -> null
        due.unknownCount == due.count -> pluralStringResource(R.plurals.home_money_due_week_unknown, due.count, due.count)
        due.unknownCount > 0 -> stringResource(R.string.home_money_due_week_least, amount, due.count)
        else -> stringResource(R.string.home_money_due_week, amount, due.count)
    }
}

/**
 * "Track bills and EMIs too?" (section 17, D138): shown once while Money is off; the action opens
 * Settings, where the "Track money" switch is. Either button puts it away for good.
 */
@Composable
internal fun HomeMoneyPrompt(onOpenSettings: () -> Unit, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(start = Dimens.cardPadding, top = Dimens.space12, bottom = Dimens.space16)) {
            Row(verticalAlignment = Alignment.Top) {
                Icon(
                    painterResource(R.drawable.ic_payments),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = Dimens.space12).size(24.dp),
                )
                Spacer(Modifier.width(Dimens.space16))
                Column(Modifier.weight(1f).padding(top = Dimens.space8), verticalArrangement = Arrangement.spacedBy(Dimens.space4)) {
                    Text(stringResource(R.string.home_money_prompt_title), style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(R.string.home_money_prompt_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.home_money_prompt_dismiss))
                }
            }
            FilledTonalButton(
                onClick = onOpenSettings,
                modifier = Modifier.padding(start = 40.dp, top = Dimens.space8),
            ) { Text(stringResource(R.string.home_money_prompt_action)) }
        }
    }
}

@ThemePreviews
@Composable
private fun HomeMoneyCardsPreview() {
    PreviewSurface {
        Column(Modifier.padding(Dimens.screenPadding), verticalArrangement = Arrangement.spacedBy(Dimens.space16)) {
            HomeMoneyCard(
                HomeMoney(
                    spentMinor = 4_230_000,
                    currencyCode = "INR",
                    transactionCount = 23,
                    dueThisWeek = BillTotal(knownMinor = 1_845_000, count = 3),
                    overdueCount = 1,
                ),
                onClick = {},
            )
            HomeMoneyPrompt(onOpenSettings = {}, onDismiss = {})
        }
    }
}
