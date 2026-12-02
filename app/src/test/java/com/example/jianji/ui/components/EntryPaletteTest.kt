package com.example.jianji.ui.components

import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertTrue
import org.junit.Test

class EntryPaletteTest {
    @Test
    fun badgesKeepReadableForegroundsInBothThemes() {
        for (dark in listOf(false, true)) {
            EntryTone.entries.forEach { tone ->
                val (background, foreground) = tone.palette(dark)
                val first = background.luminance()
                val second = foreground.luminance()
                val contrast = (maxOf(first, second) + .05f) / (minOf(first, second) + .05f)
                assertTrue("$tone dark=$dark contrast=$contrast", contrast >= 4.5f)
            }
        }
    }

    @Test
    fun builtInsHaveDistinctShapesAndAnEditedIconSurvives() {
        val configured = com.example.jianji.data.defaultCategoryTree().flatMap { listOf(it) + it.subs }
        val samples = listOf("餐饮", "公用交通", "购物", "租房", "日用品").map { name ->
            val preset = configured.first { it.name == name }
            com.example.jianji.data.Category(name = name, type = preset.type, icon = preset.icon, isDefault = true)
        }
        assertTrue(samples.map { resolveEntryCategoryIcon(it).glyph }.toSet().size == samples.size)
        val edited = samples.first().copy(icon = "🍵")
        assertTrue(resolveEntryCategoryIcon(edited).customIcon == "🍵")
        assertTrue(resolveEntryCategoryIcon(samples.first().copy(isDefault = false)).customIcon == samples.first().icon)
        assertTrue(resolveEntryCategoryIcon(edited.copy(icon = "")).glyph == EntryGlyph.Folder)
    }
}
