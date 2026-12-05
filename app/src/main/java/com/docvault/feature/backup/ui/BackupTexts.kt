package com.docvault.feature.backup.ui

import androidx.annotation.StringRes
import com.docvault.R
import com.docvault.feature.backup.domain.BackupError

/** User-facing explanation of a failed backup / restore (screen and notification). */
@StringRes
fun BackupError.messageRes(): Int = when (this) {
    BackupError.PASSWORD_REQUIRED -> R.string.backup_error_password_required
    BackupError.WRONG_PASSWORD -> R.string.backup_error_wrong_password
    BackupError.NOT_A_BACKUP -> R.string.backup_error_not_a_backup
    BackupError.NEWER_VERSION -> R.string.backup_error_newer_version
    BackupError.DAMAGED -> R.string.backup_error_damaged
    BackupError.NOT_ENOUGH_SPACE -> R.string.backup_error_no_space
    BackupError.UNREADABLE -> R.string.backup_error_unreadable
    BackupError.WRITE_FAILED -> R.string.backup_error_write_failed
    BackupError.INTERRUPTED -> R.string.backup_error_interrupted
    BackupError.UNKNOWN -> R.string.backup_error_unknown
}
