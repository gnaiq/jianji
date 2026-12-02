package com.example.jianji.ui.components

import com.example.jianji.data.Category

internal const val QUICK_CATEGORY_LIMIT = 6

internal fun quickEntryCategories(categories: List<Category>, pins: List<Long>, frequency: List<Long>): List<Category> {
    val ordered = categories.filterNot { it.isSystem }.sortedWith(compareBy(Category::sortOrder, Category::id))
    if (ordered.size <= QUICK_CATEGORY_LIMIT && pins.isEmpty()) return ordered
    val byId = ordered.associateBy { it.id }
    val preferred = (pins + frequency).mapNotNull(byId::get)
    return (preferred + ordered.filterNot { it.isMajor } + ordered).distinctBy { it.id }.take(QUICK_CATEGORY_LIMIT)
}
