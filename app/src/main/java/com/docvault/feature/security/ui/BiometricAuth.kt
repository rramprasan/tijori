package com.docvault.feature.security.ui

import android.app.KeyguardManager
import android.content.Context
import android.os.Build
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

/** Outcome of one prompt. */
sealed interface AuthResult {
    data object Success : AuthResult

    /** Closed by the user (or by leaving the app). Nothing to report. */
    data object Cancelled : AuthResult

    /** The device has no screen lock at all, so there is nothing to check against. */
    data object Unavailable : AuthResult

    /** E.g. too many attempts. [message] comes from the system, already localized (may be blank). */
    data class Error(val message: String) : AuthResult
}

/**
 * Biometric / device screen lock prompts (D40). Accepts strong biometrics **or** the device PIN,
 * pattern or password, so there is no app-specific PIN to forget. Android 8–10 can't combine
 * BIOMETRIC_STRONG with DEVICE_CREDENTIAL, so they use BIOMETRIC_WEAK (no crypto object is
 * involved; the prompt only gates the UI).
 */
object BiometricAuth {

    private val authenticators: Int
        get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            BIOMETRIC_STRONG or DEVICE_CREDENTIAL
        } else {
            BIOMETRIC_WEAK or DEVICE_CREDENTIAL
        }

    /** True if the prompt can be shown (the device has a screen lock). */
    fun isAvailable(context: Context): Boolean =
        BiometricManager.from(context).canAuthenticate(authenticators) == BiometricManager.BIOMETRIC_SUCCESS

    /**
     * True only if the device has no PIN, pattern or password at all. Removing the screen lock
     * needs the current one, so letting the user in then gives nothing away.
     */
    fun hasNoScreenLock(context: Context): Boolean =
        context.getSystemService(KeyguardManager::class.java)?.isDeviceSecure == false

    /**
     * Shows the system prompt. [onResult] is called once, on the main thread. Call while
     * [activity] is started.
     */
    fun authenticate(
        activity: FragmentActivity,
        title: String,
        subtitle: String?,
        onResult: (AuthResult) -> Unit,
    ) {
        if (!isAvailable(activity)) {
            onResult(if (hasNoScreenLock(activity)) AuthResult.Unavailable else AuthResult.Error(""))
            return
        }
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                onResult(AuthResult.Success)
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                onResult(
                    when (errorCode) {
                        BiometricPrompt.ERROR_USER_CANCELED,
                        BiometricPrompt.ERROR_CANCELED,
                        BiometricPrompt.ERROR_NEGATIVE_BUTTON,
                        -> AuthResult.Cancelled
                        BiometricPrompt.ERROR_NO_DEVICE_CREDENTIAL ->
                            if (hasNoScreenLock(activity)) AuthResult.Unavailable else AuthResult.Error(errString.toString())
                        else -> AuthResult.Error(errString.toString())
                    },
                )
            }
            // onAuthenticationFailed (one unrecognized finger) keeps the prompt open: nothing to do.
        }
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .apply { if (subtitle != null) setSubtitle(subtitle) }
            .setAllowedAuthenticators(authenticators)
            .setConfirmationRequired(false)
            .build()
        BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), callback).authenticate(info)
    }
}
