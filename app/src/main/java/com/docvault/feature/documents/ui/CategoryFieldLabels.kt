package com.docvault.feature.documents.ui

import androidx.annotation.StringRes
import com.docvault.R
import com.docvault.feature.categories.domain.Category

/** Labels of the category-dependent document fields. */
data class FieldLabels(
    @param:StringRes val provider: Int,
    @param:StringRes val reference: Int,
    @param:StringRes val issueDate: Int,
    @param:StringRes val expiryDate: Int,
    @param:StringRes val amount: Int,
    /** Hint under the title field ("e.g. HDFC Millennia"); null = none. */
    @param:StringRes val titleHint: Int? = null,
)

/**
 * Field labels by category, e.g. Insurance → "Insurer", "Policy number", "Renewal date".
 * Keyed by the fixed ids of the seeded categories (D12), or by `systemKey` for categories without a
 * fixed id (Cards, section 13; Loans, section 17), so renaming a category keeps its labels.
 * User-created categories use [generic].
 */
object CategoryFieldLabels {

    val generic = FieldLabels(
        provider = R.string.field_provider,
        reference = R.string.field_reference,
        issueDate = R.string.field_issue_date,
        expiryDate = R.string.field_expiry_date,
        amount = R.string.field_amount,
    )

    private val byCategoryId: Map<Long, FieldLabels> = mapOf(
        // Bills
        1L to FieldLabels(
            R.string.field_biller, R.string.field_bill_number, R.string.field_bill_date,
            R.string.field_due_date, R.string.field_amount_due,
        ),
        // Insurance
        2L to FieldLabels(
            R.string.field_insurer, R.string.field_policy_number, R.string.field_policy_start,
            R.string.field_renewal_date, R.string.field_premium,
        ),
        // Warranty
        3L to FieldLabels(
            R.string.field_shop_brand, R.string.field_serial_number, R.string.field_purchase_date,
            R.string.field_warranty_ends, R.string.field_price,
        ),
        // Identity
        4L to FieldLabels(
            R.string.field_issued_by, R.string.field_id_number, R.string.field_issue_date,
            R.string.field_valid_until, R.string.field_fee,
        ),
        // Medical
        5L to FieldLabels(
            R.string.field_doctor_hospital, R.string.field_record_number, R.string.field_visit_date,
            R.string.field_follow_up_date, R.string.field_amount,
        ),
        // Vehicle
        6L to FieldLabels(
            R.string.field_issued_by, R.string.field_registration_number, R.string.field_issue_date,
            R.string.field_valid_until, R.string.field_amount,
        ),
        // Education
        8L to FieldLabels(
            R.string.field_institution, R.string.field_certificate_number, R.string.field_issue_date,
            R.string.field_valid_until, R.string.field_fee,
        ),
        // Tax
        9L to FieldLabels(
            R.string.field_issued_by, R.string.field_reference, R.string.field_filing_date,
            R.string.field_due_date, R.string.field_amount,
        ),
    )

    private val bySystemKey: Map<String, FieldLabels> = mapOf(
        Category.CARDS_KEY to generic.copy(provider = R.string.field_bank_issuer, titleHint = R.string.field_card_title_hint),
        Category.LOANS_KEY to generic.copy(
            provider = R.string.loan_field_lender,
            reference = R.string.loan_field_number,
            titleHint = R.string.loan_field_title_hint,
        ),
    )

    fun forCategory(categoryId: Long?, systemKey: String? = null): FieldLabels =
        systemKey?.let(bySystemKey::get) ?: categoryId?.let(byCategoryId::get) ?: generic

    fun forCategory(category: Category?): FieldLabels = forCategory(category?.id, category?.systemKey)
}
