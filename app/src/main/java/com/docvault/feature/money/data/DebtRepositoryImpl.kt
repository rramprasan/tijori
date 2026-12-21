package com.docvault.feature.money.data

import com.docvault.core.util.Money
import com.docvault.feature.money.domain.Debt
import com.docvault.feature.money.domain.DebtRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DebtRepositoryImpl @Inject constructor(
    private val debtDao: DebtDao,
) : DebtRepository {

    override fun observeDebts(): Flow<List<Debt>> = debtDao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override suspend fun getDebts(): List<Debt> = debtDao.getAll().map { it.toDomain() }

    override suspend fun getDebt(id: Long): Debt? = debtDao.getById(id)?.toDomain()

    override suspend fun saveDebt(debt: Debt): Long {
        val name = debt.name.trim()
        require(name.isNotEmpty()) { "A debt needs a name" }
        require(debt.amountMinor > 0) { "A debt must be more than 0" }
        require(debt.repaidMinor in 0..debt.amountMinor) { "Repaid must be between 0 and the amount" }
        val currency = requireNotNull(Money.currencyOrNull(debt.currencyCode)) { "Unknown currency ${debt.currencyCode}" }.currencyCode
        val now = Instant.now()
        val entity = debt.copy(
            name = name,
            note = debt.note?.trim()?.takeIf { it.isNotEmpty() },
            currencyCode = currency,
            createdAt = if (debt.createdAt == Instant.EPOCH) now else debt.createdAt,
            updatedAt = now,
        ).toEntity()
        val id = debtDao.upsert(entity)
        // An update gives -1: the row keeps its id.
        return if (debt.id != 0L) debt.id else id
    }

    override suspend fun deleteDebt(id: Long) = debtDao.delete(id)

    override suspend fun markReminded(ids: Collection<Long>, day: LocalDate) {
        if (ids.isNotEmpty()) debtDao.setRemindedOn(ids, day)
    }
}
