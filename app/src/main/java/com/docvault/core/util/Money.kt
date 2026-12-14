package com.docvault.core.util

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

/**
 * Money helpers. Amounts are stored as Long minor units (paise / cents), see D6; the number of
 * minor digits comes from the ISO 4217 currency (2 for INR/USD/EUR, 0 for JPY, ...).
 */
object Money {

    /** Used when the device locale has no currency. The user's choice is in Settings (section 8). */
    private const val FALLBACK_CURRENCY = "INR"

    /**
     * The device locale's currency code, e.g. "INR" for en-IN. New documents use the Settings
     * choice when there is one (`SettingsRepository.defaultCurrencyCode`).
     */
    fun deviceCurrencyCode(): String =
        try {
            Currency.getInstance(Locale.getDefault())?.currencyCode ?: FALLBACK_CURRENCY
        } catch (_: IllegalArgumentException) {
            FALLBACK_CURRENCY
        }

    /** All ISO 4217 currencies the phone knows, sorted by code (for the Settings picker). */
    fun availableCurrencies(): List<Currency> =
        Currency.getAvailableCurrencies().sortedBy { it.currencyCode }

    /** The currency for a code (case-insensitive), or null if the code is not a known ISO 4217 code. */
    fun currencyOrNull(code: String?): Currency? {
        val cleaned = code?.trim()?.uppercase(Locale.ROOT)
        if (cleaned.isNullOrEmpty() || cleaned.length != 3) return null
        return try {
            Currency.getInstance(cleaned)
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    /**
     * Parses user input ("1234.5", "1234,50", "1,234.50" is rejected) into minor units for
     * [currencyCode]. Returns null for blank, negative, malformed or out-of-range input.
     * Extra decimals are rounded half-up.
     */
    fun parseToMinor(input: String, currencyCode: String?): Long? {
        val text = input.trim().replace(',', '.')
        if (text.isEmpty() || text.count { it == '.' } > 1 || text.any { !it.isDigit() && it != '.' }) return null
        if (text == ".") return null
        return try {
            BigDecimal(text)
                .setScale(fractionDigits(currencyCode), RoundingMode.HALF_UP)
                .movePointRight(fractionDigits(currencyCode))
                .longValueExact()
        } catch (_: ArithmeticException) {
            null
        } catch (_: NumberFormatException) {
            null
        }
    }

    /** Minor units back to editable text: 123450 INR -> "1234.50". */
    fun toInput(minor: Long, currencyCode: String?): String =
        BigDecimal.valueOf(minor, fractionDigits(currencyCode)).toPlainString()

    /**
     * Display text in the device locale: 123450 INR -> "₹1,234.50". Without a valid currency, just the number.
     * @param dropZeroFraction whole amounts without their ".00" (Money summaries: "₹42,300").
     */
    fun format(minor: Long, currencyCode: String?, dropZeroFraction: Boolean = false): String {
        val currency = currencyOrNull(currencyCode)
        val minorDigits = fractionDigits(currencyCode)
        val whole = minorDigits == 0 || minor % BigDecimal.TEN.pow(minorDigits).toLong() == 0L
        val digits = if (dropZeroFraction && whole) 0 else minorDigits
        val format = if (currency != null) {
            NumberFormat.getCurrencyInstance().apply { this.currency = currency }
        } else {
            NumberFormat.getNumberInstance()
        }
        format.minimumFractionDigits = digits
        format.maximumFractionDigits = digits
        return format.format(BigDecimal.valueOf(minor, minorDigits))
    }

    private fun fractionDigits(currencyCode: String?): Int =
        currencyOrNull(currencyCode)?.defaultFractionDigits?.takeIf { it >= 0 } ?: 2
}
