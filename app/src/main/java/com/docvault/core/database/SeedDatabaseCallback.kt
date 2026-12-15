package com.docvault.core.database

import android.content.Context
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.docvault.feature.categories.data.DefaultCategories
import com.docvault.feature.money.data.MoneyDefaults

/**
 * Seeds the default categories when the database file is first created.
 *
 * Runs inside Room's create transaction, before any DAO can read the table, so the UI never
 * sees an empty category list. Names come from string resources and are stored in the
 * language the device uses at first launch (they are user data afterwards and can be renamed).
 *
 * The first ten get fixed ids so "Other" has a known id that documents fall back to when their
 * category is deleted (`ON DELETE SET DEFAULT`, see decision D12). "Cards" (section 13) and "Loans"
 * (section 17 part C) come after them with the next AUTOINCREMENT ids and are found by their
 * `systemKey`; they are listed just before Other, as the migrations place them on upgraded installs.
 *
 * Money's categories and the "Cash" label (section 17) are seeded too, as `MIGRATION_4_5` does.
 */
class SeedDatabaseCallback(private val context: Context) : RoomDatabase.Callback() {

    override fun onCreate(db: SupportSQLiteDatabase) {
        super.onCreate(db)
        val fixed = DefaultCategories.all
        val system = listOf(DefaultCategories.cards, DefaultCategories.loans)
        fixed.forEachIndexed { index, seed ->
            // Other (the last one) moves down to make room for Cards and Loans.
            val sortOrder = if (index == fixed.lastIndex) index + system.size else index
            db.execSQL(
                "INSERT INTO categories (id, name, iconKey, colorHex, isDefault, sortOrder) " +
                    "VALUES (?, ?, ?, ?, 1, ?)",
                arrayOf<Any>(seed.id, context.getString(seed.nameRes), seed.iconKey, seed.colorHex, sortOrder),
            )
        }
        system.forEachIndexed { index, seed ->
            db.execSQL(
                "INSERT INTO categories (name, iconKey, colorHex, isDefault, sortOrder, systemKey) VALUES (?, ?, ?, 1, ?, ?)",
                arrayOf<Any>(context.getString(seed.nameRes), seed.iconKey, seed.colorHex, fixed.lastIndex + index, seed.systemKey),
            )
        }
        MoneyDefaults.seed(db, context)
    }
}
