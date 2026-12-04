package com.example.jianji.ui.components

import com.example.jianji.data.Category
import com.example.jianji.data.CategoryType
import com.example.jianji.data.TransactionType

/** Keep existing selectable parent categories usable, including legacy flat lists. */
internal fun entryCategories(categories: List<Category>, type: TransactionType): List<Category> {
    if (type == TransactionType.TRANSFER) return emptyList()
    val categoryType = if (type == TransactionType.EXPENSE) CategoryType.EXPENSE else CategoryType.INCOME
    val valid = categories.filter { it.type == categoryType && !it.isSystem }
    return valid.sortedWith(compareBy<Category> { it.sortOrder }.thenBy { it.id })
}

internal fun defaultEntryCategory(categories: List<Category>, type: TransactionType, recentId: Long?): Category? {
    val valid = entryCategories(categories, type)
    return valid.find { it.id == recentId }
        ?: valid.find { type == TransactionType.EXPENSE && it.name == "餐饮" }
        ?: valid.firstOrNull { !it.isMajor }
        ?: valid.firstOrNull()
}
