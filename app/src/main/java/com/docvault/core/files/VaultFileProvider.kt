package com.docvault.core.files

import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider

/**
 * FileProvider for vault files (share / "Open with") and camera output. Paths are limited to
 * `res/xml/file_paths.xml`; access only through per-URI temporary grants.
 *
 * Stored files have UUID names, so the original name travels as a query parameter and is
 * reported as [OpenableColumns.DISPLAY_NAME] (FileProvider ignores the query when locating the file).
 */
class VaultFileProvider : FileProvider() {

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor {
        val cursor = super.query(uri, projection, selection, selectionArgs, sortOrder)
        val displayName = ContentSource.sanitizeDisplayName(uri.getQueryParameter(PARAM_DISPLAY_NAME))
            ?: return cursor
        val nameColumn = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (nameColumn < 0 || !cursor.moveToFirst()) return cursor
        val columns = cursor.columnNames
        val row = arrayOfNulls<Any?>(columns.size)
        for (i in columns.indices) {
            row[i] = when {
                i == nameColumn -> displayName
                cursor.getType(i) == Cursor.FIELD_TYPE_INTEGER -> cursor.getLong(i)
                cursor.getType(i) == Cursor.FIELD_TYPE_NULL -> null
                else -> cursor.getString(i)
            }
        }
        cursor.close()
        return MatrixCursor(columns, 1).apply { addRow(row) }
    }

    companion object {
        const val PARAM_DISPLAY_NAME = "displayName"
    }
}
