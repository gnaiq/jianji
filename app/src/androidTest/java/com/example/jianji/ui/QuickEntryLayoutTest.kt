package com.example.jianji.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.jianji.data.Category
import com.example.jianji.data.CategoryType
import com.example.jianji.data.Tag
import com.example.jianji.ui.components.EntryCard
import com.example.jianji.ui.components.EntryCategoryGrid
import com.example.jianji.ui.components.EntryQuickTags
import org.junit.Assert.assertEquals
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

    @Test
    fun normalPhoneWidthsFitSixCategoriesAndOneLineOfTags() {
        val width = mutableIntStateOf(320)
        val categories = listOf("餐饮", "公用交通", "购物", "租房", "日用品", "娱乐").mapIndexed { index, name ->
            Category(id = index.toLong() + 1, name = name, type = CategoryType.EXPENSE, icon = "")
        }
        val tags = listOf(Tag(id = 1, name = "家庭共同采购"), Tag(id = 2, name = "报销"), Tag(id = 3, name = "差旅"))
        compose.setContent {
            val density = LocalDensity.current.density * 320f / width.intValue
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale = 1f)) {
                MaterialTheme {
                    Column(Modifier.requiredWidth(width.intValue.dp).padding(horizontal = 16.dp)) {
                        EntryCard { EntryCategoryGrid(categories, selectedId = 2, enabled = true, onSelect = {}) }
                        EntryCard { EntryQuickTags(tags, setOf(1, 3), true, onToggleTag = {}, onAddTag = {}) }
                    }
                }
            }
        }

        for (widthDp in listOf(320, 360, 390, 430)) {
            compose.runOnIdle { width.intValue = widthDp }
            val tiles = categories.map { category ->
                compose.onNodeWithTag("entry-category-${category.id}")
                    .assertIsDisplayed().assertTextContains(category.name).getUnclippedBoundsInRoot()
            }
            assertEquals(2, tiles.map { it.top }.distinct().size)
            assertEquals(3, tiles.count { it.top == tiles.first().top })
            val row = compose.onNodeWithTag("entry-tags-row").getUnclippedBoundsInRoot()
            val label = compose.onNodeWithText("标签").getUnclippedBoundsInRoot()
            val quick = compose.onNodeWithTag("entry-tag-1").assertIsOn().assertTextContains("家庭共同采购")
                .getUnclippedBoundsInRoot()
            val second = compose.onNodeWithTag("entry-tag-2").getUnclippedBoundsInRoot()
            val more = compose.onNodeWithTag("entry-more-tags").assertTextContains("更多 +1")
                .getUnclippedBoundsInRoot()
            assertTrue(quick.top == second.top && quick.top == more.top)
            assertTrue(label.left >= row.left && label.right <= quick.left)
            assertTrue(quick.right <= second.left && second.right <= more.left && more.right <= row.right)
            if (widthDp == 320) {
                assertTrue((listOf(quick, second, more) + tiles).all {
                    it.right - it.left >= 47.5.dp && it.bottom - it.top >= 47.5.dp
                })
            }
        }
    }

    @Test
    fun largeDarkTagLayoutKeepsAddAndLongTagActionsReachable() {
        val tags = mutableStateOf(emptyList<Tag>())
        var addRequests = 0
        compose.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale = 1.45f)) {
                MaterialTheme(colorScheme = darkColorScheme()) {
                    Box(Modifier.requiredWidth(320.dp).padding(horizontal = 16.dp)) {
                        EntryCard { EntryQuickTags(tags.value, emptySet(), true, onToggleTag = {}, onAddTag = { addRequests++ }) }
                    }
                }
            }
        }

        val add = compose.onNodeWithTag("entry-add-tag")
        add.assertIsDisplayed().performClick()
        compose.onNodeWithTag("entry-more-tags").assertDoesNotExist()
        compose.runOnIdle {
            assertEquals(1, addRequests)
            tags.value = listOf(Tag(id = 1, name = "家庭与共同生活日常采购"))
        }
        compose.onNodeWithTag("entry-tag-1").assertTextContains("家庭与共同生活日常采购").assertIsDisplayed()
        compose.onNodeWithTag("entry-more-tags").assertDoesNotExist()
        compose.runOnIdle { tags.value = tags.value + Tag(id = 2, name = "报销") }
        compose.onNodeWithTag("entry-tag-2").assertIsDisplayed()
        add.assertIsDisplayed()
        compose.onNodeWithTag("entry-more-tags").assertDoesNotExist()
    }
}
