package com.example.jianji.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.jianji.data.Category
import com.example.jianji.data.CategoryType
import com.example.jianji.ui.components.EntryCard
import com.example.jianji.ui.components.EntryCategoryGrid
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class QuickEntryLayoutTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun sixCategoryTilesFitNarrowDarkLayoutAtLargeFontScale() {
        val categories = (1L..6L).map { id ->
            Category(id = id, name = if (id == 2L) "日常生活与家庭采购" else "分类 $id", type = CategoryType.EXPENSE)
        }
        compose.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale = 1.45f)) {
                MaterialTheme(colorScheme = darkColorScheme()) {
                    Box(Modifier.requiredWidth(320.dp)) {
                        EntryCard {
                            EntryCategoryGrid(categories, selectedId = 2L, enabled = true, onSelect = {})
                        }
                    }
                }
            }
        }

        val grid = compose.onNodeWithTag("entry-category-grid").getUnclippedBoundsInRoot()
        val tiles = categories.map { category ->
            val tile = compose.onNodeWithTag("entry-category-${category.id}")
            tile.assertIsDisplayed().assertTextContains(category.name)
            tile.getUnclippedBoundsInRoot()
        }
        compose.onNodeWithTag("entry-category-2").assertIsSelected()
        assertTrue(tiles.all { it.left >= grid.left && it.right <= grid.right && it.right - it.left >= 48.dp && it.bottom - it.top >= 48.dp })
        assertTrue(tiles[1].right < tiles[3].right || tiles[1].bottom < tiles[3].top)
        assertTrue(tiles[0].right < tiles[1].left)
    }
}
