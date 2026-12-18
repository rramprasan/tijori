package com.docvault.feature.money.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.docvault.R
import com.docvault.core.util.Money
import com.docvault.feature.categories.ui.CategoryColors
import com.docvault.feature.categories.ui.CategoryIcons
import com.docvault.feature.money.domain.AccountType
import com.docvault.feature.money.domain.MoneyTransaction
import com.docvault.feature.money.domain.TransactionKind
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/**
 * Maps a money category's stored `iconKey` to an icon (section 17). Keys the document categories
 * also use (cart, home, car, ...) come from [CategoryIcons]; the money ones from small vector
 * drawables (`res/drawable/ic_money_*.xml`). Unknown keys fall back to "more".
 */
object MoneyIcons {

    private val drawables: Map<String, Int> = mapOf(
        "restaurant" to R.drawable.ic_money_restaurant,
        "bolt" to R.drawable.ic_money_bolt,
        "bag" to R.drawable.ic_money_bag,
        "bank" to R.drawable.ic_money_bank,
        "credit_card" to R.drawable.ic_category_card,
        "repeat" to R.drawable.ic_money_repeat,
        "flight" to R.drawable.ic_money_flight,
        "gift" to R.drawable.ic_money_gift,
        "more" to R.drawable.ic_money_more,
        "wallet" to R.drawable.ic_money_wallet,
        "store" to R.drawable.ic_money_store,
        "percent" to R.drawable.ic_money_percent,
        "undo" to R.drawable.ic_undo,
        "phone_app" to R.drawable.ic_money_phone,
        "payments" to R.drawable.ic_payments,
    )

    /** Shared with document categories. */
    private val documentKeys = setOf("cart", "home", "car", "medical", "school", "shield", "receipt", "favorite", "star", "person", "build", "place")

    const val FALLBACK_KEY = "more"

    /** Keys offered in the category editor, in display order. */
    val keys: List<String> = listOf(
        "cart", "restaurant", "home", "bolt", "car", "bag", "medical", "school", "shield", "bank",
        "credit_card", "repeat", "flight", "gift", "wallet", "store", "percent", "undo", "receipt", "payments",
        "phone_app", "build", "person", "favorite", "star", "place", "more",
    )

    @Composable
    fun icon(key: String?): ImageVector {
        val safe = key ?: FALLBACK_KEY
        drawables[safe]?.let { return ImageVector.vectorResource(it) }
        if (safe in documentKeys) return CategoryIcons.icon(safe)
        return ImageVector.vectorResource(drawables.getValue(FALLBACK_KEY))
    }

    /** Spoken name of an icon choice (TalkBack in the category editor). */
    @StringRes
    fun labelRes(key: String): Int = when (key) {
        "restaurant" -> R.string.money_icon_restaurant
        "bolt" -> R.string.money_icon_bolt
        "bag" -> R.string.money_icon_bag
        "bank" -> R.string.money_icon_bank
        "repeat" -> R.string.money_icon_repeat
        "flight" -> R.string.money_icon_flight
        "gift" -> R.string.money_icon_gift
        "more" -> R.string.money_icon_more
        "wallet" -> R.string.money_icon_wallet
        "store" -> R.string.money_icon_store
        "percent" -> R.string.money_icon_percent
        "undo" -> R.string.money_icon_refund
        "phone_app" -> R.string.money_icon_phone
        "payments" -> R.string.money_icon_payments
        else -> CategoryIcons.labelRes(key)
    }
}

/** Icon and name of a "Paid with" type (D139). */
object AccountTypes {

    @DrawableRes
    fun iconRes(type: AccountType): Int = when (type) {
        AccountType.CASH -> R.drawable.ic_payments
        AccountType.BANK -> R.drawable.ic_money_bank
        AccountType.UPI -> R.drawable.ic_money_phone
        AccountType.CARD -> R.drawable.ic_category_card
    }

    @StringRes
    fun labelRes(type: AccountType): Int = when (type) {
        AccountType.CASH -> R.string.money_account_type_cash
        AccountType.BANK -> R.string.money_account_type_bank
        AccountType.UPI -> R.string.money_account_type_upi
        AccountType.CARD -> R.string.money_account_type_card
    }

    /** Types a user can pick for a label of their own; card labels come from saved cards. */
    val userTypes: List<AccountType> = listOf(AccountType.BANK, AccountType.UPI, AccountType.CASH)
}

