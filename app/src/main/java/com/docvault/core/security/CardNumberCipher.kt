package com.docvault.core.security

import android.app.KeyguardManager
import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.security.keystore.UserNotAuthenticatedException
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.GeneralSecurityException
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.PublicKey
import java.security.spec.MGF1ParameterSpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.spec.OAEPParameterSpec
import javax.crypto.spec.PSource
import javax.inject.Inject
import javax.inject.Singleton

/** The card key can't be used now: the user must unlock it with a fingerprint or PIN first. */
class CardKeyLockedException(cause: Throwable? = null) : GeneralSecurityException("Card key needs authentication", cause)

/** The card key is gone or permanently invalid (screen lock removed); sealed numbers are lost (D117). */
class CardKeyLostException(cause: Throwable? = null) : GeneralSecurityException("Card key lost", cause)

/**
 * Seals full card numbers (section 13, D113) with their own Keystore key, separate from the
 * database key (which needs no user check so the reminder job can open the DB):
 *
 * - **RSA-2048 key pair** `docvault_cards_v1`, OAEP (SHA-256, MGF1 SHA-1 for Keystore
 *   compatibility). The private key needs a fingerprint or the device PIN / pattern / password
 *   within the last **30 s**; enrolling a new fingerprint does not invalidate it (Q5).
 * - **Sealing uses the public key in software** (no prompt), so saving a card and restoring a
 *   backup in the background both work. Only [unseal] needs the private key.
 * - Format: `version(1) | RSA-OAEP ciphertext(256)`; the plaintext is the digits, as ASCII.
 *   [LOST_MARKER] (one 0 byte) marks a number lost with the key.
 *
 * Plain digits only ever live in `CharArray` / `ByteArray`s that are wiped after use.
 */
@Singleton
class CardNumberCipher @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {

    enum class KeyState {
        /** No PIN, pattern or password on the phone: a key that needs one can't exist. */
        NO_SCREEN_LOCK,

        /** Not created yet, or deleted by Android when the screen lock was removed. */
        MISSING,

        /** Permanently invalidated (screen lock removed and set again): unusable. */
        INVALIDATED,

        /** Usable (may still need a prompt before [unseal]). */
        READY,
    }

    fun isDeviceSecure(): Boolean = context.getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true

    /** Probes the key without a prompt: initialising a decrypt cipher tells locked from lost. */
    fun keyState(): KeyState {
        if (!isDeviceSecure()) return KeyState.NO_SCREEN_LOCK
        val key = try {
            privateKey()
        } catch (e: GeneralSecurityException) {
            Log.w(TAG, "Card key unreadable", e)
            return KeyState.INVALIDATED
        } ?: return KeyState.MISSING
        return try {
            newCipher().init(Cipher.DECRYPT_MODE, key, OAEP)
            KeyState.READY
        } catch (_: UserNotAuthenticatedException) {
            KeyState.READY
        } catch (_: KeyPermanentlyInvalidatedException) {
            KeyState.INVALIDATED
        } catch (e: GeneralSecurityException) {
            Log.w(TAG, "Card key unusable", e)
            KeyState.INVALIDATED
        }
    }

    /** Deletes the key pair (lost or invalid); the next [seal] makes a new one. */
    fun deleteKey() {
        try {
            keyStore().deleteEntry(KEY_ALIAS)
        } catch (e: GeneralSecurityException) {
            Log.w(TAG, "Could not delete the card key", e)
        }
    }

    /**
     * Seals [digits] (not wiped here). Creates the key pair when missing.
     * @return null when the phone has no screen lock (only the last 4 digits can be kept).
     * @throws GeneralSecurityException if the Keystore fails.
     */
    fun seal(digits: CharArray): ByteArray? {
        if (!isDeviceSecure()) return null
        val publicKey = publicKey() ?: run {
            generateKeyPair()
            publicKey() ?: throw GeneralSecurityException("Card key pair not created")
        }
        val plain = ByteArray(digits.size) { digits[it].code.toByte() }
        try {
            val cipher = newCipher()
            cipher.init(Cipher.ENCRYPT_MODE, publicKey, OAEP)
            val sealed = cipher.doFinal(plain)
            return byteArrayOf(FORMAT_VERSION) + sealed
        } finally {
            plain.fill(0)
        }
    }

