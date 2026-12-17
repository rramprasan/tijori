package com.docvault.feature.money.data

import android.content.Context
import androidx.room.withTransaction
import com.docvault.R
import com.docvault.core.database.AppDatabase
import com.docvault.core.datastore.SettingsRepository
import com.docvault.core.util.Money
import com.docvault.feature.cards.domain.CardBillDates
import com.docvault.feature.money.domain.BilledCard
import com.docvault.feature.money.domain.CardBill
import com.docvault.feature.money.domain.CardBillRepository
import com.docvault.feature.money.domain.CardBills
import com.docvault.feature.money.domain.CardMoney
import com.docvault.feature.money.domain.CardStatement
import com.docvault.feature.money.domain.MoneyCategory
import com.docvault.feature.money.domain.MoneyDue
import com.docvault.feature.money.domain.MoneyKind
import com.docvault.feature.money.domain.MoneyRepository
import com.docvault.feature.money.domain.MoneyTransaction
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CardBillRepositoryImpl @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val database: AppDatabase,
    private val cardBillDao: CardBillDao,
    private val categoryDao: MoneyCategoryDao,
    private val transactionDao: MoneyTransactionDao,
    private val moneyRepository: MoneyRepository,
    private val settingsRepository: SettingsRepository,
) : CardBillRepository {

    /** Everything the bills are worked out from. */
    private class Records(
        val cards: List<BilledCard>,
        val statements: List<CardStatement>,
        val payments: List<MoneyTransaction>,
        val currencyCode: String,
    ) {
        fun billsOf(card: BilledCard, today: LocalDate): List<CardBill> = CardBills.billsOf(card, statements, payments, today)
    }

    private fun observeRecords(): Flow<Records> = combine(
        cardBillDao.observeCards(),
        cardBillDao.observeStatements(),
        transactionDao.observeCardPayments(),
        settingsRepository.settings.map { it.defaultCurrency ?: Money.deviceCurrencyCode() }.distinctUntilChanged(),
    ) { cards, statements, payments, currency ->
        Records(cards.map { it.toDomain() }, statements.map { it.toDomain() }, payments.map { it.toDomain() }, currency)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observeCard(documentId: Long, today: LocalDate): Flow<CardMoney?> = observeRecords()
        .flatMapLatest { records ->
            val card = records.cards.firstOrNull { it.documentId == documentId } ?: return@flatMapLatest flowOf(null)
            val money = CardMoney(card, records.billsOf(card, today), records.currencyCode)
            val since = card.statementDay?.let { CardBills.lastStatementOn(today, it) } ?: return@flatMapLatest flowOf(money)
            transactionDao.observeCardSpending(documentId, records.currencyCode, after = since, until = today)
                .map { money.copy(unbilledMinor = it.coerceAtLeast(0), unbilledSince = since) }
        }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)

    override fun observeDues(today: LocalDate): Flow<List<MoneyDue>> =
        observeRecords().map { it.dues(today) }.flowOn(Dispatchers.Default)

    private fun Records.dues(today: LocalDate): List<MoneyDue> = CardBills.duesOf(cards, statements, payments, today, currencyCode)

    override suspend fun getBill(documentId: Long, statementDate: LocalDate, today: LocalDate): MoneyDue? =
        observeRecords().first().dues(today).firstOrNull { it.cardDocumentId == documentId && it.cardBill?.statementDate == statementDate }

    override suspend fun getBillDueOn(documentId: Long, due: LocalDate, today: LocalDate): CardBill? {
        val records = observeRecords().first()
        val card = records.cards.firstOrNull { it.documentId == documentId } ?: return null
        return CardBills.billDueOn(records.billsOf(card, today), due)
    }

    override suspend fun recordedSpending(documentId: Long, statementDate: LocalDate, currencyCode: String): Long {
        val statementDay = cardBillDao.observeCards().first().firstOrNull { it.documentId == documentId }?.statementDay
        val before = YearMonth.from(statementDate).minusMonths(1).let { month ->
            if (statementDay == null) statementDate.minusMonths(1) else CardBillDates.dueIn(month, statementDay)
        }
        return transactionDao.observeCardSpending(documentId, currencyCode, after = before, until = statementDate).first().coerceAtLeast(0)
    }

    override suspend fun saveStatement(documentId: Long, statementDate: LocalDate, dueDate: LocalDate, amountMinor: Long) =
        write(documentId, statementDate, dueDate, amountMinor, settled = false)

    override suspend fun settle(documentId: Long, statementDate: LocalDate, dueDate: LocalDate) =
        write(documentId, statementDate, dueDate, amountMinor = null, settled = true)

    /** @param amountMinor null keeps the amount, or makes it 0 for a new statement. */
    private suspend fun write(documentId: Long, statementDate: LocalDate, dueDate: LocalDate, amountMinor: Long?, settled: Boolean) {
        require(amountMinor == null || amountMinor >= 0) { "A statement's amount can't be below 0" }
        require(dueDate > statementDate) { "A bill is due after its statement" }
        val currency = settingsRepository.defaultCurrencyCode()
        database.withTransaction {
            val stored = cardBillDao.getStatement(documentId, statementDate)
            cardBillDao.upsertStatement(
                CardStatementEntity(
                    cardDocumentId = documentId,
                    statementDate = statementDate,
                    dueDate = dueDate,
                    amountMinor = amountMinor ?: stored?.amountMinor ?: 0,
                    currencyCode = stored?.currencyCode ?: currency,
                    isSettled = settled,
                    createdAt = stored?.createdAt ?: Instant.now(),
                ),
            )
        }
    }

    override suspend fun reopen(documentId: Long, statementDate: LocalDate) {
        database.withTransaction {
            val stored = cardBillDao.getStatement(documentId, statementDate) ?: return@withTransaction
            if (stored.amountMinor == 0L) {
                cardBillDao.deleteStatement(documentId, statementDate)
            } else {
                cardBillDao.upsertStatement(stored.copy(isSettled = false))
            }
        }
    }

    override suspend fun setPaymentIsSpending(documentId: Long, on: Boolean) {
        database.withTransaction {
            cardBillDao.insertBilling(CardBillingEntity(documentId, trackedFrom = LocalDate.now()))
            cardBillDao.setPaymentIsSpending(documentId, on)
        }
    }

    override suspend fun cardBillCategoryId(): Long = database.withTransaction {
        categoryDao.getBySystemKey(MoneyCategory.CARD_BILL_KEY)?.let { return@withTransaction it.id }
        val name = context.getString(R.string.money_category_card_bills)
        // One the user made with this name is meant for the same thing.
        categoryDao.getByName(MoneyKind.EXPENSE, name)?.takeIf { it.systemKey == null }?.let {
            categoryDao.update(it.copy(systemKey = MoneyCategory.CARD_BILL_KEY))
            return@withTransaction it.id
        }
        var free = name
        var n = 2
        while (categoryDao.isNameTaken(MoneyKind.EXPENSE, free)) free = "$name (${n++})"
        categoryDao.insert(
            MoneyCategoryEntity(
                kind = MoneyKind.EXPENSE,
                name = free,
                iconKey = CardBills.ICON_KEY,
                colorHex = CATEGORY_COLOR,
                sortOrder = categoryDao.maxSortOrder(MoneyKind.EXPENSE) + 1,
                systemKey = MoneyCategory.CARD_BILL_KEY,
            ),
        )
    }

    override suspend fun accountOf(documentId: Long): Long? = moneyRepository.accountForCard(documentId)

    override suspend fun lastPaidFrom(documentId: Long): Long? {
        val accountId = cardBillDao.observeCards().first().firstOrNull { it.documentId == documentId }?.accountId
        return transactionDao.observeCardPayments().first()
            .map { it.toDomain() }
            .filter { CardBills.isMarkedPayment(it, documentId) || (accountId != null && it.toAccountId == accountId) }
            .filter { it.accountId != null && it.accountId != accountId }
            .maxWithOrNull(compareBy({ it.date }, { it.id }))
            ?.accountId
    }

    override suspend fun startTracking(today: LocalDate) {
        cardBillDao.getUnfollowed().forEach { cardBillDao.insertBilling(CardBillingEntity(it, trackedFrom = today)) }
    }

    private companion object {
        const val CATEGORY_COLOR = "#546E7A"
    }
}
