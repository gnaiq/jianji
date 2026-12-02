package com.example.jianji.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.jianji.data.Account
import com.example.jianji.data.Category
import com.example.jianji.data.CategoryType
import com.example.jianji.data.QuickTemplate
import com.example.jianji.data.Transaction
import com.example.jianji.data.TransactionType
import com.example.jianji.ui.components.AddTransactionDialog
import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class QuickEntryTest {
    @get:Rule val compose = createComposeRule()

    private val categories = listOf(
        Category(id = 1, name = "餐饮", type = CategoryType.EXPENSE),
        Category(id = 2, name = "转账", type = CategoryType.EXPENSE, isSystem = true)
    )
    private val accounts = listOf(
        Account(id = 1, name = "微信", isDefault = true),
        Account(id = 2, name = "银行卡")
    )

    @Test
    fun newEntryFocusesAmountAndExplainsMissingTransferAccount() {
        var submissions = 0
        compose.setContent {
            MaterialTheme {
                AddTransactionDialog(categories = categories, accounts = accounts, onDismiss = {},
                    onConfirm = { _, _, _, _, _, _, _, _ -> submissions++ })
            }
        }
        val amount = compose.onNodeWithTag("transaction-amount")
        amount.assertIsFocused()
        compose.onNodeWithText("保存").performClick()
        compose.onNodeWithText("请输入金额").assertIsDisplayed()
        amount.performTextInput("300")
        compose.onNodeWithText("转账").performClick()
        compose.onNodeWithText("保存").performClick()
        compose.onNodeWithText("请选择转出账户").performScrollTo().assertIsDisplayed()
        compose.runOnIdle { assertEquals(0, submissions) }
    }

    @Test
    fun failedWriteRetainsAmountForRetry() {
        val error = mutableStateOf<String?>(null)
        val amounts = mutableListOf<Long>()
        compose.setContent {
            MaterialTheme {
                AddTransactionDialog(categories = categories, accounts = accounts, saveError = error.value,
                    onDismiss = {}, onConfirm = { _, cents, _, _, _, _, _, _ ->
                        amounts.add(cents)
                        error.value = if (amounts.size == 1) "保存失败，请重试" else null
                    })
            }
        }
        val amount = compose.onNodeWithTag("transaction-amount")
        amount.performTextInput("18.50")
        compose.onNodeWithText("保存").performClick()
        compose.onNodeWithText("保存失败，请重试").assertIsDisplayed()
        amount.assertTextContains("18.50")
        compose.onNodeWithText("保存").performClick()
        compose.runOnIdle { assertEquals(listOf(1850L, 1850L), amounts) }
    }

    @Test
    fun templateAndCalendarDateArePrefilledAndTypeChangesPreserveThem() {
        val date = LocalDate.now().minusDays(3)
        val template = QuickTemplate(categoryId = 1, amountCents = 1850,
            type = TransactionType.EXPENSE, description = "模板午餐", accountId = 1)
        val saved = mutableListOf<Pair<Long, LocalDate>>()
        compose.setContent {
            MaterialTheme {
                AddTransactionDialog(categories = categories, accounts = accounts,
                    initialDate = date, initialTemplate = template, onDismiss = {},
                    onConfirm = { _, cents, _, _, recordedAt, _, _, _ -> saved.add(cents to recordedAt.toLocalDate()) })
            }
        }
        compose.onNodeWithTag("transaction-amount").assertTextContains("18.50")
        compose.onNodeWithText("转账").performClick()
        compose.onNodeWithTag("transaction-amount").assertTextContains("18.50")
        compose.onNodeWithText("支出").performClick()
        compose.onNodeWithTag("entry-date-time").assertTextContains(date.toString(), substring = true).assertIsDisplayed()
        compose.onNodeWithText("保存").performClick()
        compose.runOnIdle { assertEquals(listOf(1850L to date), saved) }
    }

    @Test
    fun editsTimeDirectlyAndSavesTheExactValue() {
        val date = LocalDate.now().minusDays(2)
        var savedAt: LocalDateTime? = null
        compose.setContent {
            MaterialTheme {
                AddTransactionDialog(categories = categories, accounts = accounts, initialDate = date,
                    onDismiss = {}, onConfirm = { _, _, _, _, time, _, _, _ -> savedAt = time })
            }
        }

        compose.onNodeWithTag("transaction-amount").performTextInput("18.50")
        val dateButton = compose.onNodeWithTag("entry-date-time")
        dateButton.performClick()
        compose.onNodeWithTag("entry-time-input").performTextReplacement("14:35")
        compose.onNodeWithText("应用日期和时间").performClick()
        dateButton.assertTextContains("$date 14:35", substring = true)
        compose.onNodeWithText("保存").performClick()
        compose.runOnIdle { assertEquals(date.atTime(14, 35), savedAt) }
    }

    @Test
    fun existingEntryShowsOriginalAmountWithoutAutofocus() {
        val original = Transaction(
            id = 7, categoryId = 1, amountCents = 1850,
            type = TransactionType.EXPENSE, date = LocalDateTime.now(), accountId = 1
        )
        compose.setContent {
            MaterialTheme {
                AddTransactionDialog(categories = categories, accounts = accounts, editingTransaction = original,
                    onDismiss = {}, onConfirm = { _, _, _, _, _, _, _, _ -> })
            }
        }
        compose.onNodeWithTag("transaction-amount").assertIsNotFocused().assertTextContains("18.50")
        compose.onNodeWithTag("entry-date-time").assertTextContains("今天", substring = true).assertIsDisplayed()
    }
}
