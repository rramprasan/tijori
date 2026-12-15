package com.docvault.feature.reminders.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.docvault.R
import com.docvault.core.designsystem.LocalBrandColors
import com.docvault.core.notifications.canPostReminderNotifications

/**
 * Whether reminder notifications can be shown, and how to turn them on.
 * @property canPost permission granted, app notifications and the Reminders channel on.
 * @property canAskOnItsOwn Android 13+, permission missing and the app never asked: it may
 *  show the system dialog by itself (once, when the first reminder exists).
 */
@Stable
class NotificationAccess internal constructor(
    val canPost: Boolean,
    val canAskOnItsOwn: Boolean,
    private val onRequestPermission: () -> Unit,
    private val onTurnOn: () -> Unit,
) {
    /** Shows the system permission dialog. */
    fun requestPermission() = onRequestPermission()

    /**
     * The banner's "Turn on": the system dialog while Android still allows it, otherwise the
     * app's notification settings (permission denied twice, or notifications switched off there).
     */
    fun turnOn() = onTurnOn()
}

/**
 * @param permissionAsked from DataStore; null while loading.
 * @param onPermissionAsked records that the app asked (called right before the dialog shows).
 */
@Composable
fun rememberNotificationAccess(permissionAsked: Boolean?, onPermissionAsked: () -> Unit): NotificationAccess {
    val context = LocalContext.current
    val activity = LocalActivity.current
    var canPost by remember { mutableStateOf(context.canPostReminderNotifications()) }

    // The user may change it in system settings and come back.
    LifecycleResumeEffect(context) {
        canPost = context.canPostReminderNotifications()
        onPauseOrDispose { }
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        canPost = context.canPostReminderNotifications()
    }

    val needsPermission = Build.VERSION.SDK_INT >= 33 &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED

    val request: () -> Unit = {
        if (Build.VERSION.SDK_INT >= 33) {
            onPermissionAsked()
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    val turnOn: () -> Unit = {
        val systemDialogAllowed = Build.VERSION.SDK_INT >= 33 && needsPermission && (
            permissionAsked == false ||
                activity?.let { ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.POST_NOTIFICATIONS) } == true
            )
        if (systemDialogAllowed) request() else context.openNotificationSettings()
    }
    return NotificationAccess(
        canPost = canPost,
        canAskOnItsOwn = needsPermission && permissionAsked == false,
        onRequestPermission = request,
        onTurnOn = turnOn,
    )
}

/**
 * Asks for the notification permission once, the first time [hasReminders] is true
 * (i.e. after the first reminder was created).
 */
@Composable
fun AskNotificationPermissionOnce(access: NotificationAccess, hasReminders: Boolean) {
    LaunchedEffect(hasReminders, access.canAskOnItsOwn) {
        if (hasReminders && access.canAskOnItsOwn) access.requestPermission()
    }
}

/**
 * A gentle notice shown while reminders exist but notifications can't be shown (section 16): a soft
 * blue strip with a bell, the reason and "Turn on" — right above the reminders, not in Settings.
 */
@Composable
fun NotificationsOffBanner(
    onTurnOn: () -> Unit,
    modifier: Modifier = Modifier,
    body: String = stringResource(R.string.notifications_off_body),
) {
    val brand = LocalBrandColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(brand.signatureSoft, MaterialTheme.shapes.medium)
            .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(Icons.Outlined.Notifications, contentDescription = null, tint = brand.signature, modifier = Modifier.size(20.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.notifications_off_title), style = MaterialTheme.typography.titleSmall)
            Text(
                body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        TextButton(onClick = onTurnOn) { Text(stringResource(R.string.notifications_turn_on)) }
    }
}

private fun Context.openNotificationSettings() {
    val appNotifications = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
    try {
        startActivity(appNotifications)
    } catch (_: ActivityNotFoundException) {
        try {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
        } catch (_: ActivityNotFoundException) {
            // Nothing to open on this device.
        }
    }
}
