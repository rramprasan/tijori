package com.docvault.feature.reminders.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.docvault.feature.documents.data.DocumentEntity
import com.docvault.feature.reminders.domain.ReminderRepeat
import com.docvault.feature.reminders.domain.ReminderType
import java.time.Instant
import java.time.LocalDate

@Entity(
    tableName = "reminders",
    foreignKeys = [
        ForeignKey(
            entity = DocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["documentId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index("documentId"),
        Index("triggerDate"),
    ],
)
data class ReminderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val documentId: Long,
    val type: ReminderType,
    val offsetDays: Int?,
    val triggerDate: LocalDate,
    val repeat: ReminderRepeat,
    val message: String?,
    val isEnabled: Boolean,
    val lastFiredAt: Instant?,
)
