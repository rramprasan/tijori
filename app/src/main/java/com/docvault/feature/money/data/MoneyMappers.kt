package com.docvault.feature.money.data

import com.docvault.feature.money.domain.BilledCard
import com.docvault.feature.money.domain.Budget
import com.docvault.feature.money.domain.CardStatement
import com.docvault.feature.money.domain.Commitment
import com.docvault.feature.money.domain.Debt
import com.docvault.feature.money.domain.Loan
import com.docvault.feature.money.domain.LoanEvent
import com.docvault.feature.money.domain.LoanRecord
import com.docvault.feature.money.domain.MoneyAccount
import com.docvault.feature.money.domain.MoneyCategory
import com.docvault.feature.money.domain.MoneyTransaction
import com.docvault.feature.money.domain.SkippedDue
import java.time.Instant

fun MoneyAccountEntity.toDomain(transactionCount: Int = 0) = MoneyAccount(
    id = id,
    name = name,
    type = type,
    cardDocumentId = cardDocumentId,
    sortOrder = sortOrder,
    isArchived = isArchived,
    createdAt = createdAt,
    transactionCount = transactionCount,
)

fun MoneyCategoryEntity.toDomain(transactionCount: Int = 0) = MoneyCategory(
    id = id,
    kind = kind,
    name = name,
    iconKey = iconKey,
    colorHex = colorHex,
    sortOrder = sortOrder,
    systemKey = systemKey,
    transactionCount = transactionCount,
)

