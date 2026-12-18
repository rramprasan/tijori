package com.docvault.feature.money.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.docvault.R
import com.docvault.core.designsystem.Dimens
import com.docvault.core.designsystem.PreviewSurface
import com.docvault.core.designsystem.ThemePreviews
import com.docvault.core.designsystem.tabularNumbers
import com.docvault.feature.money.domain.MoneyTransaction
import com.docvault.feature.money.domain.TransactionKind
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

/** `‹ December 2026 ›`: the month a Money screen shows. TalkBack hears the month when it changes. */
@Composable
fun MonthSwitcher(
    month: YearMonth,
    canGoForward: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    PeriodSwitcher(
        title = MoneyText.month(month),
        previousLabel = stringResource(R.string.money_month_previous),
        nextLabel = stringResource(R.string.money_month_next),
        canGoForward = canGoForward,
        onPrevious = onPrevious,
        onNext = onNext,
        modifier = modifier,
    )
}

/** `‹ title ›`: a month, or a year in a report. */
@Composable
fun PeriodSwitcher(
    title: String,
    previousLabel: String,
    nextLabel: String,
    canGoForward: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onPrevious) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = previousLabel)
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .weight(1f)
                .semantics {
                    heading()
                    liveRegion = LiveRegionMode.Polite
                },
        )
        IconButton(onClick = onNext, enabled = canGoForward) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = nextLabel)
        }
    }
}

/**
 * A name with its amount and a bar under them, [fraction] of the widest one long ("Where it went",
 * reports). With large text the amount goes below the name, so neither is cut off.
 * @param detail a line under the bar, such as the change from last month.
 * @param detailColor for a [detail] that needs attention (a budget reached); it always says so in words too.
 */
@Composable
fun AmountBarRow(
    name: String,
    amount: String,
    fraction: Float,
    color: Color,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    detail: String? = null,
    detailColor: Color = Color.Unspecified,
    icon: @Composable () -> Unit,
) {
    val stacked = LocalDensity.current.fontScale >= STACKED_FONT_SCALE
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .heightIn(min = 48.dp)
            // With the amount below the name the row is full height: keep the bar clear of its rounded corner.
            .padding(vertical = if (stacked) Dimens.space12 else Dimens.space4)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon()
        Spacer(Modifier.width(Dimens.space12))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.space4)) {
            if (stacked) {
                Text(name, style = MaterialTheme.typography.bodyMedium)
                Text(amount, style = MaterialTheme.typography.bodyMedium.tabularNumbers())
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text(amount, style = MaterialTheme.typography.bodyMedium.tabularNumbers())
                }
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(fraction.coerceIn(0f, 1f))
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(3.dp))
                        .background(color),
                )
            }
            if (detail != null) {
                Text(
                    detail,
                    style = MaterialTheme.typography.bodySmall.tabularNumbers(),
                    color = detailColor.takeOrElse { MaterialTheme.colorScheme.onSurfaceVariant },
                )
            }
        }
    }
}

/** A quiet capitals heading with an optional action ("See all"), like Home's section headers. */
@Composable
fun MoneySectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    action: @Composable () -> Unit = {},
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = Dimens.minTouchTarget),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title.uppercase(Locale.getDefault()),
            style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 1.4.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .weight(1f)
                .semantics {
                    heading()
                    contentDescription = title
                },
        )
        action()
    }
}

/** "Today", "Yesterday" or "Mon, 14 Dec" above a day's transactions. */
@Composable
fun DayHeader(date: LocalDate, today: LocalDate, modifier: Modifier = Modifier) {
    Text(
        text = dayLabel(date, today),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier
            .fillMaxWidth()
            .padding(top = Dimens.space12, bottom = Dimens.space4)
            .semantics { heading() },
    )
}

/** The row's main words: the note, else the category (or "From → To" for a transfer). */
@Composable
fun transactionTitle(transaction: MoneyTransaction): String = when {
    !transaction.note.isNullOrBlank() -> transaction.note
    transaction.kind == TransactionKind.TRANSFER -> stringResource(
        R.string.money_transfer_between,
        transaction.accountName ?: stringResource(R.string.money_account_unknown),
        transaction.toAccountName ?: stringResource(R.string.money_account_unknown),
    )
    else -> transaction.categoryName ?: stringResource(R.string.money_no_category)
}

