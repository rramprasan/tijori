package com.docvault.core.database

import android.content.Context
import android.util.Log
import com.docvault.core.security.CryptoManager
import dagger.hilt.android.qualifiers.ApplicationContext
import net.zetetic.database.sqlcipher.SQLiteDatabase
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * SQLCipher setup for Room (D39).
 *
 * The 32-byte database key comes from [CryptoManager] (wrapped by the Keystore key) and is handed
 * to SQLCipher as a raw key (`x'…'`), so no slow passphrase derivation runs on every open.
 *
 * A database created before section 6 is plain SQLite: [openHelperFactory] converts it once with
 * `sqlcipher_export` into a new encrypted file and swaps it in with an atomic rename (the plain
 * file stays untouched until the encrypted copy is complete).
 */
@Singleton
class DatabaseEncryption @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val cryptoManager: CryptoManager,
) {
    /** Room's open-helper factory. Encrypts a leftover plain database first. Blocking. */
    fun openHelperFactory(): SupportOpenHelperFactory {
        System.loadLibrary("sqlcipher")
        val key = rawKey()
        val database = context.getDatabasePath(AppDatabase.NAME)
        if (isPlainSqlite(database)) encryptInPlace(database, key)
        return SupportOpenHelperFactory(key)
    }

    /** SQLCipher raw-key syntax: `x'<64 hex digits>'` as bytes. */
    private fun rawKey(): ByteArray {
        val secret = cryptoManager.databaseKey()
        val hex = buildString(secret.size * 2) { secret.forEach { append("%02x".format(it.toInt() and 0xFF)) } }
        secret.fill(0)
        return "x'$hex'".toByteArray(Charsets.US_ASCII)
    }

    private fun encryptInPlace(plain: File, key: ByteArray) {
        val encrypted = File(plain.parentFile, plain.name + ENCRYPTING_SUFFIX)
        deleteWithSidecars(encrypted)
        Log.i(TAG, "Encrypting the existing database")
        // CREATE_IF_NECESSARY: an ATTACHed file is opened with the main connection's flags.
        val flags = SQLiteDatabase.OPEN_READWRITE or SQLiteDatabase.CREATE_IF_NECESSARY
        val db = SQLiteDatabase.openDatabase(plain.path, "", null, flags, null)
        try {
            val version = db.version
            db.execSQL("ATTACH DATABASE ? AS encrypted KEY ?", arrayOf(encrypted.path, String(key, Charsets.US_ASCII)))
            db.rawQuery("SELECT sqlcipher_export('encrypted')", emptyArray<String>()).use { it.moveToFirst() }
            // sqlcipher_export copies schema and rows, but not the schema version Room checks.
            db.execSQL("PRAGMA encrypted.user_version = $version")
            db.execSQL("DETACH DATABASE encrypted")
        } finally {
            db.close()
        }
        // The plain connection is closed (its WAL checkpointed); drop leftovers so SQLite never
        // replays the old WAL into the new file, then replace the plain file in one step.
        sidecars(plain).forEach { it.delete() }
        if (!encrypted.renameTo(plain)) throw IOException("Could not replace the plain database")
        sidecars(encrypted).forEach { it.delete() }
    }

    private fun isPlainSqlite(file: File): Boolean {
        if (!file.isFile || file.length() < SQLITE_HEADER.size) return false
        val start = ByteArray(SQLITE_HEADER.size)
        FileInputStream(file).use { input -> if (input.read(start) != start.size) return false }
        return start.contentEquals(SQLITE_HEADER)
    }

    private fun sidecars(file: File): List<File> =
        listOf("-wal", "-shm", "-journal").map { File(file.parentFile, file.name + it) }

    private fun deleteWithSidecars(file: File) {
        file.delete()
        sidecars(file).forEach { it.delete() }
    }

    private companion object {
        const val TAG = "DatabaseEncryption"
        const val ENCRYPTING_SUFFIX = ".encrypting"
        /** Every plain SQLite 3 file starts with this; an SQLCipher file looks random. */
        val SQLITE_HEADER = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)
    }
}
