package com.docvault.feature.categories.data

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "categories",
    indices = [
        Index(value = ["name"], unique = true),
        Index(value = ["systemKey"], unique = true),
    ],
)
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** NOCASE collation makes the unique index case-insensitive ("Bills" == "bills"). */
    @ColumnInfo(collate = ColumnInfo.NOCASE) val name: String,
    val iconKey: String,
    val colorHex: String,
    val isDefault: Boolean,
    val sortOrder: Int,
    /**
     * Marks a category the app itself depends on, e.g. "cards" (section 13). Unlike the fixed ids
     * of the first ten (D12), such a category's id depends on the install, so it is found by this
     * key. Null for every other category. Room v4.
     */
    val systemKey: String? = null,
)

/** Query result: a category plus the number of documents in it. */
data class CategoryWithCount(
    @Embedded val category: CategoryEntity,
    val documentCount: Int,
)
