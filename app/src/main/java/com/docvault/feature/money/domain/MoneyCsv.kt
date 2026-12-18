package com.docvault.feature.money.domain

import com.docvault.core.util.Money

/** The column titles of an export, in the app's language. */
data class MoneyCsvLabels(
    val date: String,
    val moneyIn: String,
    val moneyOut: String,
    val moved: String,
    val currency: String,
    val category: String,
    val paidWith: String,
    val movedTo: String,
    val person: String,
    val note: String,
)

/**
 * Entries as a CSV file for a spreadsheet (section 17 part D): RFC 4180, one row per entry, oldest
 * first. In, Out and Moved are separate columns, so adding up "Out" gives the report's number
 * and a transfer (a card bill) is never added to what was spent. Dates are ISO and amounts have a
 * dot and no grouping in every language, so spreadsheets read them as dates and numbers.
 */
object MoneyCsv {

    /** Tells Excel that the file is UTF-8; without it names in other scripts are garbled. */
    private const val BYTE_ORDER_MARK = "\uFEFF"
    private const val LINE_END = "\r\n"

    /** A text that starts with one of these is run as a formula by spreadsheets. */
    private val FORMULA_STARTS = charArrayOf('=', '+', '-', '@', '\t', '\r')

    fun write(entries: List<MoneyTransaction>, labels: MoneyCsvLabels): String = buildString {
        append(BYTE_ORDER_MARK)
        row(
            with(labels) { listOf(date, moneyIn, moneyOut, moved, currency, category, paidWith, movedTo, person, note) },
        )
        for (entry in entries.sortedWith(compareBy({ it.date }, { it.id }))) {
            val amount = Money.toInput(entry.amountMinor, entry.currencyCode)
            row(
                listOf(
                    entry.date.toString(),
                    amount.takeIf { entry.kind == TransactionKind.INCOME },
                    amount.takeIf { entry.kind == TransactionKind.EXPENSE },
                    amount.takeIf { entry.kind == TransactionKind.TRANSFER },
                    entry.currencyCode,
                    entry.categoryName?.let(::plainText),
                    entry.accountName?.let(::plainText),
                    entry.toAccountName?.let(::plainText),
                    entry.personName?.let(::plainText),
                    entry.note?.let(::plainText),
                ),
            )
        }
    }

    private fun StringBuilder.row(cells: List<String?>) {
        cells.joinTo(this, ",") { quoted(it.orEmpty()) }
        append(LINE_END)
    }

    /** Names and notes may come from a scanned receipt or a restored backup: an apostrophe keeps them text. */
    private fun plainText(text: String): String = if (text.isNotEmpty() && text[0] in FORMULA_STARTS) "'$text" else text

    private fun quoted(cell: String): String =
        if (cell.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + cell.replace("\"", "\"\"") + "\"" else cell
}
