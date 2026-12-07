package com.docvault.feature.documents.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.docvault.feature.categories.data.CategoryEntity
import com.docvault.feature.categories.data.DefaultCategories
import com.docvault.feature.people.data.PersonEntity
import java.time.Instant
import java.time.LocalDate

@Entity(
    tableName = "documents",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            // Deleting a category moves its documents to "Other" (the column default).
            onDelete = ForeignKey.SET_DEFAULT,
        ),
        // Section 14: deleting a family member keeps their documents, with no one set (D105).
        ForeignKey(
            entity = PersonEntity::class,
            parentColumns = ["id"],
            childColumns = ["personId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [
        Index("categoryId"),
        Index("expiryDate"),
        Index("personId"),
    ],
)
data class DocumentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    @ColumnInfo(defaultValue = DefaultCategories.OTHER_ID_SQL_DEFAULT) val categoryId: Long,
    val provider: String?,
    val referenceNumber: String?,
    val issueDate: LocalDate?,
    val expiryDate: LocalDate?,
    /** Minor units (paise / cents), see D6. */
    val amount: Long?,
    /** ISO 4217 code. */
    val currency: String?,
    val notes: String?,
    val isFavorite: Boolean,
    val createdAt: Instant,
    val updatedAt: Instant,
    /** The family member it belongs to; null = no one / shared by the household (D101). Room v3. */
    val personId: Long? = null,
)
