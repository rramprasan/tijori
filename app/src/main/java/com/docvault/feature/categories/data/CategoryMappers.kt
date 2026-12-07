package com.docvault.feature.categories.data

import com.docvault.feature.categories.domain.Category

fun CategoryEntity.toDomain(documentCount: Int = 0): Category = Category(
    id = id,
    name = name,
    iconKey = iconKey,
    colorHex = colorHex,
    isDefault = isDefault,
    sortOrder = sortOrder,
    documentCount = documentCount,
    systemKey = systemKey,
)

fun CategoryWithCount.toDomain(): Category = category.toDomain(documentCount)

fun Category.toEntity(): CategoryEntity = CategoryEntity(
    id = id,
    name = name,
    iconKey = iconKey,
    colorHex = colorHex,
    isDefault = isDefault,
    sortOrder = sortOrder,
    systemKey = systemKey,
)
