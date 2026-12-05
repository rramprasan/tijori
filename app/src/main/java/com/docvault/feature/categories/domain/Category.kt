package com.docvault.feature.categories.domain

/**
 * A document category (Bills, Insurance, ... or a user-created one).
 *
 * @property iconKey stable key mapped to a Material icon in the UI layer.
 * @property colorHex `#RRGGBB` accent color.
 * @property isDefault seeded categories cannot be deleted.
 * @property documentCount number of documents in this category (filled by list queries; 0 otherwise).
 */
data class Category(
    val id: Long = 0,
    val name: String,
    val iconKey: String,
    val colorHex: String,
    val isDefault: Boolean = false,
    val sortOrder: Int = 0,
    val documentCount: Int = 0,
) {
    companion object {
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
