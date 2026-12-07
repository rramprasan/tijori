package com.docvault.feature.categories.data

import com.docvault.feature.categories.domain.Category
import com.docvault.feature.categories.domain.CategoryNameTakenException
import com.docvault.feature.categories.domain.CategoryRepository
import com.docvault.feature.categories.domain.DefaultCategoryDeletionException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CategoryRepositoryImpl @Inject constructor(
    private val categoryDao: CategoryDao,
) : CategoryRepository {

    override fun observeAll(): Flow<List<Category>> =
        categoryDao.observeAllWithCounts().map { rows -> rows.map(CategoryWithCount::toDomain) }

    override suspend fun getById(id: Long): Category? = categoryDao.getById(id)?.toDomain()

    override suspend fun add(name: String, iconKey: String, colorHex: String): Long {
        val cleanName = name.trim()
        require(cleanName.isNotEmpty()) { "Category name must not be blank" }
        if (categoryDao.isNameTaken(cleanName)) throw CategoryNameTakenException(cleanName)
        return categoryDao.insert(
            CategoryEntity(
                name = cleanName,
                iconKey = iconKey,
                colorHex = colorHex,
                isDefault = false,
                sortOrder = categoryDao.maxSortOrder() + 1,
            ),
        )
    }

    override suspend fun update(category: Category) {
        val cleanName = category.name.trim()
        require(cleanName.isNotEmpty()) { "Category name must not be blank" }
        if (categoryDao.isNameTaken(cleanName, excludeId = category.id)) {
            throw CategoryNameTakenException(cleanName)
        }
        // isDefault and systemKey are not editable: keep whatever the database says.
        val stored = categoryDao.getById(category.id) ?: return
        categoryDao.update(
            category.copy(name = cleanName, isDefault = stored.isDefault, systemKey = stored.systemKey).toEntity(),
        )
    }

    override suspend fun delete(category: Category) {
        val stored = categoryDao.getById(category.id) ?: return
        if (stored.isDefault) throw DefaultCategoryDeletionException(stored.name)
        // Documents in this category move to "Other" via ON DELETE SET DEFAULT.
        categoryDao.delete(stored)
    }

    override suspend fun reorder(orderedIds: List<Long>) {
        categoryDao.reorder(orderedIds)
    }
}
