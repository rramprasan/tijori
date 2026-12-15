package com.docvault.core.notifications

import android.content.Intent

/** Where a tapped notification (or one of its actions) takes the user. */
sealed interface NotificationTarget {

    /** The document's detail screen; with [edit], its edit screen on top ("Mark as renewed"). */
    data class Document(val documentId: Long, val edit: Boolean = false) : NotificationTarget

    /** The Reminders tab (the group summary). */
    data object Reminders : NotificationTarget

    /** The Backup & restore screen (backup progress, results, monthly reminder). */
    data object Backup : NotificationTarget

    /** The Money tab (bills that are due, section 17 part B). */
    data object Money : NotificationTarget

    companion object {
        internal const val ACTION_OPEN_DOCUMENT = "com.docvault.action.OPEN_DOCUMENT"
        internal const val ACTION_RENEW_DOCUMENT = "com.docvault.action.RENEW_DOCUMENT"
        internal const val ACTION_OPEN_REMINDERS = "com.docvault.action.OPEN_REMINDERS"
        internal const val ACTION_OPEN_BACKUP = "com.docvault.action.OPEN_BACKUP"
        internal const val ACTION_OPEN_MONEY = "com.docvault.action.OPEN_MONEY"
        internal const val EXTRA_DOCUMENT_ID = "com.docvault.extra.DOCUMENT_ID"

        /** The target of an intent built by [NotificationHelper], or null for any other intent. */
        fun from(intent: Intent): NotificationTarget? = when (intent.action) {
            ACTION_OPEN_DOCUMENT, ACTION_RENEW_DOCUMENT -> {
                val id = intent.getLongExtra(EXTRA_DOCUMENT_ID, 0L)
                if (id > 0L) Document(id, edit = intent.action == ACTION_RENEW_DOCUMENT) else null
            }
            ACTION_OPEN_REMINDERS -> Reminders
            ACTION_OPEN_BACKUP -> Backup
            ACTION_OPEN_MONEY -> Money
            else -> null
        }
    }
}
