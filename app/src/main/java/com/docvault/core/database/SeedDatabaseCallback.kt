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
 * The first ten get fixed ids so "Other" has a known id that documents fall back to when their
 * category is deleted (`ON DELETE SET DEFAULT`, see decision D12). "Cards" (section 13) comes
 * after them with the next AUTOINCREMENT id and is found by its `systemKey`; it is listed just
 * before Other, as `MIGRATION_3_4` places it on upgraded installs.
 */
class SeedDatabaseCallback(private val context: Context) : RoomDatabase.Callback() {

    override fun onCreate(db: SupportSQLiteDatabase) {
        super.onCreate(db)
        val fixed = DefaultCategories.all
        fixed.forEachIndexed { index, seed ->
            // Other (the last one) moves one place down to make room for Cards.
            val sortOrder = if (index == fixed.lastIndex) index + 1 else index
            db.execSQL(
                "INSERT INTO categories (id, name, iconKey, colorHex, isDefault, sortOrder) " +
                    "VALUES (?, ?, ?, ?, 1, ?)",
                arrayOf<Any>(seed.id, context.getString(seed.nameRes), seed.iconKey, seed.colorHex, sortOrder),
            )
        }
        val cards = DefaultCategories.cards
        db.execSQL(
            "INSERT INTO categories (name, iconKey, colorHex, isDefault, sortOrder, systemKey) VALUES (?, ?, ?, 1, ?, ?)",
            arrayOf<Any>(context.getString(cards.nameRes), cards.iconKey, cards.colorHex, fixed.lastIndex, cards.systemKey),
        )
    }
}