/** A category's icon on a disc tinted with its color (rows, chips, the editor). */
@Composable
fun MoneyCategoryIcon(iconKey: String?, colorHex: String?, modifier: Modifier = Modifier, size: Dp = 40.dp) {
    val color = colorHex?.let(CategoryColors::parse) ?: MaterialTheme.colorScheme.onSurfaceVariant
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(color.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = MoneyIcons.icon(iconKey),
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(size * 0.55f),
        )
    }
}

/** The transfer's own icon, in place of a category. */
@Composable
fun TransferIcon(modifier: Modifier = Modifier, size: Dp = 40.dp) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.secondaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = ImageVector.vectorResource(R.drawable.ic_money_transfer),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.size(size * 0.55f),
        )
    }
}

/** Amounts and dates as Money shows them. Signs carry the meaning, never color alone. */
object MoneyText {

    /** "₹42,300" (no ".00" on whole amounts) or "₹450.50". */
    fun amount(minor: Long, currencyCode: String?): String = Money.format(minor, currencyCode, dropZeroFraction = true)

    /** "−₹450", "+₹1,000" or "₹500" (a transfer). */
    fun signed(transaction: MoneyTransaction): String {
        val text = amount(transaction.amountMinor, transaction.currencyCode)
        return when (transaction.kind) {
            TransactionKind.EXPENSE -> "−$text"
            TransactionKind.INCOME -> "+$text"
            TransactionKind.TRANSFER -> text
        }
    }

    /** "26,035": rounded to whole units, for tables ([symbol]: "₹26,035"). */
    fun whole(minor: Long, currencyCode: String, symbol: Boolean = false): String {
        val currency = Money.currencyOrNull(currencyCode)
        val digits = currency?.defaultFractionDigits?.takeIf { it >= 0 } ?: 2
        val format = if (symbol && currency != null) {
            NumberFormat.getCurrencyInstance().apply { this.currency = currency }
        } else {
            NumberFormat.getNumberInstance()
        }
        format.minimumFractionDigits = 0
        format.maximumFractionDigits = 0
        return format.format(BigDecimal.valueOf(minor, digits).setScale(0, RoundingMode.HALF_UP))
    }

    /** "December 2026" (stand-alone month name). */
    fun month(month: YearMonth, locale: Locale = Locale.getDefault()): String =
        month.format(DateTimeFormatter.ofPattern("LLLL yyyy", locale)).replaceFirstChar { it.titlecase(locale) }

    /** "2026", in the language's digits. */
    fun year(year: Int, locale: Locale = Locale.getDefault()): String = LocalDate.of(year, 1, 1).format(DateTimeFormatter.ofPattern("yyyy", locale))

    /** "Dec 2026". */
    fun shortMonth(date: LocalDate, locale: Locale = Locale.getDefault()): String = date.format(DateTimeFormatter.ofPattern("LLL yyyy", locale))

    /** "November" (stand-alone, for comparisons). */
    fun monthName(month: YearMonth, locale: Locale = Locale.getDefault()): String =
        month.month.getDisplayName(TextStyle.FULL_STANDALONE, locale).replaceFirstChar { it.titlecase(locale) }

    /** "Mon, 14 Dec" (with the year when it isn't this year). */
    fun day(date: LocalDate, today: LocalDate, locale: Locale = Locale.getDefault()): String {
        val pattern = if (date.year == today.year) "EEE, d MMM" else "EEE, d MMM yyyy"
        return date.format(DateTimeFormatter.ofPattern(pattern, locale))
    }
}

/** "Today", "Yesterday" or [MoneyText.day]. */
@Composable
@ReadOnlyComposable
fun dayLabel(date: LocalDate, today: LocalDate): String = when (date) {
    today -> stringResource(R.string.money_today)
    today.minusDays(1) -> stringResource(R.string.money_yesterday)
    else -> MoneyText.day(date, today)
}

/** The amount color: income stands out a little; the sign says which it is. */
@Composable
@ReadOnlyComposable
fun amountColor(kind: TransactionKind): Color = when (kind) {
    TransactionKind.INCOME -> MaterialTheme.colorScheme.primary
    TransactionKind.EXPENSE -> MaterialTheme.colorScheme.onSurface
    TransactionKind.TRANSFER -> MaterialTheme.colorScheme.onSurfaceVariant
}

/** "Expense", "Income" or "Transfer". */
@StringRes
fun TransactionKind.labelRes(): Int = when (this) {
    TransactionKind.EXPENSE -> R.string.money_kind_expense
    TransactionKind.INCOME -> R.string.money_kind_income
    TransactionKind.TRANSFER -> R.string.money_kind_transfer
}
