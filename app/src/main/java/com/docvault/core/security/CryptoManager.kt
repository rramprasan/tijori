package com.docvault.core.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import javax.inject.Singleton

/** The Keystore key is gone (e.g. device reset) or broken, so stored secrets can't be opened. */
class VaultKeyUnavailableException(message: String, cause: Throwable? = null) : GeneralSecurityException(message, cause)

/**
 * Key management (D36).
 *
 * - One **master key**: AES-256-GCM in the Android Keystore. It never leaves the Keystore and
 *   needs no user authentication, so the daily reminder check can open the database while the
 *   app (or the phone) is locked.
 * - Random 256-bit **secrets** (file key, database key), each encrypted ("wrapped") by the master
 *   key and kept in `noBackupFilesDir/keys/<name>.key` as `version | iv(12) | ciphertext+tag`.
 *   Bulk crypto then runs in software with the unwrapped secret, which is much faster than
 *   sending every 64 KB block through the Keystore.
 *
 * If the master key is lost, the wrapped secrets can't be opened and the data is unrecoverable
 * (the section 7 backup is the way out). Secrets are cached in memory for the process lifetime.
 */
@Singleton
class CryptoManager @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    private val keysDir: File get() = File(context.noBackupFilesDir, KEYS_DIR)
    private val secrets = HashMap<String, ByteArray>()

    /** AES-256 key for vault files and thumbnails ([VaultCipher]). */
    fun fileKey(): SecretKey = SecretKeySpec(secret(FILE_SECRET), "AES")

    /** 32 random bytes for SQLCipher. Returns a copy; the caller may wipe it. */
    fun databaseKey(): ByteArray = secret(DATABASE_SECRET).copyOf()

    @Synchronized
    private fun secret(name: String): ByteArray {
        secrets[name]?.let { return it }
        val file = File(keysDir, "$name.key")
        val value = if (file.isFile) unwrap(file) else createSecret(file)
        secrets[name] = value
        return value
    }

    private fun createSecret(file: File): ByteArray {
        val secret = ByteArray(SECRET_SIZE).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, masterKey(createIfMissing = true))
        val iv = cipher.iv
        check(iv.size == IV_SIZE) { "Unexpected IV size ${iv.size}" }
        val sealed = cipher.doFinal(secret)
        keysDir.mkdirs()
        val part = File(keysDir, file.name + ".part")
        try {
            part.outputStream().use { out ->
                out.write(FORMAT_VERSION)
                out.write(iv)
                out.write(sealed)
                out.fd.sync()
            }
            if (!part.renameTo(file)) throw IOException("Could not store ${file.name}")
        } finally {
            part.delete()
        }
        return secret
    }

    private fun unwrap(file: File): ByteArray {
        val bytes = file.readBytes()
        if (bytes.size < 1 + IV_SIZE + TAG_BITS / 8 || bytes[0].toInt() != FORMAT_VERSION) {
            throw VaultKeyUnavailableException("${file.name} is damaged")
        }
        val key = masterKey(createIfMissing = false)
            ?: throw VaultKeyUnavailableException("Keystore key missing; ${file.name} can't be opened")
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, bytes, 1, IV_SIZE))
            cipher.doFinal(bytes, 1 + IV_SIZE, bytes.size - 1 - IV_SIZE)
        } catch (e: GeneralSecurityException) {
            throw VaultKeyUnavailableException("Could not unwrap ${file.name}", e)
        }
    }

    private fun masterKey(createIfMissing: Boolean): SecretKey? {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getKey(MASTER_KEY_ALIAS, null) as? SecretKey)?.let { return it }
        if (!createIfMissing) return null
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                MASTER_KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                // No user authentication and no "unlocked device" requirement: reminders must
                // still work in the background while the phone is locked.
                .setUserAuthenticationRequired(false)
                .build(),
        )
        return generator.generateKey()
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val MASTER_KEY_ALIAS = "docvault_master_v1"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val KEYS_DIR = "keys"
        const val FILE_SECRET = "files"
        const val DATABASE_SECRET = "database"
        const val SECRET_SIZE = 32
        const val IV_SIZE = 12
        const val TAG_BITS = 128
        const val FORMAT_VERSION = 1
    }
}
