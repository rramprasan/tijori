package com.docvault.core.security

import java.io.Closeable
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Encrypted file format for vault files and thumbnails (D37): streaming AES-256-GCM in segments,
 * so large files never have to fit in memory and any byte range can be read on its own (the PDF
 * viewer seeks).
 *
 * ```
 * header  = magic "DVE1" (4) | salt (16) | nonce prefix (7)
 * segment = AES-GCM(fileKey', nonce, plaintext[64 KiB], aad = header)  → ciphertext + 16-byte tag
 * fileKey' = HKDF-SHA256(fileKey, salt, "DocVault file v1")   (a fresh key per file)
 * nonce   = nonce prefix (7) | segment index (4, big-endian) | last-segment flag (1)
 * ```
 * The index and last flag in the nonce stop segments being reordered, dropped or the file being
 * truncated without the tag check failing. Every file has at least one (possibly empty) segment.
 */
@Singleton
class VaultCipher @Inject constructor(
    private val cryptoManager: CryptoManager,
) {
    private val random = SecureRandom()

    /** True if [file] starts with the encrypted-file magic (files written before section 6 don't). */
    fun isEncrypted(file: File): Boolean {
        if (file.length() < HEADER_SIZE) return false
        val start = ByteArray(MAGIC.size)
        FileInputStream(file).use { input -> if (input.readFully(start) < MAGIC.size) return false }
        return start.contentEquals(MAGIC)
    }

    /**
     * Wraps [sink]: bytes written are encrypted. Call [EncryptingOutputStream.finish] to write the
     * last segment (or `close()`, which finishes and closes [sink]).
     */
    fun encryptingStream(sink: OutputStream): EncryptingOutputStream {
        val salt = ByteArray(SALT_SIZE).also(random::nextBytes)
        val noncePrefix = ByteArray(NONCE_PREFIX_SIZE).also(random::nextBytes)
        val header = MAGIC + salt + noncePrefix
        return EncryptingOutputStream(sink, header, deriveKey(salt), noncePrefix)
    }

    /** Opens an encrypted [file] for random-access reading. @throws IOException if it is damaged. */
    fun openReader(file: File): EncryptedFileReader = EncryptedFileReader.open(file) { salt -> deriveKey(salt) }

    /**
     * A stream of the plaintext of [file]. Files from before encryption (no magic) are read as
     * they are, so nothing breaks while the one-time migration is still running.
     */
    fun openInputStream(file: File): InputStream =
        if (isEncrypted(file)) DecryptingInputStream(openReader(file)) else FileInputStream(file)

    /** Plaintext size of [file] (encrypted or not). */
    fun plaintextSize(file: File): Long =
        if (isEncrypted(file)) openReader(file).use { it.size } else file.length()

    private fun deriveKey(salt: ByteArray): SecretKey {
        val ikm = cryptoManager.fileKey().encoded
        // HKDF (RFC 5869) with one output block: PRK = HMAC(salt, IKM); OKM = HMAC(PRK, info | 0x01).
        val extract = Mac.getInstance(HMAC).apply { init(SecretKeySpec(salt, HMAC)) }
        val prk = extract.doFinal(ikm)
        val expand = Mac.getInstance(HMAC).apply { init(SecretKeySpec(prk, HMAC)) }
        expand.update(HKDF_INFO)
        expand.update(1.toByte())
        val okm = expand.doFinal()
        prk.fill(0)
        ikm.fill(0)
        return SecretKeySpec(okm, 0, KEY_SIZE, "AES")
    }

    companion object {
        internal val MAGIC = byteArrayOf('D'.code.toByte(), 'V'.code.toByte(), 'E'.code.toByte(), '1'.code.toByte())
        internal const val SALT_SIZE = 16
        internal const val NONCE_PREFIX_SIZE = 7
        internal const val HEADER_SIZE = 4 + SALT_SIZE + NONCE_PREFIX_SIZE
        internal const val SEGMENT_SIZE = 64 * 1024
        internal const val TAG_SIZE = 16
        internal const val CIPHER_SEGMENT_SIZE = SEGMENT_SIZE + TAG_SIZE
        internal const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val KEY_SIZE = 32
        private const val HMAC = "HmacSHA256"
        private val HKDF_INFO = "DocVault file v1".toByteArray(Charsets.US_ASCII)

        internal fun nonce(prefix: ByteArray, index: Int, last: Boolean): ByteArray =
            ByteBuffer.allocate(NONCE_PREFIX_SIZE + 5)
                .put(prefix)
                .putInt(index)
                .put(if (last) 1.toByte() else 0.toByte())
                .array()

        private fun InputStream.readFully(buffer: ByteArray): Int {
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

/** Encrypts into [sink] segment by segment. Not thread-safe. */
class EncryptingOutputStream internal constructor(
    private val sink: OutputStream,
    private val header: ByteArray,
    private val key: SecretKey,
    private val noncePrefix: ByteArray,
) : OutputStream() {

    private val cipher = Cipher.getInstance(VaultCipher.TRANSFORMATION)
    private val buffer = ByteArray(VaultCipher.SEGMENT_SIZE)
    private val out = ByteArray(VaultCipher.CIPHER_SEGMENT_SIZE)
    private var buffered = 0
    private var index = 0
    private var finished = false

    /** Plaintext bytes written so far. */
    var plaintextBytes: Long = 0L
        private set

    init {
        sink.write(header)
    }

    override fun write(b: Int) {
        write(byteArrayOf(b.toByte()), 0, 1)
    }

    override fun write(b: ByteArray, off: Int, len: Int) {
        check(!finished) { "Stream already finished" }
        var offset = off
        var remaining = len
        while (remaining > 0) {
            // A full buffer is only written once more data arrives: the last segment is special.
            if (buffered == buffer.size) writeSegment(last = false)
            val count = minOf(remaining, buffer.size - buffered)
            System.arraycopy(b, offset, buffer, buffered, count)
            buffered += count
            offset += count
            remaining -= count
            plaintextBytes += count
        }
    }

    /** Writes the last segment and flushes [sink] without closing it. */
    fun finish() {
        if (finished) return
        writeSegment(last = true)
        finished = true
        buffer.fill(0)
        sink.flush()
    }

    override fun flush() {
        sink.flush()
    }

    override fun close() {
        try {
            finish()
        } finally {
            sink.close()
        }
    }

    private fun writeSegment(last: Boolean) {
        try {
            cipher.init(
                Cipher.ENCRYPT_MODE,
                key,
                GCMParameterSpec(VaultCipher.TAG_SIZE * 8, VaultCipher.nonce(noncePrefix, index, last)),
            )
            cipher.updateAAD(header)
            val written = cipher.doFinal(buffer, 0, buffered, out, 0)
            sink.write(out, 0, written)
        } catch (e: GeneralSecurityException) {
            throw IOException("Encryption failed", e)
        }
        index++
        buffered = 0
    }
}

/**
 * Random-access reader of an encrypted file. Keeps one decrypted segment cached. Not
 * thread-safe: use from one thread at a time.
 */
class EncryptedFileReader private constructor(
    private val file: RandomAccessFile,
    private val header: ByteArray,
    private val key: SecretKey,
    private val segmentCount: Int,
    /** Plaintext size in bytes. */
    val size: Long,
) : Closeable {

    private val noncePrefix = header.copyOfRange(header.size - VaultCipher.NONCE_PREFIX_SIZE, header.size)
    private val cipher = Cipher.getInstance(VaultCipher.TRANSFORMATION)
    private val cipherBuffer = ByteArray(VaultCipher.CIPHER_SEGMENT_SIZE)
    private val plainBuffer = ByteArray(VaultCipher.SEGMENT_SIZE)
    private var cachedIndex = -1
    private var cachedLength = 0

    /**
     * Copies up to [length] plaintext bytes starting at [position] into [dest]. Returns the
     * number of bytes copied, or -1 at the end of the file.
     */
    fun read(position: Long, dest: ByteArray, offset: Int, length: Int): Int {
        if (position >= size) return -1
        var pos = position
        var written = 0
        while (written < length && pos < size) {
            val segment = (pos / VaultCipher.SEGMENT_SIZE).toInt()
            val inSegment = (pos % VaultCipher.SEGMENT_SIZE).toInt()
            loadSegment(segment)
            val count = minOf(length - written, cachedLength - inSegment)
            if (count <= 0) break
            System.arraycopy(plainBuffer, inSegment, dest, offset + written, count)
            written += count
            pos += count
        }
        return written
    }

    private fun loadSegment(index: Int) {
        if (index == cachedIndex) return
        val start = VaultCipher.HEADER_SIZE + index.toLong() * VaultCipher.CIPHER_SEGMENT_SIZE
        val length = minOf(VaultCipher.CIPHER_SEGMENT_SIZE.toLong(), file.length() - start).toInt()
        if (length < VaultCipher.TAG_SIZE) throw IOException("Encrypted file is truncated")
        file.seek(start)
        file.readFully(cipherBuffer, 0, length)
        cachedIndex = -1
        try {
            cipher.init(
                Cipher.DECRYPT_MODE,
                key,
                GCMParameterSpec(
                    VaultCipher.TAG_SIZE * 8,
                    VaultCipher.nonce(noncePrefix, index, last = index == segmentCount - 1),
                ),
            )
            cipher.updateAAD(header)
            cachedLength = cipher.doFinal(cipherBuffer, 0, length, plainBuffer, 0)
        } catch (e: GeneralSecurityException) {
            throw IOException("Encrypted file is damaged or was written with another key", e)
        }
        cachedIndex = index
    }

    override fun close() {
        plainBuffer.fill(0)
        file.close()
    }

    companion object {
        internal fun open(path: File, keyForSalt: (ByteArray) -> SecretKey): EncryptedFileReader {
            val file = RandomAccessFile(path, "r")
            try {
                val total = file.length()
                val payload = total - VaultCipher.HEADER_SIZE
                if (payload < VaultCipher.TAG_SIZE) throw IOException("Not an encrypted vault file")
                val header = ByteArray(VaultCipher.HEADER_SIZE)
                file.readFully(header)
                if (!header.copyOfRange(0, VaultCipher.MAGIC.size).contentEquals(VaultCipher.MAGIC)) {
                    throw IOException("Not an encrypted vault file")
                }
                val segments = ((payload + VaultCipher.CIPHER_SEGMENT_SIZE - 1) / VaultCipher.CIPHER_SEGMENT_SIZE)
                val lastSegment = payload - (segments - 1) * VaultCipher.CIPHER_SEGMENT_SIZE
                if (lastSegment < VaultCipher.TAG_SIZE || segments > Int.MAX_VALUE) {
                    throw IOException("Encrypted file is truncated")
                }
                val salt = header.copyOfRange(VaultCipher.MAGIC.size, VaultCipher.MAGIC.size + VaultCipher.SALT_SIZE)
                val key = try {
                    keyForSalt(salt)
                } catch (e: GeneralSecurityException) {
                    throw IOException("Vault key unavailable", e)
                }
                return EncryptedFileReader(
                    file = file,
                    header = header,
                    key = key,
                    segmentCount = segments.toInt(),
                    size = payload - segments * VaultCipher.TAG_SIZE,
                )
            } catch (e: Exception) {
                file.close()
                throw e
            }
        }
    }
}

/** Sequential plaintext stream over an [EncryptedFileReader]; closes it on [close]. */
private class DecryptingInputStream(private val reader: EncryptedFileReader) : InputStream() {
    private var position = 0L
    private var mark = 0L

    override fun read(): Int {
        val one = ByteArray(1)
        return if (read(one, 0, 1) < 0) -1 else one[0].toInt() and 0xFF
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        if (len == 0) return 0
        val count = reader.read(position, b, off, len)
        if (count > 0) position += count
        return count
    }

    override fun skip(n: Long): Long {
        val skipped = n.coerceIn(0, reader.size - position)
        position += skipped
        return skipped
    }

    override fun available(): Int = (reader.size - position).coerceIn(0, Int.MAX_VALUE.toLong()).toInt()

    override fun markSupported(): Boolean = true

    override fun mark(readlimit: Int) {
        mark = position
    }

    override fun reset() {
        position = mark
    }

    override fun close() = reader.close()
}
