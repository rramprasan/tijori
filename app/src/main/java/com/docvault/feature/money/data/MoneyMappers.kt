package com.docvault.feature.money.data

import com.docvault.feature.money.domain.MoneyAccount
import com.docvault.feature.money.domain.MoneyCategory
import com.docvault.feature.money.domain.MoneyTransaction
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
)
