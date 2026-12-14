package com.docvault.feature.money.data

import android.content.Context
import androidx.annotation.StringRes
import androidx.sqlite.db.SupportSQLiteDatabase
import com.docvault.R
import com.docvault.feature.money.domain.AccountType
import com.docvault.feature.money.domain.MoneyCategory
import com.docvault.feature.money.domain.MoneyKind
import java.time.Instant

/** A money category seeded on new installs and by `MIGRATION_4_5` (section 17). */
data class DefaultMoneyCategory(
    val kind: MoneyKind,
    @param:StringRes val nameRes: Int,
    val iconKey: String,
    val colorHex: String,
    val systemKey: String? = null,
)

/**
 * Seeds for Money: expense and income categories, in display order, and the "Cash" label.
 * Names come from string resources in the language of the phone when they are seeded; they are
 * user data afterwards. Icon keys are mapped to icons in the UI.
 */
object MoneyDefaults {

    val categories: List<DefaultMoneyCategory> = listOf(
        DefaultMoneyCategory(MoneyKind.EXPENSE, R.string.money_category_groceries, "cart", "#43A047"),
        DefaultMoneyCategory(MoneyKind.EXPENSE, R.string.money_category_dining, "restaurant", "#F57C00"),
        DefaultMoneyCategory(MoneyKind.EXPENSE, R.string.money_category_rent, "home", "#00897B"),
        DefaultMoneyCategory(MoneyKind.EXPENSE, R.string.money_category_utilities, "bolt", "#F9A825"),
        DefaultMoneyCategory(MoneyKind.EXPENSE, R.string.money_category_transport, "car", "#6D4C41"),
        DefaultMoneyCategory(MoneyKind.EXPENSE, R.string.money_category_shopping, "bag", "#D81B60"),
        DefaultMoneyCategory(MoneyKind.EXPENSE, R.string.money_category_medical, "medical", "#E53935"),
        DefaultMoneyCategory(MoneyKind.EXPENSE, R.string.money_category_education, "school", "#3949AB"),
        DefaultMoneyCategory(MoneyKind.EXPENSE, R.string.money_category_insurance, "shield", "#1E88E5", MoneyCategory.INSURANCE_KEY),
        DefaultMoneyCategory(MoneyKind.EXPENSE, R.string.money_category_emi, "bank", "#5E35B1", MoneyCategory.EMI_KEY),
        DefaultMoneyCategory(MoneyKind.EXPENSE, R.string.money_category_subscriptions, "repeat", "#8E24AA"),
        DefaultMoneyCategory(MoneyKind.EXPENSE, R.string.money_category_travel, "flight", "#00ACC1"),
        DefaultMoneyCategory(MoneyKind.EXPENSE, R.string.money_category_gifts, "gift", "#C2185B"),
        DefaultMoneyCategory(MoneyKind.EXPENSE, R.string.money_category_other, "more", "#757575"),
        DefaultMoneyCategory(MoneyKind.INCOME, R.string.money_category_salary, "wallet", "#2E7D32"),
        DefaultMoneyCategory(MoneyKind.INCOME, R.string.money_category_business, "store", "#00838F"),
        DefaultMoneyCategory(MoneyKind.INCOME, R.string.money_category_interest, "percent", "#1565C0"),
        DefaultMoneyCategory(MoneyKind.INCOME, R.string.money_category_rent_received, "home", "#00897B"),
        DefaultMoneyCategory(MoneyKind.INCOME, R.string.money_category_refund, "undo", "#6A1B9A"),
        DefaultMoneyCategory(MoneyKind.INCOME, R.string.money_category_gift_received, "gift", "#C2185B"),
        DefaultMoneyCategory(MoneyKind.INCOME, R.string.money_category_other, "more", "#757575"),
    )

    @StringRes val cashNameRes: Int = R.string.money_account_cash

    /** The seeded categories as rows, sortOrder 0, 1, 2 ... within each kind. */
    fun categoryEntities(context: Context): List<MoneyCategoryEntity> =
        categories.groupBy { it.kind }.flatMap { (_, seeds) ->
            seeds.mapIndexed { index, seed ->
                MoneyCategoryEntity(
                    kind = seed.kind,
                    name = context.getString(seed.nameRes),
                    iconKey = seed.iconKey,
                    colorHex = seed.colorHex,
                    sortOrder = index,
                    systemKey = seed.systemKey,
                )
            }
        }

    fun cashAccount(context: Context, now: Instant = Instant.now()) =
        MoneyAccountEntity(name = context.getString(cashNameRes), type = AccountType.CASH, sortOrder = 0, createdAt = now)

    /**
     * Inserts the seeds with plain SQL (Room's create callback and the 4 → 5 migration run before
     * any DAO can be used). Enum columns hold the enum's name, as the type converters write them.
     */
    fun seed(db: SupportSQLiteDatabase, context: Context, now: Instant = Instant.now()) {
        for (category in categoryEntities(context)) {
            db.execSQL(
                "INSERT INTO money_categories (kind, name, iconKey, colorHex, sortOrder, systemKey) VALUES (?, ?, ?, ?, ?, ?)",
                arrayOf<Any?>(category.kind.name, category.name, category.iconKey, category.colorHex, category.sortOrder, category.systemKey),
            )
        }
        val cash = cashAccount(context, now)
        db.execSQL(
            "INSERT INTO money_accounts (name, type, cardDocumentId, sortOrder, isArchived, createdAt) VALUES (?, ?, NULL, 0, 0, ?)",
            arrayOf<Any>(cash.name, cash.type.name, cash.createdAt.toEpochMilli()),
        )
    }
}
