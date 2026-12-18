package com.docvault.feature.money.data

import androidx.room.withTransaction
import com.docvault.core.database.AppDatabase
import com.docvault.core.util.Money
import com.docvault.feature.money.domain.Budget
import com.docvault.feature.money.domain.BudgetRepository
import com.docvault.feature.money.domain.MoneyKind
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BudgetRepositoryImpl @Inject constructor(
    private val database: AppDatabase,
    private val budgetDao: BudgetDao,
    private val categoryDao: MoneyCategoryDao,
) : BudgetRepository {

    override fun observeBudgets(): Flow<List<Budget>> = budgetDao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override suspend fun getBudgets(): List<Budget> = budgetDao.getAllRows().map { it.toDomain() }

    override suspend fun setBudget(categoryId: Long, limitMinor: Long, currencyCode: String, notifiedOn: LocalDate?) {
        require(limitMinor > 0) { "A budget must be more than 0" }
        val currency = requireNotNull(Money.currencyOrNull(currencyCode)) { "Unknown currency $currencyCode" }.currencyCode
        database.withTransaction {
            val category = requireNotNull(categoryDao.getById(categoryId)) { "No category $categoryId" }
            require(category.kind == MoneyKind.EXPENSE) { "Only expense categories have budgets" }
            val stored = budgetDao.getByCategory(categoryId)
            budgetDao.upsert(
                BudgetEntity(
                    categoryId = categoryId,
                    limitMinor = limitMinor,
                    currencyCode = currency,
                    notifiedOn = notifiedOn,
                    createdAt = stored?.createdAt ?: Instant.now(),
                ),
            )
        }
    }

    override suspend fun removeBudget(categoryId: Long) = budgetDao.deleteByCategory(categoryId)

    override suspend fun markNotified(categoryIds: Collection<Long>, day: LocalDate) {
        if (categoryIds.isNotEmpty()) budgetDao.setNotifiedOn(categoryIds, day)
    }
}
