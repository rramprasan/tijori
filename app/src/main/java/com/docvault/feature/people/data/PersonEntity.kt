package com.docvault.feature.people.data

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.Instant

/**
 * A family member (section 14): a name and a color, nothing more. Documents point at it through
 * `documents.personId` (`ON DELETE SET NULL`, D105).
 */
@Entity(
    tableName = "people",
    indices = [Index(value = ["name"], unique = true)],
)
data class PersonEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** NOCASE collation makes the unique index case-insensitive ("Riya" == "riya"), like category names. */
    @ColumnInfo(collate = ColumnInfo.NOCASE) val name: String,
    /** `#RRGGBB`, from the category palette. */
    val colorHex: String,
    val sortOrder: Int,
    val createdAt: Instant,
)

/** Query result: a person plus the number of documents that belong to them. */
data class PersonWithCount(
    @Embedded val person: PersonEntity,
    val documentCount: Int,
)
