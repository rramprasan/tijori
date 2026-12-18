package com.docvault.feature.money.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.util.Locale

/** The CSV export (section 17 part D). */
class MoneyCsvTest {

    private val labels = MoneyCsvLabels("Date", "In", "Out", "Moved", "Currency", "Category", "Paid with", "Moved to", "For", "Note")

    private fun entry(
        kind: TransactionKind = TransactionKind.EXPENSE,
        amount: Long = 45_050,
        currency: String = "INR",
        day: Int = 14,
        id: Long = 1,
        note: String? = null,
        category: String? = null,
    ) = MoneyTransaction(
        id = id, kind = kind, amountMinor = amount, currencyCode = currency, date = LocalDate.of(2026, 12, day), note = note, categoryName = category,
    )

    /** The rows under the titles, without the line ends. */
    private fun rows(vararg entries: MoneyTransaction): List<String> =
        MoneyCsv.write(entries.toList(), labels).removeSuffix("\r\n").split("\r\n").drop(1)

    @Test
    fun `it starts with a byte order mark and the titles`() {
        assertEquals("\uFEFFDate,In,Out,Moved,Currency,Category,Paid with,Moved to,For,Note\r\n", MoneyCsv.write(emptyList(), labels))
    }

    @Test
    fun `each kind has its own amount column`() {
        assertEquals("2026-12-14,,450.50,,INR,,,,,", rows(entry()).single())
        assertEquals("2026-12-14,450.50,,,INR,,,,,", rows(entry(TransactionKind.INCOME)).single())
        assertEquals(
            "2026-12-14,,,450.50,INR,,SBI savings,HDFC Regalia,,",
            rows(entry(TransactionKind.TRANSFER).copy(accountName = "SBI savings", toAccountName = "HDFC Regalia")).single(),
        )
    }

    @Test
    fun `amounts keep their currency's decimals and have no grouping`() {
        assertEquals("2026-12-14,,1234567.00,,INR,,,,,", rows(entry(amount = 123_456_700)).single())
        assertEquals("2026-12-14,,1500,,JPY,,,,,", rows(entry(amount = 1_500, currency = "JPY")).single())
    }

    @Test
    fun `numbers and dates are the same in every language`() {
        val before = Locale.getDefault()
        try {
            val expected = MoneyCsv.write(listOf(entry()), labels)
            for (tag in listOf("de-DE", "hi-IN-u-nu-deva", "ar-EG", "th-TH-u-ca-buddhist")) {
                Locale.setDefault(Locale.forLanguageTag(tag))
                assertEquals(tag, expected, MoneyCsv.write(listOf(entry()), labels))
            }
        } finally {
            Locale.setDefault(before)
        }
    }

    @Test
    fun `commas quotes and line breaks are quoted`() {
        assertEquals("2026-12-14,,450.50,,INR,\"Food, drinks\",,,,\"The \"\"big\"\" shop\"", rows(entry(note = "The \"big\" shop", category = "Food, drinks")).single())
        assertTrue(MoneyCsv.write(listOf(entry(note = "two\nlines")), labels).endsWith(",\"two\nlines\"\r\n"))
    }

    @Test
    fun `a text is never a formula`() {
        for (text in listOf("=1+1", "+91 98", "-5 off", "@home", "\tx")) {
            assertEquals("2026-12-14,,450.50,,INR,,,,,'$text", rows(entry(note = text)).single())
        }
        assertEquals("2026-12-14,,450.50,,INR,,,,,a=b", rows(entry(note = "a=b")).single())
    }

    @Test
    fun `the oldest entry comes first and those of a day as they were added`() {
        val rows = rows(entry(day = 20, id = 1, note = "c"), entry(day = 3, id = 9, note = "b"), entry(day = 3, id = 2, note = "a"))
        assertEquals(listOf("a", "b", "c"), rows.map { it.substringAfterLast(',') })
    }
}
