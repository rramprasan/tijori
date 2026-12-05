package com.docvault.core.security

import android.content.Context
import android.os.Handler
import android.os.HandlerThread
import android.os.ParcelFileDescriptor
import android.os.ProxyFileDescriptorCallback
import android.os.storage.StorageManager
import android.system.ErrnoException
import android.system.OsConstants
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Read-only, seekable file descriptors over encrypted files (API 26+
 * `StorageManager.openProxyFileDescriptor`). `PdfRenderer` needs a real, seekable descriptor;
 * this serves it decrypted bytes on demand, so no plaintext copy is written to disk (D37).
 *
 * The kernel forwards reads to [ProxyFileDescriptorCallback] on one background thread, which
 * owns each [EncryptedFileReader]. Never read such a descriptor on that thread.
 */
@Singleton
class DecryptedFileDescriptors @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val cipher: VaultCipher,
) {
    private val handler: Handler by lazy {
        val thread = HandlerThread("vault-fd").apply { start() }
        Handler(thread.looper)
    }

    /** Opens [file] read-only: decrypted through a proxy if encrypted, else directly. Blocking. */
    fun open(file: File): ParcelFileDescriptor {
        if (!cipher.isEncrypted(file)) return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        val reader = cipher.openReader(file)
        return try {
            context.getSystemService(StorageManager::class.java).openProxyFileDescriptor(
                ParcelFileDescriptor.MODE_READ_ONLY,
                ReaderCallback(reader),
                handler,
            )
        } catch (e: Exception) {
            reader.close()
            throw e
        }
    }

    private class ReaderCallback(private val reader: EncryptedFileReader) : ProxyFileDescriptorCallback() {
        override fun onGetSize(): Long = reader.size

        override fun onRead(offset: Long, size: Int, data: ByteArray): Int = try {
            reader.read(offset, data, 0, size).coerceAtLeast(0)
        } catch (e: Exception) {
            throw ErrnoException("onRead", OsConstants.EIO, e)
        }

        override fun onRelease() {
            reader.close()
        }
    }
}
