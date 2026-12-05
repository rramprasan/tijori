package com.docvault.feature.backup.data

import com.docvault.core.security.EncryptingOutputStream
import com.docvault.core.security.VaultCipher
import com.docvault.feature.backup.domain.BackupError
import com.docvault.feature.backup.domain.BackupException
import java.io.BufferedInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.PushbackInputStream
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Optional password protection of a backup file (D43). The whole zip is encrypted:
 *
 * ```
 * header  = magic "DVBK" (4) | version 1 (1) | PBKDF2 iterations (4, big-endian) | salt (16) | nonce prefix (7)
 * key     = PBKDF2-HMAC-SHA256(password, salt, iterations) → 256-bit AES key
 * body    = the vault file segments (VaultCipher, D37): AES-256-GCM per 64 KiB, nonce = prefix |
 *           segment index | last flag, header as AAD
 * ```
 * The key depends only on the password, never on this device's Keystore, so the file can be
 * restored on any phone. A wrong password fails the first segment's tag check. A backup without
 * a password is a plain zip.
 */
@Singleton
class BackupCipher @Inject constructor() {

    private val random = SecureRandom()

    /** Wraps [sink]: everything written is encrypted with [password]. Call `finish()` at the end. */
    fun encryptingStream(sink: OutputStream, password: CharArray): EncryptingOutputStream {
        val salt = ByteArray(SALT_SIZE).also(random::nextBytes)
        val noncePrefix = ByteArray(VaultCipher.NONCE_PREFIX_SIZE).also(random::nextBytes)
        val header = ByteBuffer.allocate(HEADER_SIZE)
            .put(MAGIC)
            .put(VERSION)
            .putInt(ITERATIONS)
            .put(salt)
            .put(noncePrefix)
            .array()
        return EncryptingOutputStream(sink, header, deriveKey(password, salt, ITERATIONS), noncePrefix)
    }

    /**
     * Opens a backup stream: a plain zip as it is, an encrypted one decrypted with [password].
     * @throws BackupException NOT_A_BACKUP, PASSWORD_REQUIRED, WRONG_PASSWORD or DAMAGED.
     */
    fun open(source: InputStream, password: CharArray?): OpenedBackup {
        val input = BufferedInputStream(source, BUFFER_SIZE)
        input.mark(MAGIC.size)
        val start = ByteArray(MAGIC.size)
        val read = input.readFully(start)
        input.reset()
        return when {
            read == MAGIC.size && start.contentEquals(ZIP_MAGIC) -> OpenedBackup(input, encrypted = false)
            read == MAGIC.size && start.contentEquals(MAGIC) -> {
                if (password == null) throw BackupException(BackupError.PASSWORD_REQUIRED)
                OpenedBackup(decrypting(input, password), encrypted = true)
            }
            else -> throw BackupException(BackupError.NOT_A_BACKUP)
        }
    }

    private fun decrypting(input: InputStream, password: CharArray): InputStream {
        val header = ByteArray(HEADER_SIZE)
        if (input.readFully(header) < HEADER_SIZE) throw BackupException(BackupError.DAMAGED)
        val buffer = ByteBuffer.wrap(header, MAGIC.size, HEADER_SIZE - MAGIC.size)
        val version = buffer.get()
        if (version != VERSION) throw BackupException(BackupError.NEWER_VERSION)
        val iterations = buffer.int
        if (iterations !in MIN_ITERATIONS..MAX_ITERATIONS) throw BackupException(BackupError.DAMAGED)
        val salt = ByteArray(SALT_SIZE).also { buffer.get(it) }
        val noncePrefix = ByteArray(VaultCipher.NONCE_PREFIX_SIZE).also { buffer.get(it) }
        val key = deriveKey(password, salt, iterations)
        return DecryptingStream(input, header, key, noncePrefix).also { it.verifyFirstSegment() }
    }