    /**
     * Opens a number sealed by [seal]. The caller wipes the result.
     * @throws CardKeyLockedException when no fingerprint / PIN was given in the last 30 s.
     * @throws CardKeyLostException when the key is gone or invalid, or [sealed] is the lost marker.
     */
    fun unseal(sealed: ByteArray): CharArray {
        if (sealed.size < 2 || sealed[0] != FORMAT_VERSION) throw CardKeyLostException()
        val key = try {
            privateKey()
        } catch (e: GeneralSecurityException) {
            throw CardKeyLostException(e)
        } ?: throw CardKeyLostException()
        val cipher = newCipher()
        try {
            cipher.init(Cipher.DECRYPT_MODE, key, OAEP)
        } catch (e: UserNotAuthenticatedException) {
            throw CardKeyLockedException(e)
        } catch (e: KeyPermanentlyInvalidatedException) {
            throw CardKeyLostException(e)
        }
        val plain = try {
            cipher.doFinal(sealed, 1, sealed.size - 1)
        } catch (e: UserNotAuthenticatedException) {
            throw CardKeyLockedException(e)
        } catch (e: KeyPermanentlyInvalidatedException) {
            throw CardKeyLostException(e)
        } catch (e: GeneralSecurityException) {
            // Older Keystores report an expired auth window only as a failed operation.
            if (isAuthWindowError(e)) throw CardKeyLockedException(e)
            throw CardKeyLostException(e)
        }
        return try {
            CharArray(plain.size) { plain[it].toInt().toChar() }
        } finally {
            plain.fill(0)
        }
    }

    private fun isAuthWindowError(e: Throwable): Boolean {
        var cause: Throwable? = e
        while (cause != null) {
            if (cause is UserNotAuthenticatedException) return true
            if (cause.message?.contains("not authenticated", ignoreCase = true) == true) return true
            cause = cause.cause
        }
        return false
    }

    private fun keyStore(): KeyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }

    private fun privateKey(): PrivateKey? = keyStore().getKey(KEY_ALIAS, null) as? PrivateKey

    /**
     * A software copy of the public key: encrypting through the Keystore would enforce the
     * private key's authentication rules on some versions.
     */
    private fun publicKey(): PublicKey? {
        val certificate = keyStore().getCertificate(KEY_ALIAS) ?: return null
        val keystoreKey = certificate.publicKey
        return KeyFactory.getInstance(keystoreKey.algorithm).generatePublic(X509EncodedKeySpec(keystoreKey.encoded))
    }

    private fun generateKeyPair() {
        val builder = KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setKeySize(KEY_SIZE)
            .setDigests(KeyProperties.DIGEST_SHA256, KeyProperties.DIGEST_SHA1)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_RSA_OAEP)
            .setUserAuthenticationRequired(true)
            // Q5: a new fingerprint keeps the numbers; only removing the screen lock loses them.
            .setInvalidatedByBiometricEnrollment(false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.setUserAuthenticationParameters(
                AUTH_WINDOW_SECONDS,
                KeyProperties.AUTH_BIOMETRIC_STRONG or KeyProperties.AUTH_DEVICE_CREDENTIAL,
            )
        } else {
            @Suppress("DEPRECATION")
            builder.setUserAuthenticationValidityDurationSeconds(AUTH_WINDOW_SECONDS)
        }
        KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_RSA, ANDROID_KEYSTORE).apply {
            initialize(builder.build())
            generateKeyPair()
        }
    }

    private fun newCipher(): Cipher = Cipher.getInstance(TRANSFORMATION)

    companion object {
        private const val TAG = "CardNumberCipher"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "docvault_cards_v1"
        private const val KEY_SIZE = 2048
        private const val TRANSFORMATION = "RSA/ECB/OAEPWithSHA-256AndMGF1Padding"
        private const val FORMAT_VERSION: Byte = 1

        /** How long one fingerprint / PIN keeps the key open (section 13). */
        const val AUTH_WINDOW_SECONDS = 30

        private val OAEP = OAEPParameterSpec("SHA-256", "MGF1", MGF1ParameterSpec.SHA1, PSource.PSpecified.DEFAULT)

        /** Stored instead of a sealed number lost with the key: "enter it again" (D117). */
        val LOST_MARKER: ByteArray get() = byteArrayOf(0)

        fun isLostMarker(sealed: ByteArray?): Boolean = sealed != null && sealed.size == 1 && sealed[0] == 0.toByte()
    }
}
