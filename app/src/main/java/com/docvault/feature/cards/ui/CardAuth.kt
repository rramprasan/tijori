package com.docvault.feature.cards.ui

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.os.Build
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.docvault.R

/** Why a card prompt didn't succeed. Cancelling is silent; the others get a message. */
enum class CardAuthFailure { NO_SCREEN_LOCK, FAILED }

/**
 * The fingerprint / PIN prompt in front of a card number (section 13). A success opens the card key
 * for 30 s (`CardNumberCipher`), so callers read the number right after [authenticate].
 *
 * - Android 11+: strong biometric **or** the device PIN / pattern / password in one prompt.
 * - Android 8–10: the app lock's weak biometrics can't open a Keystore key, so the prompt asks for a
 *   strong biometric with a "Use PIN" button; without one (or on "Use PIN") the system's own
 *   "confirm your PIN" screen is shown ([confirmCredential]). Callers also use [confirmCredential]
 *   when the key still says "not authenticated" after a biometric success.
 */
class CardAuthenticator internal constructor(
    private val activity: FragmentActivity?,
    private val title: String,
    private val subtitle: String,
    private val usePin: String,
    private val launchConfirm: (onSuccess: () -> Unit, onFailure: (CardAuthFailure) -> Unit, onCancel: () -> Unit) -> Unit,
) {

    /** [onCancel]: the user closed the prompt (no message needed). */
    fun authenticate(onSuccess: () -> Unit, onFailure: (CardAuthFailure) -> Unit, onCancel: () -> Unit = {}) {
        val activity = activity ?: return onFailure(CardAuthFailure.FAILED)
        if (!isDeviceSecure(activity)) return onFailure(CardAuthFailure.NO_SCREEN_LOCK)
        val modern = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
        val authenticators = if (modern) BIOMETRIC_STRONG or DEVICE_CREDENTIAL else BIOMETRIC_STRONG
        if (BiometricManager.from(activity).canAuthenticate(authenticators) != BiometricManager.BIOMETRIC_SUCCESS) {
            // No strong biometric (Android 8–10) or the prompt can't run: the system PIN screen.
            return confirmCredential(onSuccess, onFailure, onCancel)
        }
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                when (errorCode) {
                    BiometricPrompt.ERROR_NEGATIVE_BUTTON -> confirmCredential(onSuccess, onFailure, onCancel)
                    BiometricPrompt.ERROR_USER_CANCELED, BiometricPrompt.ERROR_CANCELED -> onCancel()
                    BiometricPrompt.ERROR_NO_DEVICE_CREDENTIAL -> onFailure(CardAuthFailure.NO_SCREEN_LOCK)
                    else -> onFailure(CardAuthFailure.FAILED)
                }
            }
        }
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setAllowedAuthenticators(authenticators)
            .setConfirmationRequired(false)
            .apply { if (!modern) setNegativeButtonText(usePin) }
            .build()
        BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), callback).authenticate(info)
    }

    /** The system's "confirm your PIN / pattern / password" screen. */
    fun confirmCredential(onSuccess: () -> Unit, onFailure: (CardAuthFailure) -> Unit, onCancel: () -> Unit = {}) =
        launchConfirm(onSuccess, onFailure, onCancel)

    private fun isDeviceSecure(context: Context): Boolean =
        context.getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true
}

/** [titleRes] is the prompt's title, e.g. "Show card number". */
@Composable
fun rememberCardAuthenticator(@StringRes titleRes: Int = R.string.card_auth_title): CardAuthenticator {
    val activity = LocalActivity.current as? FragmentActivity
    val title = stringResource(titleRes)
    val subtitle = stringResource(R.string.card_auth_subtitle)
    val usePin = stringResource(R.string.card_auth_use_pin)
    val pending = remember { arrayOfNulls<Pair<() -> Unit, () -> Unit>>(1) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val callbacks = pending[0]
        pending[0] = null
        // Cancelling the PIN screen is silent, like cancelling the prompt.
        if (result.resultCode == Activity.RESULT_OK) callbacks?.first?.invoke() else callbacks?.second?.invoke()
    }
    val currentLauncher = rememberUpdatedState(launcher)
    return remember(activity, title, subtitle, usePin) {
        CardAuthenticator(activity, title, subtitle, usePin) { onSuccess, onFailure, onCancel ->
            val keyguard = activity?.getSystemService(KeyguardManager::class.java)
            @Suppress("DEPRECATION") // The replacement (BiometricPrompt with DEVICE_CREDENTIAL) needs Android 11.
            val intent = keyguard?.createConfirmDeviceCredentialIntent(title, subtitle)
            if (intent == null) {
                onFailure(CardAuthFailure.NO_SCREEN_LOCK)
            } else {
                pending[0] = onSuccess to onCancel
                try {
                    currentLauncher.value.launch(intent)
                } catch (e: android.content.ActivityNotFoundException) {
                    pending[0] = null
                    onFailure(CardAuthFailure.FAILED)
                }
            }
        }
    }
}
