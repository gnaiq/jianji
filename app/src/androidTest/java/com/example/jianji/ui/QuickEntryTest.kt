package com.example.jianji.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.jianji.data.Account
import com.example.jianji.data.Category
import com.example.jianji.data.CategoryType
import com.example.jianji.data.QuickTemplate
import com.example.jianji.data.Tag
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
        compose.onNodeWithTag("entry-save").performClick()
        compose.onNodeWithText("请输入金额").assertIsDisplayed()
        amount.performTextInput("300")
        compose.onNodeWithText("转账").performClick()
        compose.onNodeWithTag("entry-save").performClick()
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
        compose.onNodeWithTag("entry-save").performClick()
        compose.onNodeWithText("保存失败，请重试").assertIsDisplayed()
        amount.assertTextContains("18.50")
        compose.onNodeWithTag("entry-save").performClick()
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
        compose.onNodeWithTag("entry-save").performClick()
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
        compose.onNodeWithTag("entry-save").performClick()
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

    @Test
    fun editLoadsTagsAndKeepsQuickChoicesInSyncWithTheFullList() {
        val original = Transaction(
            id = 7, categoryId = 1, amountCents = 1850, description = "原备注",
            type = TransactionType.EXPENSE, date = LocalDateTime.now(), accountId = 1
        )
        val tags = listOf(
            Tag(id = 5, name = "日常"), Tag(id = 6, name = "报销"),
            Tag(id = 7, name = "家庭"), Tag(id = 8, name = "项目支出")
        )
        val loadedTagIds = mutableStateOf<List<Long>?>(null)
        val saved = mutableListOf<Pair<String, Set<Long>>>()
        compose.setContent {
            MaterialTheme {
                AddTransactionDialog(
                    categories = categories, accounts = accounts, editingTransaction = original,
                    tags = tags, initialTagIds = loadedTagIds.value, onDismiss = {},
                    onConfirm = { _, _, _, note, _, _, _, ids -> saved += note to ids.toSet() }
                )
            }
        }

        val quick = compose.onNodeWithTag("entry-tag-5")
        quick.performScrollTo().assertIsNotEnabled()
        compose.runOnIdle { loadedTagIds.value = listOf(5, 7) }
        quick.assertIsOn()
        val more = compose.onNodeWithTag("entry-more-tags")
        more.assertTextContains("更多 +1")

        compose.onNodeWithTag("entry-note").performScrollTo().performTextReplacement("编辑后的备注")
        more.performScrollTo().performClick()
        compose.onNodeWithTag("entry-picker-tag-5").assertIsOn().performClick()
        compose.onNodeWithTag("entry-picker-tag-7").assertIsOn()
        compose.onNodeWithTag("entry-picker-tag-8").assertIsOff().performClick()
        compose.onNodeWithTag("entry-finish-tags").performClick()
        quick.assertIsOff()
        more.assertTextContains("更多 +2").performClick()
        compose.onNodeWithTag("entry-picker-tag-7").assertIsOn().performClick()
        compose.onNodeWithTag("entry-finish-tags").performClick()
        more.assertTextContains("更多 +1")
        compose.onNodeWithTag("entry-note").assertTextContains("编辑后的备注")
        compose.onNodeWithTag("entry-save").performSemanticsAction(SemanticsActions.OnClick)
        compose.runOnIdle { assertEquals(listOf("编辑后的备注" to setOf(8L)), saved) }
    }

    @Test
    fun selectsAHiddenCategoryAndAnInlineNoteSurvivesDateAndCancel() {
        val extra = (3L..8L).map { Category(id = it, name = "分类 $it", sortOrder = it.toInt(), type = CategoryType.EXPENSE) }
        val time = LocalDateTime.of(2025, 8, 18, 14, 39)
        val result = mutableListOf<Triple<Long, String, LocalDateTime>>()
        compose.setContent {
            MaterialTheme {
                AddTransactionDialog(
                    categories = categories + extra,
                    accounts = accounts,
                    initialDate = time.toLocalDate(),
                    onDismiss = {},
                    onConfirm = { category, _, _, note, date, _, _, _ -> result += Triple(category, note, date.withSecond(0)) }
                )
            }
        }
        compose.onNodeWithTag("transaction-amount").performTextInput("20.50")
        compose.onNodeWithText("全部分类").performScrollTo().performClick()
        compose.onNodeWithTag("entry-category-search").performTextInput("分类 8")
        compose.onNodeWithTag("entry-picker-category-8").performClick()
        compose.onNodeWithTag("entry-category-8").performScrollTo().assertIsSelected()
        compose.onNodeWithTag("entry-category-7").assertDoesNotExist()
        compose.onNodeWithTag("entry-note").performScrollTo().performTextInput("公交差旅")
        compose.onNodeWithTag("entry-date-time").performClick()
        compose.onNodeWithTag("entry-time-input").performTextReplacement("14:39")
        compose.onNodeWithText("应用日期和时间").performClick()
        compose.onNodeWithText("取消").performClick()
        compose.onNodeWithText("继续编辑").performClick()
        compose.onNodeWithTag("entry-note").performScrollTo().assertTextContains("公交差旅")
        compose.onNodeWithTag("entry-save").performClick()
        compose.runOnIdle { assertEquals(listOf(Triple(8L, "公交差旅", time)), result) }
    }

    @Test
    fun calculatorAppliesWithCentPrecisionAndClosingKeepsTheAmount() {
        compose.setContent {
            MaterialTheme {
                AddTransactionDialog(categories = categories, accounts = accounts, onDismiss = {}, onConfirm = { _, _, _, _, _, _, _, _ -> })
            }
        }
        compose.onNodeWithTag("entry-calculator").performClick()
        for (key in listOf("7", "+", "8", "×", "2")) compose.onNodeWithTag("entry-calc-$key").performClick()
        compose.onNodeWithText("应用金额").performClick()
        compose.onNodeWithTag("transaction-amount").assertTextContains("23.00")
        compose.onNodeWithTag("entry-calculator").performClick()
        compose.onNodeWithTag("entry-calc-C").performClick()
        compose.onNodeWithText("关闭").performClick()
        compose.onNodeWithTag("transaction-amount").assertTextContains("23.00")
    }

    @Test
    fun incomeTemplateAndTransferKeepTheEntryContract() {
        val income = Category(id = 10, name = "工资", type = CategoryType.INCOME)
        val template = QuickTemplate(id = 15, categoryId = income.id, amountCents = 650000,
            type = TransactionType.INCOME, description = "工资到账", accountId = 1)
        val time = LocalDateTime.of(2025, 8, 18, 13, 5)
        val submissions = mutableListOf<RecordedEntry>()
        val saving = mutableStateOf(false)
        compose.setContent {
            MaterialTheme {
                AddTransactionDialog(
                    categories = categories + income, accounts = accounts, tags = listOf(Tag(id = 5, name = "日常")),
                    templates = listOf(template), initialDate = time.toLocalDate(), isSaving = saving.value,
                    onDismiss = {},
                    onConfirm = { category, cents, type, note, date, account, toAccount, tags ->
                        submissions += RecordedEntry(category, cents, type, note, date.withSecond(0), account, toAccount, tags)
                        saving.value = true
                    }
                )
            }
        }
        compose.onNodeWithText("收入", substring = false).performClick()
        compose.onNodeWithText("快捷模板", substring = false).performClick()
        compose.onNodeWithTag("entry-template-15").performClick()
        compose.onNodeWithTag("transaction-amount").assertTextContains("6500.00")
        compose.onNodeWithTag("entry-note").performScrollTo().assertTextContains("工资到账")

        compose.onNodeWithText("转账", substring = false).performScrollTo().performClick()
        compose.onNodeWithTag("entry-category-grid").assertDoesNotExist()
        compose.onNodeWithTag("entry-target-account").performScrollTo().performClick()
        compose.onNodeWithTag("entry-target-account-option-1").performClick()
        compose.onNodeWithTag("entry-save").performClick()
        compose.onNodeWithText("转出和转入账户须不同").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("entry-target-account").performScrollTo().performClick()
        compose.onNodeWithTag("entry-target-account-option-2").performClick()
        compose.onNodeWithTag("entry-tag-5").performScrollTo().performClick()
        compose.onNodeWithTag("entry-date-time").performClick()
        compose.onNodeWithTag("entry-time-input").performTextReplacement("13:05")
        compose.onNodeWithText("应用日期和时间").performClick()
        compose.onNodeWithTag("entry-date-time").assertTextContains("2025-08-18 13:05", substring = true)
        compose.onNodeWithTag("entry-save").performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithTag("entry-save").assertIsNotEnabled()

        compose.runOnIdle {
            assertEquals(listOf(RecordedEntry(2, 650000, TransactionType.TRANSFER,
                "工资到账", time, 1, 2, listOf(5))), submissions)
        }
    }

    private data class RecordedEntry(
        val category: Long, val cents: Long, val type: TransactionType, val note: String,
        val at: LocalDateTime, val account: Long?, val toAccount: Long?, val tags: List<Long>
    )
}
