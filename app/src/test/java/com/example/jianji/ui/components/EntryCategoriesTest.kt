package com.example.jianji.ui.components

import com.example.jianji.data.Category
import com.example.jianji.data.CategoryType
import com.example.jianji.data.TransactionType
import org.junit.Assert.*
import org.junit.Test

class EntryCategoriesTest {
    private val travel = Category(id = 1, name = "旅游", type = CategoryType.EXPENSE)
    private val food = Category(id = 2, name = "餐饮", type = CategoryType.EXPENSE)
    private val transit = Category(id = 3, name = "交通", type = CategoryType.EXPENSE)
    private val salary = Category(id = 4, name = "工资", type = CategoryType.INCOME)
    private val system = Category(id = 5, name = "转账", type = CategoryType.EXPENSE, isSystem = true)
    private val all = listOf(travel, food, transit, salary, system)

    @Test fun noHistoryDefaultsToFoodRegardlessOfSortOrder() {
        assertEquals(food, defaultEntryCategory(all, TransactionType.EXPENSE, null))
    }
    @Test fun latestSameTypeWinsAndInvalidReferencesFallBack() {
        assertEquals(transit, defaultEntryCategory(all, TransactionType.EXPENSE, transit.id))
        for (id in listOf(99L, salary.id, system.id)) {
            assertEquals(food, defaultEntryCategory(all, TransactionType.EXPENSE, id))
        }
        assertEquals(salary, defaultEntryCategory(all, TransactionType.INCOME, food.id))
        assertNull(defaultEntryCategory(all, TransactionType.TRANSFER, food.id))
    }
    @Test fun missingFoodFallsBackToAValidCategoryAndEmptyListsRemainEmpty() {
        assertEquals(travel, defaultEntryCategory(all - food, TransactionType.EXPENSE, 99))
        assertNull(defaultEntryCategory(listOf(system), TransactionType.EXPENSE, system.id))
        assertNull(defaultEntryCategory(emptyList(), TransactionType.INCOME, null))
    }
    @Test fun hierarchicalListsPreferLeavesButLegacyFlatListsWork() {
        val leaf = food.copy(id = 6, name = "午餐", parentId = travel.id)
        assertEquals(travel, defaultEntryCategory(all + leaf, TransactionType.EXPENSE, travel.id))
        assertEquals(leaf, defaultEntryCategory((all - food) + leaf, TransactionType.EXPENSE, null))
        assertEquals(food, defaultEntryCategory(all, TransactionType.EXPENSE, null))
    }
    @Test fun defaultLeadsWithoutLosingPinsOrRepeatingCategories() {
        val order = quickEntryCategories(all.filter { it.type == CategoryType.EXPENSE },
            listOf(food.id, transit.id), listOf(food.id, travel.id))
        assertEquals(listOf(food.id, transit.id, travel.id), order.map { it.id })
    }
}
