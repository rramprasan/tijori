package com.docvault.feature.cards.ui

import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.docvault.R
import com.docvault.core.util.CardNumberFormat
import com.docvault.feature.cards.domain.Card
import com.docvault.feature.cards.domain.CardNetwork
import com.docvault.feature.cards.domain.CardType
import java.util.Locale

/** Card wording shared by the card face, lists, facts and notifications (section 13). */
object CardTexts {

    @StringRes
    fun networkRes(network: CardNetwork): Int = when (network) {
        CardNetwork.VISA -> R.string.card_network_visa
        CardNetwork.MASTERCARD -> R.string.card_network_mastercard
        CardNetwork.RUPAY -> R.string.card_network_rupay
        CardNetwork.AMEX -> R.string.card_network_amex
        CardNetwork.DINERS -> R.string.card_network_diners
        CardNetwork.DISCOVER -> R.string.card_network_discover
        CardNetwork.OTHER -> R.string.card_network_other
    }

    @StringRes
    fun typeRes(type: CardType): Int = when (type) {
        CardType.CREDIT -> R.string.card_type_credit
        CardType.DEBIT -> R.string.card_type_debit
        CardType.PREPAID -> R.string.card_type_prepaid
    }

    /** "Visa credit" (OTHER: just "Credit card"). */
    fun kind(resources: Resources, card: Card): String {
        val res = when (card.cardType) {
            CardType.CREDIT -> R.string.card_kind_credit
            CardType.DEBIT -> R.string.card_kind_debit
            CardType.PREPAID -> R.string.card_kind_prepaid
        }
        return if (card.network == CardNetwork.OTHER) {
            resources.getString(typeRes(card.cardType)) + " " + resources.getString(R.string.card_word)
        } else {
            resources.getString(res, resources.getString(networkRes(card.network)))
        }
    }

    /** "08/28". */
    fun expiryShort(card: Card): String =
        String.format(Locale.ROOT, "%02d/%02d", card.expiryMonth, card.expiryYear % 100)

    /** "•• 4821 · Visa credit · Expires 08/28" (list rows). */
    fun listLine(resources: Resources, card: Card): String =
        resources.getString(R.string.card_list_line, CardNumberFormat.short(card.last4), kind(resources, card), expiryShort(card))

    /** "HDFC Millennia (•• 4821)" (notification titles). */
    fun titleWithLast4(resources: Resources, title: String, card: Card): String =
        resources.getString(R.string.card_title_with_last4, title, CardNumberFormat.short(card.last4))

    /** TalkBack: "Visa credit card ending in 4 8 2 1" (digits read one by one, never the full number). */
    fun spoken(resources: Resources, card: Card): String =
        resources.getString(R.string.card_spoken, kind(resources, card), card.last4.toCharArray().joinToString(" "))

    /** "Day 18" / "Last day of the month". */
    fun day(resources: Resources, day: Int): String =
        if (day >= Card.LAST_DAY_OF_MONTH) resources.getString(R.string.card_day_last) else resources.getString(R.string.card_day, day)
}

@Composable
fun cardKind(card: Card): String = CardTexts.kind(LocalContext.current.resources, card)

@Composable
fun cardListLine(card: Card): String = CardTexts.listLine(LocalContext.current.resources, card)

@Composable
fun cardSpoken(card: Card): String = CardTexts.spoken(LocalContext.current.resources, card)

@Composable
fun cardDay(day: Int): String = CardTexts.day(LocalContext.current.resources, day)
