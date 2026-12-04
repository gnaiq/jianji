package com.example.jianji.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.espresso.Espresso.closeSoftKeyboard
import com.example.jianji.data.*
import com.example.jianji.ui.components.AddTransactionDialog
import java.time.LocalDateTime
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DefaultEntryCategoryTest {
    @get:Rule val compose = createComposeRule()
    private val categories = listOf(
        Category(id = 1, name = "旅游", type = CategoryType.EXPENSE),
        Category(id = 2, name = "餐饮", type = CategoryType.EXPENSE),
        Category(id = 3, name = "交通", type = CategoryType.EXPENSE),
        Category(id = 4, name = "工资", type = CategoryType.INCOME)
    )
    private fun show(recent: Long? = null, editing: Transaction? = null, template: QuickTemplate? = null) {
        compose.setContent {
            MaterialTheme {
                AddTransactionDialog(categories = categories, editingTransaction = editing,
                    initialTemplate = template,
                    recentCategoryIds = recent?.let { mapOf(TransactionType.EXPENSE to it) }.orEmpty(),
                    topCategoryIds = mapOf(TransactionType.EXPENSE to listOf(1, 2, 3)),
                    onDismiss = {}, onConfirm = { _, _, _, _, _, _, _, _ -> })
            }
        }
    }
    @Test fun diningIsSelectedInsteadOfFirstSortedTravel() {
        show()
        compose.onNodeWithTag("entry-category-2").assertIsSelected()
    }
    @Test fun recentCategoryIsSelectedAndLeadsCommonGrid() {
        show(recent = 3)
        closeSoftKeyboard()
        compose.waitForIdle()
        val recent = compose.onNodeWithTag("entry-category-3").performScrollTo()
            .assertIsDisplayed().assertIsSelected().getUnclippedBoundsInRoot()
        val travel = compose.onNodeWithTag("entry-category-1").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue("Recent category must precede travel: recent=$recent, travel=$travel",
            recent.top < travel.top || recent.left < travel.left)
        compose.onNodeWithText("收入", substring = false).performScrollTo().performClick()
        compose.onNodeWithTag("entry-category-4").assertIsSelected()
    }
    @Test fun editingKeepsOriginalCategoryInsteadOfMemory() {
        show(recent = 3, editing = Transaction(id = 10, categoryId = 1,
            amountCents = 100, type = TransactionType.EXPENSE, date = LocalDateTime.now()))
        compose.onNodeWithTag("entry-category-1").assertIsSelected()
    }
    @Test fun templateKeepsItsOwnCategoryInsteadOfMemory() {
        show(recent = 3, template = QuickTemplate(id = 10, categoryId = 1,
            amountCents = 1200, type = TransactionType.EXPENSE, description = "旅行早餐"))
        compose.onNodeWithTag("entry-category-1").assertIsSelected()
        compose.onNodeWithTag("transaction-amount").assertTextContains("12.00")
    }
}
