package com.docvault.feature.categories.domain

/**
 * A document category (Bills, Insurance, ... or a user-created one).
 *
 * @property iconKey stable key mapped to a Material icon in the UI layer.
 * @property colorHex `#RRGGBB` accent color.
 * @property isDefault seeded categories cannot be deleted.
 * @property documentCount number of documents in this category (filled by list queries; 0 otherwise).
 * @property systemKey set for categories the app depends on ([CARDS_KEY], section 13; [LOANS_KEY],
 *   section 17); null otherwise.
 */
data class Category(
    val id: Long = 0,
    val name: String,
    val iconKey: String,
    val colorHex: String,
    val isDefault: Boolean = false,
    val sortOrder: Int = 0,
    val documentCount: Int = 0,
    val systemKey: String? = null,
) {
    /** The seeded "Cards" category (section 13): its documents have card details. */
    val isCards: Boolean get() = systemKey == CARDS_KEY

    /**
     * The "Loans" category (section 17 part C). [isDefault] tells whose it is: false = a category
     * of that name the user had made, which the app uses for loans and changes nothing else about.
     */
    val isLoans: Boolean get() = systemKey == LOANS_KEY

    companion object {
        /** [systemKey] of the "Cards" category (section 13, D115). */
        const val CARDS_KEY = "cards"

        /** [systemKey] of the "Loans" category (section 17 part C, D140). */
        const val LOANS_KEY = "loans"

        /** Ids of the seeded "Bills" and "Insurance" categories (D12): receipts go to Bills (D144). */
        const val BILLS_ID = 1L
        const val INSURANCE_ID = 2L

        /** Id of the seeded "Other" category; documents fall back to it when their category is deleted. */
        const val OTHER_ID = 10L
    }
}

/** Thrown when a category name is already used (names are unique, case-insensitive). */
class CategoryNameTakenException(name: String) :
    IllegalArgumentException("A category named \"$name\" already exists")

/** Thrown when trying to delete a seeded default category. */
class DefaultCategoryDeletionException(name: String) :
    IllegalArgumentException("Default category \"$name\" cannot be deleted")
