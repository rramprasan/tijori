package com.docvault.core.database

import android.content.Context
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.docvault.feature.categories.data.DefaultCategories

/**
 * Seeds the default categories when the database file is first created.
 *
 * Runs inside Room's create transaction, before any DAO can read the table, so the UI never
 * sees an empty category list. Names come from string resources and are stored in the
 * language the device uses at first launch (they are user data afterwards and can be renamed).
 *
 * Categories get fixed ids so "Other" has a known id that documents fall back to when their
 * category is deleted (`ON DELETE SET DEFAULT`, see decision D12).
 */
class SeedDatabaseCallback(private val context: Context) : RoomDatabase.Callback() {

    override fun onCreate(db: SupportSQLiteDatabase) {
        super.onCreate(db)
        DefaultCategories.all.forEachIndexed { index, seed ->
            db.execSQL(
                "INSERT INTO categories (id, name, iconKey, colorHex, isDefault, sortOrder) " +
                    "VALUES (?, ?, ?, ?, 1, ?)",
                arrayOf<Any>(
                    seed.id,
                    context.getString(seed.nameRes),
                    seed.iconKey,
                    seed.colorHex,
                    index,
                ),
            )
        }
    }
}
