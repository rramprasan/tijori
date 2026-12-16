package com.docvault.feature.categories.data

import android.content.Context
import androidx.room.withTransaction
import com.docvault.core.database.AppDatabase
import com.docvault.core.datastore.SettingsRepository
import com.docvault.feature.categories.domain.Category
import com.docvault.feature.categories.domain.CategoryNameTakenException
import com.docvault.feature.categories.domain.CategoryRepository
import com.docvault.feature.categories.domain.DefaultCategoryDeletionException
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CategoryRepositoryImpl @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val database: AppDatabase,
    private val categoryDao: CategoryDao,
    private val settingsRepository: SettingsRepository,
) : CategoryRepository {

    private val moneyEnabled: Flow<Boolean> = settingsRepository.settings.map { it.moneyEnabled }.distinctUntilChanged()

    override fun observeAll(): Flow<List<Category>> = combine(categoryDao.observeAllWithCounts(), moneyEnabled) { rows, moneyOn ->
        rows.map(CategoryWithCount::toDomain).filterNot { !moneyOn && it.isLoans && it.isDefault && it.documentCount == 0 }
    }

    override suspend fun getById(id: Long): Category? = categoryDao.getById(id)?.toDomain()

    override suspend fun add(name: String, iconKey: String, colorHex: String): Long {
        val cleanName = name.trim()
        require(cleanName.isNotEmpty()) { "Category name must not be blank" }
        return database.withTransaction {
            val sortOrder = categoryDao.maxSortOrder() + 1
            val holder = categoryDao.getByName(cleanName)
            if (holder != null) {
                if (!isHidden(holder)) throw CategoryNameTakenException(cleanName)
                // The user can't see the app's own Loans category, so it becomes theirs.
                categoryDao.update(
                    holder.copy(name = cleanName, iconKey = iconKey, colorHex = colorHex, isDefault = false, sortOrder = sortOrder),
                )
                return@withTransaction holder.id
            }
            categoryDao.insert(
                CategoryEntity(name = cleanName, iconKey = iconKey, colorHex = colorHex, isDefault = false, sortOrder = sortOrder),
            )
        }
    }

    override suspend fun update(category: Category) {
        val cleanName = category.name.trim()
        require(cleanName.isNotEmpty()) { "Category name must not be blank" }
        database.withTransaction {
            // isDefault and systemKey are not editable: keep whatever the database says.
            val stored = categoryDao.getById(category.id) ?: return@withTransaction
            var systemKey = stored.systemKey
            val holder = categoryDao.getByName(cleanName)?.takeIf { it.id != stored.id }
            if (holder != null) {
                if (!isHidden(holder)) throw CategoryNameTakenException(cleanName)
                if (stored.isDefault || stored.systemKey != null) {
                    categoryDao.update(holder.copy(name = freeName(holder.name)))
                } else {
                    // As in [add]: the user's own category is the Loans category from now on.
                    categoryDao.delete(holder)
                    systemKey = holder.systemKey
                }
            }
            categoryDao.update(
                category.copy(name = cleanName, isDefault = stored.isDefault, systemKey = systemKey).toEntity(),
            )
        }
    }

    override suspend fun delete(category: Category) {
        database.withTransaction {
            val stored = categoryDao.getById(category.id) ?: return@withTransaction
            if (stored.isDefault || categoryDao.hasLoans(stored.id)) throw DefaultCategoryDeletionException(stored.name)
            // Documents in this category move to "Other" via ON DELETE SET DEFAULT.
            categoryDao.delete(stored)
            // There is always a Loans category: without the user's own, the app's hidden one.
            if (stored.systemKey == Category.LOANS_KEY) {
                val seed = DefaultCategories.loans
                categoryDao.insert(seed.toEntity(freeName(context.getString(seed.nameRes)), stored.sortOrder))
            }
        }
    }

    override suspend fun reorder(orderedIds: List<Long>) {
        categoryDao.reorder(orderedIds)
    }

    /** The app's own Loans category without documents while Money is off, which [observeAll] leaves out. */
    private suspend fun isHidden(category: CategoryEntity): Boolean =
        category.systemKey == Category.LOANS_KEY && category.isDefault && !moneyEnabled.first() && !categoryDao.hasDocuments(category.id)

    /** [name], or "name (2)", "name (3)" ... if it is taken. */
    private suspend fun freeName(name: String): String {
        val base = name.trim()
        if (!categoryDao.isNameTaken(base)) return base
        var n = 2
        while (categoryDao.isNameTaken("$base ($n)")) n++
        return "$base ($n)"
    }
}
