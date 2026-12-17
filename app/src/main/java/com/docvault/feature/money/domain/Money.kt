package com.docvault.feature.money.domain

import com.docvault.feature.people.domain.PersonFilter
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

/** Whether a money category is for money coming in or going out (section 17). */
enum class MoneyKind { INCOME, EXPENSE }

/** A transfer moves money between two "Paid with" accounts and is neither income nor expense. */
enum class TransactionKind {
    INCOME,
    EXPENSE,
    TRANSFER,
    ;

    /** The category kind a transaction of this kind takes; null for transfers (no category). */
    val categoryKind: MoneyKind?
        get() = when (this) {
            INCOME -> MoneyKind.INCOME
            EXPENSE -> MoneyKind.EXPENSE
            TRANSFER -> null
        }
}

/** What a "Paid with" label stands for. No balances are kept (D139). */
enum class AccountType { CASH, BANK, UPI, CARD }

/**
 * A "Paid with" label (D139): Cash, a bank account, a UPI app or a saved card.
 * @property cardDocumentId the card's document for [AccountType.CARD]; null once the card is
 *   deleted, which also hides the label from pickers (it stays on old transactions).
 * @property transactionCount filled by list queries; 0 otherwise.
 */
data class MoneyAccount(
    val id: Long = 0,
    val name: String,
    val type: AccountType,
    val cardDocumentId: Long? = null,
    val sortOrder: Int = 0,
    val isArchived: Boolean = false,
    val createdAt: Instant = Instant.EPOCH,
    val transactionCount: Int = 0,
) {
    /** Shown in "Paid with" pickers: not archived, and a card label only while its card exists. */
    val isPickable: Boolean get() = !isArchived && (type != AccountType.CARD || cardDocumentId != null)
}

/**
 * A money category. [systemKey] marks one the app relies on ([EMI_KEY], [INSURANCE_KEY], [CARD_BILL_KEY]); those
 * can be renamed but not deleted. Names are unique per [kind], case-insensitive.
 */
data class MoneyCategory(
    val id: Long = 0,
    val kind: MoneyKind,
    val name: String,
    val iconKey: String,
    val colorHex: String,
    val sortOrder: Int = 0,
    val systemKey: String? = null,
    val transactionCount: Int = 0,
) {
    val isSystem: Boolean get() = systemKey != null

    companion object {
        /** EMI payments and prepayments (Part C). */
        const val EMI_KEY = "emi"
        /** Insurance premiums ("Track premium", Part B). */
        const val INSURANCE_KEY = "insurance"
        /** Card bill payments counted as spending (Part D). Made when the first card is switched to it. */
        const val CARD_BILL_KEY = "card_bill"
    }
}

/**
 * One income, expense or transfer. Names next to the ids are filled by reads (for display) and
 * ignored when saving.
 * @property amountMinor always > 0, in minor units of [currencyCode] (D6).
 * @property accountId paid with (expense), received in (income) or moved from (transfer).
 * @property toAccountId transfers only: moved to.
 * @property documentId a linked receipt, bill or loan document.
 * @property commitmentId the bill or subscription this pays (part B), with [dueDate] the due it
 *   settles. Set when the payment is added; editing it later keeps both. An EMI payment has the
 *   loan as its [documentId], a [dueDate] and no commitment (part C). A card bill's payment has the
 *   card as its [documentId] and no principal ([CardBills.isMarkedPayment], part D).
 * @property principalMinor how much of an EMI or prepayment paid back the loan; [interestMinor] is
 *   the rest of [amountMinor]. Both are null for everything else.
 */
data class MoneyTransaction(
    val id: Long = 0,
    val kind: TransactionKind,
    val amountMinor: Long,
    val currencyCode: String,
    val date: LocalDate,
    val categoryId: Long? = null,
    val accountId: Long? = null,
    val toAccountId: Long? = null,
    val personId: Long? = null,
    val documentId: Long? = null,
    val note: String? = null,
    val commitmentId: Long? = null,
    val dueDate: LocalDate? = null,
    val principalMinor: Long? = null,
    val interestMinor: Long? = null,
    val createdAt: Instant = Instant.EPOCH,
    val updatedAt: Instant = Instant.EPOCH,
    val categoryName: String? = null,
    val categoryIconKey: String? = null,
    val categoryColorHex: String? = null,
    val accountName: String? = null,
    val toAccountName: String? = null,
    val personName: String? = null,
    val documentTitle: String? = null,
)

/**
 * Money in and out over a period, in one currency. Transfers count in neither.
 * @property transactionCount the entries in that currency.
 * @property otherCurrencyCount income and expenses in another currency, left out of the sums:
 *   nothing is ever converted (D158).
 */
data class MoneyTotals(
    val incomeMinor: Long = 0,
    val expenseMinor: Long = 0,
    val transactionCount: Int = 0,
    val otherCurrencyCount: Int = 0,
) {
    /** What's left: in minus out (negative when more went out). */
    val leftMinor: Long get() = incomeMinor - expenseMinor
}

/** The total of one category over a period ("Where it went"). [categoryId] null = no category. */
data class CategoryTotal(
    val categoryId: Long?,
    val name: String?,
    val iconKey: String?,
    val colorHex: String?,
    val totalMinor: Long,
    val transactionCount: Int,
)

/** Which transactions a list shows. Dates are inclusive. */
data class TransactionFilter(
    val from: LocalDate,
    val to: LocalDate,
    val kind: TransactionKind? = null,
    /** null = any category; [NO_CATEGORY] = income and expenses without one. */
    val categoryId: Long? = null,
    /** Matches either side of a transfer too. */
    val accountId: Long? = null,
    val person: PersonFilter = PersonFilter.Everyone,
    /** Words in the note or the category name. */
    val query: String? = null,
) {
    companion object {
        /** Stands for "No category" in [categoryId] (row ids start at 1). */
        const val NO_CATEGORY = 0L

        fun forMonth(month: YearMonth) = TransactionFilter(from = month.atDay(1), to = month.atEndOfMonth())
    }
}

/** Thrown when a "Paid with" name is already used (unique, case-insensitive). */
class AccountNameTakenException(name: String) : IllegalArgumentException("A \"Paid with\" named \"$name\" already exists")

/** Thrown when a category name is already used for the same kind (unique, case-insensitive). */
class MoneyCategoryNameTakenException(name: String) : IllegalArgumentException("A category named \"$name\" already exists")
