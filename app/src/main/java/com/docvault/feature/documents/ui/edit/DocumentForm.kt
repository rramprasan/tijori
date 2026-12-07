package com.docvault.feature.documents.ui.edit

import androidx.lifecycle.SavedStateHandle
import com.docvault.core.util.Money
import com.docvault.feature.documents.domain.Document
import java.time.LocalDate

/**
 * What the user typed into the add/edit form. Text stays as typed (amount included) until Save,
 * so nothing is lost or reformatted while editing.
 */
data class DocumentForm(
    val title: String = "",
    val categoryId: Long? = null,
    val provider: String = "",
    val referenceNumber: String = "",
    val issueDate: LocalDate? = null,
    val expiryDate: LocalDate? = null,
    val amount: String = "",
    val currency: String = "",
    val notes: String = "",
    val isFavorite: Boolean = false,
    /** The family member it belongs to (section 14); null = Everyone / no one. */
    val personId: Long? = null,
)

/** Which fields fail validation (shown after the first Save attempt). */
data class FormErrors(
    val titleMissing: Boolean = false,
    val categoryMissing: Boolean = false,
    val amountInvalid: Boolean = false,
    val currencyInvalid: Boolean = false,
) {
    val any: Boolean get() = titleMissing || categoryMissing || amountInvalid || currencyInvalid
}

fun DocumentForm.validate(): FormErrors {
    val hasAmount = amount.isNotBlank()
    return FormErrors(
        titleMissing = title.isBlank(),
        categoryMissing = categoryId == null,
        amountInvalid = hasAmount && Money.parseToMinor(amount, currency) == null,
        currencyInvalid = hasAmount && Money.currencyOrNull(currency) == null,
    )
}

/** The form as it starts when editing [this] document. */
fun Document.toForm(defaultCurrency: String): DocumentForm = DocumentForm(
    title = title,
    categoryId = categoryId,
    provider = provider.orEmpty(),
    referenceNumber = referenceNumber.orEmpty(),
    issueDate = issueDate,
    expiryDate = expiryDate,
    amount = amount?.let { Money.toInput(it, currency) }.orEmpty(),
    currency = currency ?: defaultCurrency,
    notes = notes.orEmpty(),
    isFavorite = isFavorite,
    personId = personId,
)

/**
 * A [Document] from a valid form (call [validate] first). The amount and currency are only kept
 * when an amount was entered. Timestamps are set by the repository.
 */
fun DocumentForm.toDocument(id: Long): Document {
    val minor = amount.takeIf { it.isNotBlank() }?.let { Money.parseToMinor(it, currency) }
    return Document(
        id = id,
        title = title,
        categoryId = requireNotNull(categoryId),
        provider = provider,
        referenceNumber = referenceNumber,
        issueDate = issueDate,
        expiryDate = expiryDate,
        amount = minor,
        currency = if (minor != null) currency else null,
        notes = notes,
        isFavorite = isFavorite,
        personId = personId,
    )
}

// --- SavedStateHandle persistence (rotation is covered by the ViewModel; this covers process death) ---

private const val PREFIX = "form_"
private const val KEY_PRESENT = PREFIX + "present"

internal fun SavedStateHandle.writeForm(form: DocumentForm) {
    this[PREFIX + "title"] = form.title
    this[PREFIX + "categoryId"] = form.categoryId
    this[PREFIX + "provider"] = form.provider
    this[PREFIX + "reference"] = form.referenceNumber
    this[PREFIX + "issueDate"] = form.issueDate?.toEpochDay()
    this[PREFIX + "expiryDate"] = form.expiryDate?.toEpochDay()
    this[PREFIX + "amount"] = form.amount
    this[PREFIX + "currency"] = form.currency
    this[PREFIX + "notes"] = form.notes
    this[PREFIX + "favorite"] = form.isFavorite
    this[PREFIX + "personId"] = form.personId
    this[KEY_PRESENT] = true
}

internal fun SavedStateHandle.readForm(): DocumentForm? {
    if (get<Boolean>(KEY_PRESENT) != true) return null
    return DocumentForm(
        title = get<String>(PREFIX + "title").orEmpty(),
        categoryId = get<Long>(PREFIX + "categoryId"),
        provider = get<String>(PREFIX + "provider").orEmpty(),
        referenceNumber = get<String>(PREFIX + "reference").orEmpty(),
        issueDate = get<Long>(PREFIX + "issueDate")?.let(LocalDate::ofEpochDay),
        expiryDate = get<Long>(PREFIX + "expiryDate")?.let(LocalDate::ofEpochDay),
        amount = get<String>(PREFIX + "amount").orEmpty(),
        currency = get<String>(PREFIX + "currency").orEmpty(),
        notes = get<String>(PREFIX + "notes").orEmpty(),
        isFavorite = get<Boolean>(PREFIX + "favorite") ?: false,
        personId = get<Long>(PREFIX + "personId"),
    )
}
