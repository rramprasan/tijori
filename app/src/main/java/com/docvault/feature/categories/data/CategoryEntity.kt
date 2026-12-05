package com.docvault.feature.categories.data

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "categories",
    indices = [Index(value = ["name"], unique = true)],
)
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** NOCASE collation makes the unique index case-insensitive ("Bills" == "bills"). */
    @ColumnInfo(collate = ColumnInfo.NOCASE) val name: String,
    val iconKey: String,
    val colorHex: String,
    val isDefault: Boolean,
    val sortOrder: Int,
)

/** Query result: a category plus the number of documents in it. */
data class CategoryWithCount(
    @Embedded val category: CategoryEntity,
    val documentCount: Int,
)
