package com.docvault.feature.money.data

import com.docvault.feature.money.domain.Commitment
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
)
