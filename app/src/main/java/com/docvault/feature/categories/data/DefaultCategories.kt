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
 * The 10 seeded categories, in display order.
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

    /** SQL default for `documents.categoryId`; must equal [Category.OTHER_ID]. */
    const val OTHER_ID_SQL_DEFAULT = "10"
}
