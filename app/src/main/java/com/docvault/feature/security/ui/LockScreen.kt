package com.docvault.feature.security.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.docvault.R
import com.docvault.core.designsystem.Dimens
import com.docvault.core.designsystem.PreviewSurface
import com.docvault.core.designsystem.ThemePreviews

/**
 * Covers the whole app while it is locked (the screens stay composed underneath, so the user
 * returns to where they were). Shows the system prompt each time the app comes to the front;
 * "Unlock" shows it again after a cancel. Back leaves the app instead of reaching the content.
 *
 * If the phone has no screen lock any more there is nothing to check: the user can continue,
 * which turns the app lock off ([onContinueWithoutLock]).
 */
@Composable
fun LockScreen(
    onAuthenticationStarted: () -> Unit,
    onAuthenticationFinished: (success: Boolean) -> Unit,
    onContinueWithoutLock: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val activity = LocalActivity.current as? FragmentActivity
    val context = LocalContext.current
    val title = stringResource(R.string.lock_prompt_title)
    val subtitle = stringResource(R.string.lock_prompt_subtitle)
    val defaultError = stringResource(R.string.lock_error_generic)
    var prompting by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var noScreenLock by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current

    fun prompt() {
        if (activity == null || prompting) return
        prompting = true
        error = null
        onAuthenticationStarted()
        BiometricAuth.authenticate(activity, title, subtitle) { result ->
            prompting = false
            onAuthenticationFinished(result == AuthResult.Success)
            // Haptics map (section 11 F): Confirm on unlock, Reject on a failed attempt.
            when (result) {
                AuthResult.Success -> haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                AuthResult.Cancelled -> Unit
                AuthResult.Unavailable -> noScreenLock = true
                is AuthResult.Error -> {
                    haptics.performHapticFeedback(HapticFeedbackType.Reject)
                    error = result.message.ifBlank { defaultError }
                }
            }
        }
    }

    // Also fires when the lock screen first appears while the app is in front.
    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        // Back from Settings with a screen lock set up now: use it.
        if (noScreenLock && !BiometricAuth.hasNoScreenLock(context)) noScreenLock = false
        if (!noScreenLock) prompt()
    }
    BackHandler { activity?.moveTaskToBack(true) }

    LockScreenContent(
        noScreenLock = noScreenLock,
        error = error,
        prompting = prompting,
        onUnlock = ::prompt,
        onContinueWithoutLock = onContinueWithoutLock,
        onOpenSecuritySettings = {
            try {
                context.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))
            } catch (_: ActivityNotFoundException) {
                // Unusual device without that screen; "Continue" still works.
            }
        },
        modifier = modifier,
    )
}

/**
 * Branded lock screen: a subtle `primaryContainer → surface` gradient, the app icon in a circle
 * with a small lock badge, the headline, and the action buttons full width at the bottom
 * (within thumb reach). The text part scrolls if it doesn't fit (very large text).
 */
@Composable
private fun LockScreenContent(
    noScreenLock: Boolean,
    error: String?,
    prompting: Boolean,
    onUnlock: () -> Unit,
    onContinueWithoutLock: () -> Unit,
    onOpenSecuritySettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Surface(modifier = modifier.fillMaxSize(), color = colors.surface) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(colors.primaryContainer, colors.surface)))
                .safeDrawingPadding()
                .padding(horizontal = Dimens.space24, vertical = Dimens.space24),
        ) {
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    LockedAppIcon()
                    Spacer(Modifier.height(Dimens.space24))
                    Text(
                        text = stringResource(R.string.lock_title),
                        style = MaterialTheme.typography.headlineMedium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.semantics { heading() },
                    )
                    Spacer(Modifier.height(Dimens.space8))
                    Text(
                        text = stringResource(if (noScreenLock) R.string.lock_no_screen_lock else R.string.lock_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    error?.let { message ->
                        Spacer(Modifier.height(Dimens.space12))
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.error,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        )
                    }
                }
            }
            Spacer(Modifier.height(Dimens.space16))
            if (noScreenLock) {
                Button(onClick = onContinueWithoutLock, modifier = Modifier.fillMaxWidth().heightIn(min = BigButtonHeight)) {
                    Text(stringResource(R.string.lock_continue_without))
                }
                Spacer(Modifier.height(Dimens.space8))
                OutlinedButton(onClick = onOpenSecuritySettings, modifier = Modifier.fillMaxWidth().heightIn(min = BigButtonHeight)) {
                    Text(stringResource(R.string.lock_open_security_settings))
                }
            } else {
                Button(
                    onClick = onUnlock,
                    enabled = !prompting,
                    modifier = Modifier.fillMaxWidth().heightIn(min = BigButtonHeight),
                ) { Text(stringResource(R.string.lock_unlock)) }
            }
        }
    }
}

private val IconCircleSize = 96.dp
private val LockBadgeSize = 32.dp
private val BigButtonHeight = 56.dp

/**
 * The adaptive icon's foreground on its teal background, cut to a [IconCircleSize] circle the way
 * a round launcher mask shows it (the 108 dp layer at 144 dp shows its 72 dp visible part at 96 dp),
 * with a small lock badge at the bottom end. Decorative.
 */
@Composable
private fun LockedAppIcon(modifier: Modifier = Modifier) {
    // TODO(section-10): group H cross-fades the badge to an open lock on unlock.
    Box(modifier.size(IconCircleSize)) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .clip(CircleShape)
                .background(colorResource(R.color.ic_launcher_background)),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(R.drawable.ic_launcher_foreground),
                contentDescription = null,
                modifier = Modifier.requiredSize(IconCircleSize * 1.5f),
            )
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .size(LockBadgeSize)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@ThemePreviews
@Composable
private fun LockScreenPreview() {
    PreviewSurface {
        LockScreenContent(
            noScreenLock = false,
            error = null,
            prompting = false,
            onUnlock = {},
            onContinueWithoutLock = {},
            onOpenSecuritySettings = {},
        )
    }
}

@ThemePreviews
@Composable
private fun LockScreenNoScreenLockPreview() {
    PreviewSurface {
        LockScreenContent(
            noScreenLock = true,
            error = "Couldn’t confirm it’s you. Try again.",
            prompting = false,
            onUnlock = {},
            onContinueWithoutLock = {},
            onOpenSecuritySettings = {},
        )
    }
}
