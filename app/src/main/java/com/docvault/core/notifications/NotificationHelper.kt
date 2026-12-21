package com.docvault.core.notifications

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.service.notification.StatusBarNotification
import androidx.annotation.StringRes
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.docvault.MainActivity
import com.docvault.R
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * One reminder notification for one document.
 * @property lines what is due ("Expires in 7 days", custom messages); shown joined.
 * @property offerRenewal adds the "Mark as renewed" action (opens the edit screen).
 */
data class ReminderNotification(
    val documentId: Long,
    val title: String,
    val lines: List<String>,
    val offerRenewal: Boolean,
)

/**
 * A money notification (section 17 part B): what is taken tomorrow for one bill or loan ([id]), or
 * the summary of bills to pay ([SUMMARY_ID]); or a budget that was reached ([id] = its category, part D),
 * or money lent or borrowed to be reminded about ([id] = the debt, part D).
 * @property lines one per bill for the opened notification; empty = just [text].
 * @property hiddenText shown instead of everything else with the app lock on (D41); names nothing.
 */
data class MoneyNotification(
    val id: Long,
    val title: String,
    val text: String,
    val lines: List<String> = emptyList(),
    val hiddenText: String,
) {
    companion object {
        /** Bills have ids from 1 up, loans from -1 down. */
        const val SUMMARY_ID = 0L
    }
}

