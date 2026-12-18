package com.docvault.feature.money.ui

import androidx.annotation.StringRes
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.docvault.R
import com.docvault.core.designsystem.Dimens
import com.docvault.core.designsystem.PreviewSurface
import com.docvault.core.designsystem.ThemePreviews
import com.docvault.core.designsystem.tabularNumbers
import com.docvault.core.designsystem.urgencyColors
import com.docvault.feature.documents.domain.ExpiryUrgency
import com.docvault.feature.money.domain.Loan
import com.docvault.feature.money.domain.LoanProgress
import com.docvault.feature.money.domain.LoanRecord
import com.docvault.feature.money.domain.LoanType
import java.time.LocalDate

@StringRes
internal fun LoanType.labelRes(): Int = when (this) {
    LoanType.HOME -> R.string.loan_type_home
    LoanType.VEHICLE -> R.string.loan_type_vehicle
    LoanType.PERSONAL -> R.string.loan_type_personal
    LoanType.EDUCATION -> R.string.loan_type_education
    LoanType.GOLD -> R.string.loan_type_gold
    LoanType.CONSUMER -> R.string.loan_type_consumer
    LoanType.OTHER -> R.string.loan_type_other
}

/** "₹4,785 principal · ₹21,250 interest" */
@Composable
internal fun loanSplitText(principalMinor: Long, interestMinor: Long, currencyCode: String): String =
    stringResource(R.string.loan_split, MoneyText.amount(principalMinor, currencyCode), MoneyText.amount(interestMinor, currencyCode))

/** "18 of 240 EMIs paid" */
@Composable
internal fun emisPaidText(progress: LoanProgress): String {
    val total = progress.emisPaid + progress.emisLeft
    return pluralStringResource(R.plurals.loan_emis_paid, total, progress.emisPaid, total)
}

/** How much of the loan is behind: EMIs, not money, so it says the same as the words next to it. */
internal val LoanProgress.fraction: Float
    get() = if (emisPaid + emisLeft == 0) 1f else emisPaid.toFloat() / (emisPaid + emisLeft)

/** A plain bar; the words next to it say the same, so TalkBack skips it. */
@Composable
internal fun LoanBar(fraction: Float, modifier: Modifier = Modifier, height: Dp = 6.dp, color: Color = MaterialTheme.colorScheme.primary) {
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
    ) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).fillMaxHeight().clip(CircleShape).background(color))
    }
}

/** A loan on the Money tab (section 17 part C) and on the page of the card it is charged to. */
@Composable
internal fun LoanRow(loan: LoanSummary, onClick: () -> Unit, modifier: Modifier = Modifier, divider: Boolean = false) {
    val record = loan.record
    val owed = MoneyText.amount(loan.progress.owedMinor, record.loan.currencyCode)
    val stacked = LocalDensity.current.fontScale >= STACKED_FONT_SCALE
    Column(modifier.fillMaxWidth()) {
        if (divider) HorizontalDivider(thickness = Dimens.hairline, color = MaterialTheme.colorScheme.outlineVariant)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.small)
                .clickable(role = Role.Button, onClickLabel = stringResource(R.string.loan_open), onClick = onClick)
                .heightIn(min = 72.dp)
                .padding(vertical = Dimens.space8)
                .semantics(mergeDescendants = true) {},
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MoneyCategoryIcon(record.categoryIconKey, record.categoryColorHex)
            Spacer(Modifier.width(Dimens.space12))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.space4)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        record.title,
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = if (stacked) 2 else 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (!stacked) OwedText(owed, Modifier.padding(start = Dimens.space8))
                }
                if (stacked) OwedText(owed)
                LoanBar(loan.progress.fraction)
                Text(
                    text = listOfNotNull(emisPaidText(loan.progress), record.lender, record.personName).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall.tabularNumbers(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (loan.overdue > 0) OverdueEmis(loan.overdue)
            }
        }
    }
}

@Composable
private fun OwedText(owed: String, modifier: Modifier = Modifier) {
    Text(stringResource(R.string.loan_owed_amount, owed), style = MaterialTheme.typography.bodyLarge.tabularNumbers(), modifier = modifier)
}

@Composable
internal fun OverdueEmis(count: Int, modifier: Modifier = Modifier) {
    Text(
        pluralStringResource(R.plurals.loan_overdue, count, count),
        style = MaterialTheme.typography.bodyMedium,
        color = urgencyColors(ExpiryUrgency.EXPIRED).accent,
        modifier = modifier,
    )
}

/** "Loans & EMIs": opens Add document in the Loans category. */
@Composable
internal fun LoansTile(onClick: () -> Unit, modifier: Modifier = Modifier) {
    MoneyTile(
        icon = ImageVector.vectorResource(R.drawable.ic_money_bank),
        title = stringResource(R.string.loans_tile_title),
        body = stringResource(R.string.loans_tile_body),
        onClick = onClick,
        modifier = modifier,
    )
}

/** A quiet tile under the Money tab that says what a part of Money is for (loans, budgets) and opens it. */
@Composable
internal fun MoneyTile(icon: ImageVector, title: String, body: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.heightIn(min = 64.dp).padding(horizontal = Dimens.cardPadding, vertical = Dimens.space12),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp),
            )
            Spacer(Modifier.width(Dimens.space16))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                Text(
                    body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** A home loan for previews: ₹30 lakh at 8.5 % over 20 years. */
internal fun previewLoan() = LoanRecord(
    loan = Loan(
        documentId = 1,
        loanType = LoanType.HOME,
        principalMinor = 30_00_000_00,
        currencyCode = "INR",
        annualRateBps = 850,
        tenureMonths = 240,
        firstEmiDate = LocalDate.of(2025, 1, 5),
        emiMinor = 26_035_00,
    ),
    events = emptyList(),
    title = "Home loan",
    lender = "SBI",
    categoryIconKey = "bank",
    categoryColorHex = "#3949AB",
)

@ThemePreviews
@Composable
private fun LoanRowsPreview() {
    val record = previewLoan()
    PreviewSurface {
        Column(Modifier.padding(Dimens.screenPadding)) {
            LoanRow(LoanSummary(record, record.plan.progressOn(LocalDate.of(2026, 12, 15)), overdue = 1), onClick = {})
            LoansTile(onClick = {})
        }
    }
}
