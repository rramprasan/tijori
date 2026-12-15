package com.docvault.feature.categories.data

import androidx.annotation.StringRes
import com.docvault.R
import com.docvault.feature.categories.domain.Category

/** A category seeded on first launch. Ids are fixed (see decision D12). */
data class DefaultCategory(
    val id: Long,
    @param:StringRes val nameRes: Int,
    val iconKey: String,
    val colorHex: String,
)

/**
 * A seeded category found by its [systemKey] rather than a fixed id (section 13): its id is
 * whatever AUTOINCREMENT gives on this install, or a user's own category it adopted.
 */
data class SystemCategory(
    val systemKey: String,
    @param:StringRes val nameRes: Int,
    val iconKey: String,
    val colorHex: String,
) {
    fun toEntity(name: String, sortOrder: Int) = CategoryEntity(
        name = name,
        iconKey = iconKey,
        colorHex = colorHex,
        isDefault = true,
        sortOrder = sortOrder,
        systemKey = systemKey,
    )
}

/**
 * The 10 seeded categories with fixed ids, in display order, plus [cards] and [loans] (before Other).
 *
 * Icon keys are mapped to icons in the UI by `CategoryIcons` (feature/categories/ui).
 */
object DefaultCategories {
    val all: List<DefaultCategory> = listOf(
        DefaultCategory(1, R.string.category_bills, "receipt", "#F57C00"),
        DefaultCategory(2, R.string.category_insurance, "shield", "#1E88E5"),
        DefaultCategory(3, R.string.category_warranty, "verified", "#43A047"),
        DefaultCategory(4, R.string.category_identity, "badge", "#5E35B1"),
        DefaultCategory(5, R.string.category_medical, "medical", "#E53935"),
        DefaultCategory(6, R.string.category_vehicle, "car", "#6D4C41"),
        DefaultCategory(7, R.string.category_property, "home", "#00897B"),
        DefaultCategory(8, R.string.category_education, "school", "#3949AB"),
        DefaultCategory(9, R.string.category_tax, "tax", "#F9A825"),
        DefaultCategory(Category.OTHER_ID, R.string.category_other, "folder", "#757575"),
    )

    /** "Cards" (section 13, D115): seeded on new installs, inserted or adopted by `MIGRATION_3_4`. */
    val cards = SystemCategory(Category.CARDS_KEY, R.string.category_cards, "credit_card", "#00ACC1")

    /** "Loans" (section 17 part C): seeded on new installs, inserted or adopted by the 6 → 7 migration. */
    val loans = SystemCategory(Category.LOANS_KEY, R.string.category_loans, "bank", "#D81B60")

    /** SQL default for `documents.categoryId`; must equal [Category.OTHER_ID]. */
    const val OTHER_ID_SQL_DEFAULT = "10"
}