fun MoneyTransactionEntity.toDomain() = MoneyTransaction(
    id = id,
    kind = kind,
    amountMinor = amountMinor,
    currencyCode = currencyCode,
    date = date,
    categoryId = categoryId,
    accountId = accountId,
    toAccountId = toAccountId,
    personId = personId,
    documentId = documentId,
    note = note,
    commitmentId = commitmentId,
    dueDate = dueDate,
    principalMinor = principalMinor,
    interestMinor = interestMinor,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun MoneyTransactionRow.toDomain() = transaction.toDomain().copy(
    categoryName = categoryName,
    categoryIconKey = categoryIconKey,
    categoryColorHex = categoryColorHex,
    accountName = accountName,
    toAccountName = toAccountName,
    personName = personName,
    documentTitle = documentTitle,
)

fun CommitmentEntity.toDomain() = Commitment(
    id = id,
    title = title,
    amountMinor = amountMinor,
    isVariable = isVariable,
    currencyCode = currencyCode,
    frequency = frequency,
    anchorDate = anchorDate,
    dueDay = dueDay,
    endDate = endDate,
    categoryId = categoryId,
    accountId = accountId,
    personId = personId,
    documentId = documentId,
    autoDebit = autoDebit,
    remindDaysBefore = remindDaysBefore,
    isActive = isActive,
    autoRecordedThrough = autoRecordedThrough,
    remindedOn = remindedOn,
    createdAt = createdAt,
)

fun CommitmentRow.toDomain() = commitment.toDomain().copy(
    categoryName = categoryName,
    categoryIconKey = categoryIconKey,
    categoryColorHex = categoryColorHex,
    accountName = accountName,
    personName = personName,
    documentTitle = documentTitle,
)

fun Commitment.toEntity() = CommitmentEntity(
    id = id,
    title = title,
    amountMinor = amountMinor,
    isVariable = isVariable,
    currencyCode = currencyCode,
    frequency = frequency,
    anchorDate = anchorDate,
    dueDay = dueDay,
    endDate = endDate,
    categoryId = categoryId,
    accountId = accountId,
    personId = personId,
    documentId = documentId,
    autoDebit = autoDebit,
    remindDaysBefore = remindDaysBefore,
    isActive = isActive,
    autoRecordedThrough = autoRecordedThrough,
    remindedOn = remindedOn,
    createdAt = createdAt,
)

fun CommitmentSkipEntity.toDomain() = SkippedDue(commitmentId, dueDate)

fun MoneyTransaction.toEntity(createdAt: Instant, updatedAt: Instant) = MoneyTransactionEntity(
    id = id,
    kind = kind,
    amountMinor = amountMinor,
    currencyCode = currencyCode,
    date = date,
    categoryId = categoryId,
    accountId = accountId,
    toAccountId = toAccountId,
    personId = personId,
    documentId = documentId,
    note = note,
    createdAt = createdAt,
    updatedAt = updatedAt,
    commitmentId = commitmentId,
    dueDate = dueDate,
    principalMinor = principalMinor,
    interestMinor = interestMinor,
)

fun LoanDetailsEntity.toDomain() = Loan(
    documentId = documentId,
    loanType = loanType,
    principalMinor = principalMinor,
    currencyCode = currencyCode,
    annualRateBps = annualRateBps,
    tenureMonths = tenureMonths,
    firstEmiDate = firstEmiDate,
    dueDay = dueDay,
    emiMinor = emiMinor,
    accountId = accountId,
    autoDebit = autoDebit,
    trackedFrom = trackedFrom,
    closedOn = closedOn,
    remindDaysBefore = remindDaysBefore,
    autoRecordedThrough = autoRecordedThrough,
    remindedOn = remindedOn,
)

fun LoanRow.toDomain(events: List<LoanEvent>) = LoanRecord(
    loan = loan.toDomain(),
    events = events,
    title = title,
    lender = lender,
    personId = personId,
    personName = personName,
    accountName = accountName,
    cardDocumentId = cardDocumentId,
    categoryId = categoryId,
    categoryName = categoryName,
    categoryIconKey = categoryIconKey,
    categoryColorHex = categoryColorHex,
)

fun Loan.toEntity() = LoanDetailsEntity(
    documentId = documentId,
    loanType = loanType,
    principalMinor = principalMinor,
    currencyCode = currencyCode,
    annualRateBps = annualRateBps,
    tenureMonths = tenureMonths,
    firstEmiDate = firstEmiDate,
    dueDay = dueDay,
    emiMinor = emiMinor,
    accountId = accountId,
    autoDebit = autoDebit,
    trackedFrom = trackedFrom,
    closedOn = closedOn,
    remindDaysBefore = remindDaysBefore,
    autoRecordedThrough = autoRecordedThrough,
    remindedOn = remindedOn,
)

fun BilledCardRow.toDomain() = BilledCard(
    documentId = documentId,
    title = title,
    statementDay = statementDay,
    dueDay = dueDay,
    accountId = accountId,
    personId = personId,
    personName = personName,
    trackedFrom = trackedFrom,
    paymentIsSpending = paymentIsSpending == true,
)

fun CardStatementEntity.toDomain() = CardStatement(
    cardDocumentId = cardDocumentId,
    date = statementDate,
    dueDate = dueDate,
    amountMinor = amountMinor,
    currencyCode = currencyCode,
    isSettled = isSettled,
    createdAt = createdAt,
)

fun LoanEventEntity.toDomain() = LoanEvent(
    id = id,
    loanDocumentId = loanDocumentId,
    date = date,
    kind = kind,
    amountMinor = amountMinor,
    newRateBps = newRateBps,
    mode = mode,
    newEmiMinor = newEmiMinor,
    createdAt = createdAt,
)

fun LoanEvent.toEntity() = LoanEventEntity(
    id = id,
    loanDocumentId = loanDocumentId,
    date = date,
    kind = kind,
    amountMinor = amountMinor,
    newRateBps = newRateBps,
    mode = mode,
    newEmiMinor = newEmiMinor,
    createdAt = createdAt,
)

fun BudgetRow.toDomain() = Budget(
    categoryId = budget.categoryId,
    limitMinor = budget.limitMinor,
    currencyCode = budget.currencyCode,
    notifiedOn = budget.notifiedOn,
    createdAt = budget.createdAt,
    categoryName = categoryName,
    categoryIconKey = categoryIconKey,
    categoryColorHex = categoryColorHex,
)

fun DebtEntity.toDomain() = Debt(
    id = id,
    direction = direction,
    name = name,
    amountMinor = amountMinor,
    repaidMinor = repaidMinor,
    currencyCode = currencyCode,
    date = date,
    remindOn = remindOn,
    remindedOn = remindedOn,
    note = note,
    settledOn = settledOn,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun Debt.toEntity() = DebtEntity(
    id = id,
    direction = direction,
    name = name,
    amountMinor = amountMinor,
    repaidMinor = repaidMinor,
    currencyCode = currencyCode,
    date = date,
    remindOn = remindOn,
    remindedOn = remindedOn,
    note = note,
    settledOn = settledOn,
    createdAt = createdAt,
    updatedAt = updatedAt,
)
