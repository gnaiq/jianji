package com.example.jianji.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.jianji.ui.components.HomeOverviewCard
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HomeOverviewLayoutTest {
    @get:Rule val compose = createComposeRule()

    @Test fun compactNormalLayoutAndWholeCardBudgetAction() {
        var clicks = 0
        compose.setContent {
            MaterialTheme {
                Box(Modifier.width(320.dp).testTag("overview")) {
                    HomeOverviewCard(LocalDate.of(2026, 12, 4), 2384.50, 8500.0, 8650, 5000.0) { clicks++ }
                }
            }
        }
        val card = compose.onNodeWithTag("overview").getUnclippedBoundsInRoot()
        val height = card.bottom - card.top
        assertTrue("Normal card should be compact: $height", height <= 125.dp)
        compose.onNodeWithContentDescription("今日支出 ¥86.50", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("预算已用 48%", useUnmergedTree = true).performClick()
        compose.runOnIdle { assertEquals(1, clicks) }
    }

    @Test fun largeFontsAndNegativeBalanceRemainReadableInDarkMode() {
        compose.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, 2f)) {
                MaterialTheme(colorScheme = darkColorScheme()) {
                    Box(Modifier.width(320.dp)) {
                        HomeOverviewCard(LocalDate.of(2026, 12, 4), 99999999.99, 0.0, 9999999999L, 5000.0) {}
                    }
                }
            }
        }
        compose.onNodeWithText("净收入", useUnmergedTree = true).assertIsDisplayed()
        val amount = compose.onNodeWithText("−¥99,999,999.99", useUnmergedTree = true).assertIsDisplayed()
        val layouts = mutableListOf<TextLayoutResult>()
        amount.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertFalse("Large negative amount must not be clipped: size=${layouts.single().size}, " +
            "width=${layouts.single().didOverflowWidth}, height=${layouts.single().didOverflowHeight}, " +
            "paragraphWidth=${layouts.single().multiParagraph.width}, constraints=${layouts.single().layoutInput.constraints}",
            layouts.single().hasVisualOverflow)
        val budget = compose.onNodeWithText("已超支 ¥99,994,999.99", useUnmergedTree = true).assertIsDisplayed()
        val budgetLayouts = mutableListOf<TextLayoutResult>()
        budget.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(budgetLayouts) }
        assertFalse("Large budget amounts must not be clipped", budgetLayouts.single().hasVisualOverflow)
    }
}
