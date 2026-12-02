package com.example.jianji.ui.components

import com.example.jianji.data.Category
import com.example.jianji.data.CategoryType
import java.time.LocalDateTime
import org.junit.Assert.*
import org.junit.Test

class QuickEntryBehaviorTest {
    @Test
    fun dateChangesPreserveOriginalClockAndTimeChangesUseMinutePrecision() {
        val original = LocalDateTime.parse("2026-12-12T09:35:42")
        assertEquals(LocalDateTime.parse("2026-12-11T09:35:42"),
            parseEntryDateTime("2026-12-11", "09:35", original))
        assertEquals(LocalDateTime.parse("2026-12-12T14:05"),
            parseEntryDateTime("2026-12-12", "14:05", original))
        assertNull(parseEntryDateTime("2026-02-29", "09:35", original))
        assertNull(parseEntryDateTime("2026-12-12", "24:01", original))
        assertNull(parseEntryDateTime("2026-12-12", "09:70", original))
    }

    @Test
    fun pinnedCategoriesLeadAndFrequencyFillsWithoutDuplicates() {
        val categories = (1L..9).map {
            Category(id = it, name = "分类 $it", parentId = if (it == 1L) 0L else 1L,
                sortOrder = it.toInt(), type = CategoryType.EXPENSE, isSystem = it == 9L)
        }
        assertEquals(listOf(8L, 3L, 7L, 2L, 4L, 5L), quickEntryCategories(
            categories, listOf(8, 3, 99), listOf(3, 7, 9)
        ).map(Category::id))
        assertEquals(listOf(1L, 2L, 3L), quickEntryCategories(categories.take(3), emptyList(), listOf(2))
            .map(Category::id))
    }

    @Test
    fun gridStaysAtSixWithoutReorderingPinnedAndFrequentResults() {
        val categories = (1L..7).map { Category(id = it, name = "分类 $it", type = CategoryType.EXPENSE) }
        val top = quickEntryCategories(categories, listOf(2), listOf(3))
        assertEquals(top, visibleEntryCategories(top, top.last()))
        assertEquals(listOf(7L, 2L, 3L, 1L, 4L, 5L),
            visibleEntryCategories(top, categories.last()).map(Category::id))
    }

    @Test
    fun horizontalCategoryTilesKeepThreeColumnsAtNormalPhoneWidths() {
        for (phoneWidth in listOf(320, 360, 390, 430)) {
            // The form and the category card reserve a total of 56 dp horizontally.
            assertEquals(3, entryCategoryColumns(phoneWidth - 56f, 1f))
        }
        assertEquals(2, entryCategoryColumns(264f, 1.45f))
        assertEquals(1, entryCategoryColumns(264f, 2f))
    }

    @Test
    fun calculatorKeysRespectSeparatorsAndSubmitUsingExistingCentRules() {
        val expression = listOf("7", "+", "8", "×", "2").fold("", ::applyEntryCalculatorKey)
        val engine = com.example.jianji.core.common.MoneyExpression
        assertEquals(2300L, engine.evaluate(expression)?.let(engine::toCents))
        assertEquals("1.2", applyEntryCalculatorKey("1.2", "."))
        assertEquals("7+0.", applyEntryCalculatorKey("7+", "."))
        assertEquals("7+", applyEntryCalculatorKey("7+", "×"))
        assertEquals("7+8×", applyEntryCalculatorKey(expression, "⌫"))
        assertEquals("", applyEntryCalculatorKey(expression, "C"))
        assertNull(engine.evaluate("1÷0"))
    }
}