/** Category (when the title is the note) · Paid with · person, the parts that are set. */
@Composable
fun transactionDetails(transaction: MoneyTransaction): String {
    val parts = buildList {
        if (!transaction.note.isNullOrBlank()) {
            if (transaction.kind == TransactionKind.TRANSFER) {
                add(
                    stringResource(
                        R.string.money_transfer_between,
                        transaction.accountName ?: stringResource(R.string.money_account_unknown),
                        transaction.toAccountName ?: stringResource(R.string.money_account_unknown),
                    ),
                )
            } else {
                add(transaction.categoryName ?: stringResource(R.string.money_no_category))
            }
        }
        if (transaction.kind != TransactionKind.TRANSFER) transaction.accountName?.let(::add)
        transaction.personName?.let(::add)
    }
    return parts.joinToString(" · ")
}

/**
 * One transaction: the category's icon (or the transfer icon), title and details, and the signed
 * amount on the right. TalkBack reads one sentence ("Groceries, expense, 450 rupees, Cash").
 */
@Composable
fun TransactionRow(
    transaction: MoneyTransaction,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    divider: Boolean = false,
) {
    val title = transactionTitle(transaction)
    val details = transactionDetails(transaction)
    val amount = MoneyText.signed(transaction)
    val kind = stringResource(transaction.kind.labelRes())
    val spoken = listOf(title, kind, amount, details).filter { it.isNotBlank() }.joinToString(", ")
    Column(modifier.fillMaxWidth()) {
        if (divider) HorizontalDivider(thickness = Dimens.hairline, color = MaterialTheme.colorScheme.outlineVariant)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onClick)
                .heightIn(min = 64.dp)
                .padding(vertical = Dimens.space8)
                .clearAndSetSemantics { contentDescription = spoken },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (transaction.kind == TransactionKind.TRANSFER) {
                TransferIcon()
            } else {
                MoneyCategoryIcon(transaction.categoryIconKey, transaction.categoryColorHex)
            }
            Spacer(Modifier.width(Dimens.space16))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (details.isNotEmpty()) {
                    Text(
                        details,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(Dimens.space12))
            Text(
                text = amount,
                style = MaterialTheme.typography.titleMedium.tabularNumbers(),
                color = amountColor(transaction.kind),
                maxLines = 1,
            )
        }
    }
}

@ThemePreviews
@Composable
private fun TransactionRowsPreview() {
    PreviewSurface {
        Column(Modifier.padding(Dimens.screenPadding)) {
            MonthSwitcher(YearMonth.of(2026, 12), canGoForward = false, onPrevious = {}, onNext = {})
            DayHeader(LocalDate.of(2026, 12, 14), today = LocalDate.of(2026, 12, 14))
            TransactionRow(
                MoneyTransaction(
                    kind = TransactionKind.EXPENSE, amountMinor = 45_000, currencyCode = "INR", date = LocalDate.of(2026, 12, 14),
                    categoryName = "Groceries", categoryIconKey = "cart", categoryColorHex = "#43A047", accountName = "Cash",
                ),
                onClick = {},
            )
            TransactionRow(
                MoneyTransaction(
                    kind = TransactionKind.INCOME, amountMinor = 8_500_000, currencyCode = "INR", date = LocalDate.of(2026, 12, 14),
                    categoryName = "Salary", categoryIconKey = "wallet", categoryColorHex = "#2E7D32", accountName = "SBI savings",
                    note = "December salary",
                ),
                onClick = {},
                divider = true,
            )
            TransactionRow(
                MoneyTransaction(
                    kind = TransactionKind.TRANSFER, amountMinor = 1_200_000, currencyCode = "INR", date = LocalDate.of(2026, 12, 14),
                    accountName = "SBI savings", toAccountName = "HDFC Regalia",
                ),
                onClick = {},
                divider = true,
            )
        }
    }
}