/** Notification channels and reminder notifications. Everything is local; nothing is sent anywhere. */
@Singleton
class NotificationHelper @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    private val manager = NotificationManagerCompat.from(context)

    /** Safe to call on every app start; Android keeps the user's changes to an existing channel. */
    fun createChannels() {
        val reminders = NotificationChannelCompat.Builder(CHANNEL_REMINDERS, NotificationManagerCompat.IMPORTANCE_DEFAULT)
            .setName(context.getString(R.string.notification_channel_reminders))
            .setDescription(context.getString(R.string.notification_channel_reminders_description))
            .build()
        manager.createNotificationChannel(reminders)
        // Section 7: quiet channel for backup / restore progress, results and the monthly reminder.
        val backup = NotificationChannelCompat.Builder(CHANNEL_BACKUP, NotificationManagerCompat.IMPORTANCE_LOW)
            .setName(context.getString(R.string.notification_channel_backup))
            .setDescription(context.getString(R.string.notification_channel_backup_description))
            .build()
        manager.createNotificationChannel(backup)
    }

    /**
     * The ongoing notification of a running backup / restore (used by the foreground worker).
     * [progress] in 0..1, or null for an indeterminate bar. Names no documents.
     */
    fun backupProgress(title: String, progress: Float?): android.app.Notification =
        NotificationCompat.Builder(context, CHANNEL_BACKUP)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setProgress(PROGRESS_MAX, ((progress ?: 0f) * PROGRESS_MAX).toInt(), progress == null)
            .setContentIntent(pendingIntent(NotificationTarget.ACTION_OPEN_BACKUP, documentId = null, requestCode = BACKUP_PROGRESS_ID))
            .build()

    /**
     * A backup notice (result, monthly reminder) that opens the Backup screen. Returns false
     * when notifications can't be shown.
     */
    @SuppressLint("MissingPermission") // Checked right below.
    fun postBackupNotice(notificationId: Int, title: String, text: String): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        if (!manager.areNotificationsEnabled()) return false
        val notification = NotificationCompat.Builder(context, CHANNEL_BACKUP)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setContentIntent(pendingIntent(NotificationTarget.ACTION_OPEN_BACKUP, documentId = null, requestCode = notificationId))
            .build()
        manager.notify(notificationId, notification)
        return true
    }

    fun cancel(notificationId: Int) {
        manager.cancel(notificationId)
    }

    fun canPostReminders(): Boolean = context.canPostReminderNotifications()

    /**
     * Posts one notification per document (replacing an older one for the same document).
     * More than [GROUP_THRESHOLD] are bundled under a summary. Returns how many were posted
     * (0 when notifications are off).
     *
     * [hideContent] (app lock on, D41): no document titles or details anywhere, not even in the
     * shade of an unlocked phone; just "You have a document reminder". Tapping still opens the
     * document, behind the app lock.
     */
    @SuppressLint("MissingPermission") // Checked by canPostReminderNotifications() right below.
    fun postReminders(items: List<ReminderNotification>, hideContent: Boolean = false): Int {
        if (items.isEmpty() || !context.canPostReminderNotifications()) return 0
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return 0
        }
        val grouped = items.size > GROUP_THRESHOLD
        items.forEach { item -> manager.notify(notificationId(item.documentId), build(item, grouped, hideContent)) }
        if (grouped) manager.notify(SUMMARY_ID, buildSummary(items, hideContent))
        return items.size
    }

    fun cancelReminder(documentId: Long) {
        manager.cancel(notificationId(documentId))
    }

    /**
     * Posts money notifications, each replacing the one with the same id. They open the Money tab.
     * Two or more get a group header of their own: the one Android would make opens Home instead.
     * Returns false when notifications can't be shown.
     * @param silent for updating one that is already shown: no sound and no pop-up.
     */
    fun postMoney(items: List<MoneyNotification>, hideContent: Boolean, silent: Boolean = false): Boolean =
        postMoney(TAG_MONEY, items, hideContent, silent)

    /**
     * Posts "budget reached" notifications (section 17 part D), one per category ([MoneyNotification.id]
     * = the category's id), in the same group as the bills'. They open the Money tab.
     */
    fun postBudgets(items: List<MoneyNotification>, hideContent: Boolean): Boolean =
        postMoney(TAG_BUDGET, items, hideContent, silent = false)

    /**
     * Posts lend & borrow reminders (section 17 part D), one per debt ([MoneyNotification.id] = the
     * debt's id), in the same group. They open the Money tab.
     * @param silent for updating one that is already shown.
     */
    fun postDebts(items: List<MoneyNotification>, hideContent: Boolean, silent: Boolean = false): Boolean =
        postMoney(TAG_DEBT, items, hideContent, silent)

    @SuppressLint("MissingPermission") // Checked by canPostReminderNotifications() right below.
    private fun postMoney(tag: String, items: List<MoneyNotification>, hideContent: Boolean, silent: Boolean): Boolean {
        if (items.isEmpty() || !context.canPostReminderNotifications()) return false
        val shown = manager.activeNotifications.filter { it.isMoneyChild() }.mapTo(HashSet()) { it.tag to it.id }
        items.forEach { item ->
            val builder = moneyBuilder().setSilent(silent)
            if (hideContent) {
                builder.setContentTitle(context.getString(R.string.app_name)).setContentText(item.hiddenText)
            } else {
                builder.setContentTitle(item.title).setContentText(item.text).setStyle(
                    if (item.lines.isEmpty()) {
                        NotificationCompat.BigTextStyle().bigText(item.text)
                    } else {
                        NotificationCompat.InboxStyle().also { inbox -> item.lines.forEach(inbox::addLine) }
                    },
                )
            }
            manager.notify(tag, notificationId(item.id), builder.build())
            shown += tag to notificationId(item.id)
        }
        if (shown.size > 1) {
            val header = moneyBuilder()
                .setContentTitle(context.getString(R.string.app_name))
                .setContentText(context.getString(R.string.money_notification_public_text))
                .setGroupSummary(true)
                .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
                .setSilent(silent)
            manager.notify(TAG_MONEY, MONEY_GROUP_ID, header.build())
        }
        return true
    }

    private fun moneyBuilder(): NotificationCompat.Builder =
        baseBuilder(publicText = R.string.money_notification_public_text)
            .setGroup(GROUP_MONEY)
            .setContentIntent(pendingIntent(NotificationTarget.ACTION_OPEN_MONEY, documentId = null))

    /** True while the money notification with this id ([MoneyNotification.id]) is shown. */
    fun isMoneyShown(id: Long): Boolean =
        manager.activeNotifications.any { it.tag == TAG_MONEY && it.id == notificationId(id) }

    /** Takes back the bill notifications still shown, but those with the [keep] ids. Budgets' stay. */
    fun cancelMoney(keep: Set<Long> = emptySet()) = cancelMoney(TAG_MONEY, keep)

    /** Takes back the "budget reached" notifications still shown, but those of the [keep] categories. */
    fun cancelBudgets(keep: Set<Long> = emptySet()) = cancelMoney(TAG_BUDGET, keep)

    /** Takes back the lend & borrow reminders still shown, but those of the [keep] debts. */
    fun cancelDebts(keep: Set<Long> = emptySet()) = cancelMoney(TAG_DEBT, keep)

    /** The ids (debts) of the lend & borrow reminders shown. */
    fun shownDebts(): Set<Long> =
        manager.activeNotifications.filter { it.tag == TAG_DEBT }.mapTo(HashSet()) { it.id.toLong() }

    /** The ids (categories) of the "budget reached" notifications shown. */
    fun shownBudgets(): Set<Long> =
        manager.activeNotifications.filter { it.tag == TAG_BUDGET }.mapTo(HashSet()) { it.id.toLong() }

    private fun cancelMoney(tag: String, keep: Set<Long>) {
        val keepIds = keep.mapTo(HashSet(), ::notificationId)
        val active = manager.activeNotifications
        val gone = active.filter { it.tag == tag && it.id != MONEY_GROUP_ID && it.id !in keepIds }
        gone.forEach { manager.cancel(it.tag, it.id) }
        // The group header goes last, with the last of either kind: taking it back takes its group with it.
        val left = active.count { it.isMoneyChild() } - gone.size
        if (left == 0) manager.cancel(TAG_MONEY, MONEY_GROUP_ID)
    }

    private fun StatusBarNotification.isMoneyChild(): Boolean =
        (tag == TAG_MONEY && id != MONEY_GROUP_ID) || tag == TAG_BUDGET || tag == TAG_DEBT

    private fun build(item: ReminderNotification, grouped: Boolean, hideContent: Boolean): android.app.Notification {
        val builder = baseBuilder()
        if (hideContent) {
            builder
                .setContentTitle(context.getString(R.string.app_name))
                .setContentText(context.getString(R.string.notification_public_text))
        } else {
            builder
                .setContentTitle(item.title)
                .setContentText(item.lines.joinToString(" · "))
                .setStyle(NotificationCompat.BigTextStyle().bigText(item.lines.joinToString("\n")))
        }
        builder.setContentIntent(pendingIntent(NotificationTarget.ACTION_OPEN_DOCUMENT, item.documentId))
        if (item.offerRenewal) {
            builder.addAction(
                0,
                context.getString(R.string.notification_action_renewed),
                pendingIntent(NotificationTarget.ACTION_RENEW_DOCUMENT, item.documentId),
            )
        }
        if (grouped) builder.setGroup(GROUP_REMINDERS)
        return builder.build()
    }

    private fun buildSummary(items: List<ReminderNotification>, hideContent: Boolean): android.app.Notification {
        val title = context.resources.getQuantityString(R.plurals.notification_summary_title, items.size, items.size)
        val builder = baseBuilder().setContentTitle(title)
        if (hideContent) {
            builder.setContentText(context.getString(R.string.notification_public_text))
        } else {
            val inbox = NotificationCompat.InboxStyle().setBigContentTitle(title)
            items.forEach { inbox.addLine("${it.title} · ${it.lines.firstOrNull().orEmpty()}") }
            builder.setContentText(items.joinToString(", ") { it.title }).setStyle(inbox)
        }
        return builder
            .setGroup(GROUP_REMINDERS)
            .setGroupSummary(true)
            .setContentIntent(pendingIntent(NotificationTarget.ACTION_OPEN_REMINDERS, documentId = null))
            .build()
    }

    private fun baseBuilder(@StringRes publicText: Int = R.string.notification_public_text): NotificationCompat.Builder =
        NotificationCompat.Builder(context, CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_notification)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            // Document titles and amounts are private: the lock screen shows only a generic line.
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(
                NotificationCompat.Builder(context, CHANNEL_REMINDERS)
                    .setSmallIcon(R.drawable.ic_notification)
                    .setContentTitle(context.getString(R.string.app_name))
                    .setContentText(context.getString(publicText))
                    .build(),
            )

    /** Opens MainActivity, reusing the running instance (onNewIntent) when there is one. */
    private fun pendingIntent(
        action: String,
        documentId: Long?,
        requestCode: Int = documentId?.let(::notificationId) ?: SUMMARY_ID,
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .setAction(action)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        if (documentId != null) intent.putExtra(NotificationTarget.EXTRA_DOCUMENT_ID, documentId)
        // Request code keeps one PendingIntent per document (the action tells open / renew apart).
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    /** Row ids are small positive numbers; 0 is left for the summaries. */
    private fun notificationId(rowId: Long): Int = (rowId % Int.MAX_VALUE).toInt()

    companion object {
        const val CHANNEL_REMINDERS = "reminders"
        const val CHANNEL_BACKUP = "backup"

        /** Backup notification ids are negative: reminder ids are document ids (and 0). */
        const val BACKUP_PROGRESS_ID = -1
        const val BACKUP_RESULT_ID = -2
        const val BACKUP_REMINDER_ID = -3

        /** Money notifications use the ids of bills and loans under this tag, so they never replace a document's. */
        private const val TAG_MONEY = "money"
        /** "Budget reached" notifications, with the category's id (part D). */
        private const val TAG_BUDGET = "money_budget"
        /** Lend & borrow reminders, with the debt's id (part D). */
        private const val TAG_DEBT = "money_debt"
        private const val GROUP_MONEY = "com.docvault.MONEY"

        /** No row id becomes this one: bills count up from 1 and loans down from -1. */
        private const val MONEY_GROUP_ID = Int.MIN_VALUE
        private const val PROGRESS_MAX = 100
        private const val GROUP_REMINDERS = "com.docvault.REMINDERS"
        private const val SUMMARY_ID = 0
        private const val GROUP_THRESHOLD = 3
    }
}

/**
 * True when reminder notifications can be shown: permission granted (Android 13+), app
 * notifications on, and the Reminders channel not blocked.
 */
fun Context.canPostReminderNotifications(): Boolean {
    if (Build.VERSION.SDK_INT >= 33 &&
        ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
    ) {
        return false
    }
    val manager = NotificationManagerCompat.from(this)
    if (!manager.areNotificationsEnabled()) return false
    val channel = manager.getNotificationChannelCompat(NotificationHelper.CHANNEL_REMINDERS)
    return channel == null || channel.importance != NotificationManagerCompat.IMPORTANCE_NONE
}
