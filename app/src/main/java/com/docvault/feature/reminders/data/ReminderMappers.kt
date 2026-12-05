package com.docvault.feature.reminders.data

import com.docvault.feature.reminders.domain.Reminder

fun ReminderEntity.toDomain(): Reminder = Reminder(
    id = id,
    documentId = documentId,
    type = type,
    offsetDays = offsetDays,
    triggerDate = triggerDate,
    repeat = repeat,
    message = message,
    isEnabled = isEnabled,
    lastFiredAt = lastFiredAt,
)

fun Reminder.toEntity(): ReminderEntity = ReminderEntity(
    id = id,
    documentId = documentId,
    type = type,
    offsetDays = offsetDays,
    triggerDate = triggerDate,
    repeat = repeat,
    message = message,
    isEnabled = isEnabled,
    lastFiredAt = lastFiredAt,
)