    private fun deriveKey(password: CharArray, salt: ByteArray, iterations: Int): SecretKey {
        val spec = PBEKeySpec(password, salt, iterations, KEY_BITS)
        try {
            val bytes = SecretKeyFactory.getInstance(KDF).generateSecret(spec).encoded
            return SecretKeySpec(bytes, "AES").also { bytes.fill(0) }
        } finally {
            spec.clearPassword()
        }
    }

    /** A backup stream ready to unzip. */
    class OpenedBackup(val input: InputStream, val encrypted: Boolean)

    /**
     * Sequential decryption of the segment format (the source can't seek). Reads one segment
     * ahead to know whether the current one is the last. A failed tag on the first segment means
     * a wrong password; later it means the file is damaged or was cut short.
     */
    private class DecryptingStream(
        source: InputStream,
        private val header: ByteArray,
        private val key: SecretKey,
        private val noncePrefix: ByteArray,
    ) : InputStream() {
        private val source = PushbackInputStream(source, 1)
        private val cipher = Cipher.getInstance(VaultCipher.TRANSFORMATION)
        private val cipherBuffer = ByteArray(VaultCipher.CIPHER_SEGMENT_SIZE)
        private val plain = ByteArray(VaultCipher.SEGMENT_SIZE)
        private var plainLength = 0
        private var position = 0
        private var index = 0
        private var finished = false

        fun verifyFirstSegment() {
            if (index == 0) loadSegment()
        }

        override fun read(): Int {
            val one = ByteArray(1)
            return if (read(one, 0, 1) < 0) -1 else one[0].toInt() and 0xFF
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            while (position == plainLength) {
                if (finished) return -1
                loadSegment()
            }
            val count = minOf(len, plainLength - position)
            System.arraycopy(plain, position, b, off, count)
            position += count
            return count
        }

        override fun close() {
            plain.fill(0)
            source.close()
        }

        private fun loadSegment() {
            val length = source.readFully(cipherBuffer)
            val last = if (length < cipherBuffer.size) {
                true
            } else {
                val next = source.read()
                if (next >= 0) source.unread(next)
                next < 0
            }
            if (length < VaultCipher.TAG_SIZE) throw BackupException(BackupError.DAMAGED)
            try {
                cipher.init(
                    Cipher.DECRYPT_MODE,
                    key,
                    GCMParameterSpec(VaultCipher.TAG_SIZE * 8, VaultCipher.nonce(noncePrefix, index, last)),
                )
                cipher.updateAAD(header)
                plainLength = cipher.doFinal(cipherBuffer, 0, length, plain, 0)
            } catch (e: AEADBadTagException) {
                throw BackupException(if (index == 0) BackupError.WRONG_PASSWORD else BackupError.DAMAGED, e)
            } catch (e: GeneralSecurityException) {
                throw BackupException(BackupError.DAMAGED, e)
            }
            position = 0
            index++
            finished = last
        }
    }

    private companion object {
        val MAGIC = byteArrayOf('D'.code.toByte(), 'V'.code.toByte(), 'B'.code.toByte(), 'K'.code.toByte())
        val ZIP_MAGIC = byteArrayOf(0x50, 0x4B, 0x03, 0x04)
        const val VERSION: Byte = 1
        const val SALT_SIZE = 16
        const val HEADER_SIZE = 4 + 1 + 4 + SALT_SIZE + VaultCipher.NONCE_PREFIX_SIZE

        const val KDF = "PBKDF2WithHmacSHA256"
        const val KEY_BITS = 256
        /** Stored per file, so it can be raised later without breaking older backups. */
        const val ITERATIONS = 310_000
        const val MIN_ITERATIONS = 10_000
        const val MAX_ITERATIONS = 10_000_000
        const val BUFFER_SIZE = 64 * 1024

        fun InputStream.readFully(buffer: ByteArray): Int {
            var total = 0
            while (total < buffer.size) {
                val read = read(buffer, total, buffer.size - total)
                if (read < 0) break
                total += read
            }
            return total
        }
    }
}
