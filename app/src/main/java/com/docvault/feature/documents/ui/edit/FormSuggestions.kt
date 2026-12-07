package com.docvault.feature.documents.ui.edit

import com.docvault.core.ocr.TextSuggestions
import com.docvault.core.util.Money
import com.docvault.feature.categories.domain.Category

/**
 * A form field that can be filled from a file's text (section 12, D98), in display order.
 * [PERSON] (section 14) comes from the family members' names, not from [TextSuggestions].
 */
enum class SuggestionField { CATEGORY, PERSON, PROVIDER, EXPIRY_DATE, ISSUE_DATE, REFERENCE, AMOUNT }

/**
 * The fields whose suggestion would change [form]. The category is only suggested while none
 * (or "Other") is chosen, so a deliberate choice is never second-guessed. Likewise [personId], the
 * family member named in the text (section 14, if exactly one is), only while no one is chosen.
 */
fun TextSuggestions.fieldsDifferentFrom(form: DocumentForm, personId: Long? = null): List<SuggestionField> =
    SuggestionField.entries.filter { field ->
    when (field) {
        SuggestionField.CATEGORY -> categoryId != null && categoryId != form.categoryId &&
            (form.categoryId == null || form.categoryId == Category.OTHER_ID)
        SuggestionField.PERSON -> personId != null && form.personId == null
        SuggestionField.PROVIDER -> provider != null && !provider.equals(form.provider.trim(), ignoreCase = true)
        SuggestionField.EXPIRY_DATE -> expiryDate != null && expiryDate != form.expiryDate
        SuggestionField.ISSUE_DATE -> issueDate != null && issueDate != form.issueDate
        SuggestionField.REFERENCE -> referenceNumber != null && !referenceNumber.equals(form.referenceNumber.trim(), ignoreCase = true)
        SuggestionField.AMOUNT -> amount != null && !sameAmount(form)
    }
}

/** [this] form with [field] taken from [found]. The amount brings its currency when the text named one. */
fun DocumentForm.withSuggestion(found: TextSuggestions, field: SuggestionField, personId: Long? = null): DocumentForm = when (field) {
    SuggestionField.CATEGORY -> found.categoryId?.let { copy(categoryId = it) } ?: this
    SuggestionField.PERSON -> personId?.let { copy(personId = it) } ?: this
    SuggestionField.PROVIDER -> found.provider?.let { copy(provider = it) } ?: this
    SuggestionField.EXPIRY_DATE -> found.expiryDate?.let { copy(expiryDate = it) } ?: this
    SuggestionField.ISSUE_DATE -> found.issueDate?.let { copy(issueDate = it) } ?: this
    SuggestionField.REFERENCE -> found.referenceNumber?.let { copy(referenceNumber = it) } ?: this
    SuggestionField.AMOUNT -> found.amount?.let { copy(amount = it, currency = found.currency ?: currency) } ?: this
}

private fun TextSuggestions.sameAmount(form: DocumentForm): Boolean {
    val currencyCode = currency ?: form.currency
    val suggested = amount?.let { Money.parseToMinor(it, currencyCode) } ?: return true
    return suggested == Money.parseToMinor(form.amount, currencyCode) && currencyCode.equals(form.currency, ignoreCase = true)
}
