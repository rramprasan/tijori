package com.docvault.core.util

import com.docvault.feature.cards.domain.CardNetwork

/**
 * Card number helpers (section 13): Luhn check, network guess, grouping and masking.
 * Work on [CharSequence]s so callers can pass `CharArray`-backed buffers, not only Strings.
 */
object CardNumberFormat {

    const val MIN_LENGTH = 12
    const val MAX_LENGTH = 19
    const val LAST4_LENGTH = 4

    /** The bullet used for hidden digits. */
    const val MASK = '•'

    /** True for a plausible full number (12–19 digits) that passes the Luhn check. */
    fun isLuhnValid(digits: CharSequence): Boolean {
        if (digits.length !in MIN_LENGTH..MAX_LENGTH || digits.any { !it.isAsciiDigit() }) return false
        var sum = 0
        var double = false
        for (i in digits.indices.reversed()) {
            var d = digits[i] - '0'
            if (double) {
                d *= 2
                if (d > 9) d -= 9
            }
            sum += d
            double = !double
        }
        return sum % 10 == 0
    }

    /**
     * The network suggested by the first digits; null when they don't tell (the user picks).
     * RuPay and Discover share ranges, so 60 / 65 guess RuPay and the choice can be changed.
     */
    fun guessNetwork(digits: CharSequence): CardNetwork? {
        if (digits.isEmpty()) return null
        val two = digits.prefixInt(2)
        val three = digits.prefixInt(3)
        val four = digits.prefixInt(4)
        return when {
            digits[0] == '4' -> CardNetwork.VISA
            two == 34 || two == 37 -> CardNetwork.AMEX
            two == 36 || three in 300..305 -> CardNetwork.DINERS
            three == 508 || two == 60 || two == 65 || two == 81 || two == 82 -> CardNetwork.RUPAY
            two in 51..55 || four in 2221..2720 -> CardNetwork.MASTERCARD
            else -> null
        }
    }

    /** Group sizes for writing a number: Amex 4-6-5, Diners (14) 4-6-4, others in fours. */
    fun groups(network: CardNetwork?, length: Int): List<Int> = when {
        network == CardNetwork.AMEX -> listOf(4, 6, 5)
        network == CardNetwork.DINERS && length == 14 -> listOf(4, 6, 4)
        else -> List((length + 3) / 4) { 4 }
    }

    /** "4111 1111 1111 1111": [digits] with a space between groups (a new String for display). */
    fun grouped(digits: CharSequence, network: CardNetwork?): String {
        val out = StringBuilder(digits.length + 4)
        var index = 0
        for (size in groups(network, digits.length)) {
            if (index >= digits.length) break
            if (out.isNotEmpty()) out.append(' ')
            val end = minOf(index + size, digits.length)
            out.append(digits, index, end)
            index = end
        }
        if (index < digits.length) out.append(' ').append(digits, index, digits.length)
        return out.toString()
    }

    /** `•••• •••• •••• 4821`, Amex `•••• •••••• •4821`. */
    fun masked(last4: String, network: CardNetwork?): String {
        val length = if (network == CardNetwork.AMEX) 15 else 16
        val hidden = CharArray(length - last4.length) { MASK }
        return grouped(String(hidden) + last4, network)
    }

    /** "•• 4821" for list rows and notifications. */
    fun short(last4: String): String = "$MASK$MASK $last4"

    /** Runs of digits with single spaces or dashes between them (how numbers are printed on cards). */
    private val digitRun = Regex("""\d(?:[ -]?\d){11,22}""")

    /**
     * [text] with every card-like number (12–19 digits passing the Luhn check, spaces or dashes
     * allowed) reduced to its last 4 digits: `•••• 4821`. Used on text read from files (section 12),
     * so a photo of a card never puts its number into the search index or a suggestion (section 13).
     */
    fun hideCardNumbers(text: String): String = digitRun.replace(text) { match ->
        val digits = match.value.filter { it.isAsciiDigit() }
        if (digits.length in MIN_LENGTH..MAX_LENGTH && isLuhnValid(digits)) {
            "$MASK$MASK$MASK$MASK " + digits.takeLast(LAST4_LENGTH)
        } else {
            match.value
        }
    }

    /** Digits only, at most [MAX_LENGTH]. */
    fun digitsOf(input: CharSequence): String = input.filter { it.isAsciiDigit() }.take(MAX_LENGTH).toString()

    private fun Char.isAsciiDigit(): Boolean = this in '0'..'9'

    private fun CharSequence.prefixInt(length: Int): Int? =
        if (this.length < length) null else subSequence(0, length).toString().toIntOrNull()
}
