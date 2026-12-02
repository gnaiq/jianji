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
}
