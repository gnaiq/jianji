package com.example.jianji.ui

import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.jianji.JianjiApplication
import com.example.jianji.MainActivity
import com.example.jianji.data.Category
import com.example.jianji.data.CategoryType
import com.example.jianji.data.JianjiDatabase
import com.example.jianji.data.Tag
import com.example.jianji.data.TransactionType
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class QuickEntryPersistenceTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun doubleTapSavesOneTransactionWithInlineNoteAndRelatedFields() {
        val app = compose.activity.application as JianjiApplication
        val database = JianjiDatabase.getDatabase(app)
        val dao = database.transactionDao()
        val suffix = UUID.randomUUID().toString().take(8)
        val note = "记账验收 $suffix"
        val category = Category(name = "分类 $suffix", type = CategoryType.EXPENSE)
        val tags = (0..2).map { Tag(name = "测试$it-$suffix", sortOrder = Int.MIN_VALUE + it) }
        val (categoryId, tagIds, selectedAccount) = runBlocking {
            app.databaseReady.await()
            val account = database.accountDao().getAll().last()
            Triple(database.categoryDao().insert(category), tags.map { database.tagDao().insert(it) }, account)
        }
        val date = LocalDate.now().minusDays(2)
        try {
            compose.waitUntil(timeoutMillis = 10_000) {
                compose.onAllNodesWithText("记一笔").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onAllNodesWithText("记一笔")[0].performClick()
            compose.onNodeWithTag("transaction-amount").performTextInput("48.25")
            compose.onNodeWithTag("entry-date-time").performClick()
            compose.onNodeWithTag("entry-day-input").performTextReplacement(date.toString())
            compose.onNodeWithTag("entry-time-input").performTextReplacement("14:35")
            compose.onNodeWithText("应用日期和时间").performClick()
            compose.onNodeWithText("全部分类").performScrollTo().performClick()
            compose.onNodeWithTag("entry-category-search").performTextInput(suffix)
            compose.onNodeWithTag("entry-picker-category-$categoryId").performClick()
            compose.onNodeWithTag("entry-account").performScrollTo().performClick()
            val accountOption = "entry-account-option-${selectedAccount.id}"
            compose.onNodeWithTag("entry-account-options").performScrollToNode(hasTestTag(accountOption))
            compose.onNodeWithTag(accountOption).performClick()
            val quickTagId = tagIds.first()
            val overflowTagId = tagIds.last()
            compose.onNodeWithTag("entry-tag-$quickTagId").performScrollTo().performClick()
            compose.onNodeWithTag("entry-more-tags").performScrollTo().performClick()
            compose.onNodeWithTag("entry-picker-tag-$overflowTagId").performClick()
            compose.onNodeWithTag("entry-finish-tags").performClick()
            compose.onNodeWithTag("entry-note").performScrollTo().performTextInput(note)
            compose.onNodeWithTag("entry-save").performTouchInput { doubleClick() }

            compose.waitUntil(timeoutMillis = 10_000) {
                runBlocking { dao.getAllSnapshot().any { it.description == note } }
            }
            compose.waitForIdle()
            val saved = runBlocking { dao.getAllSnapshot().filter { it.description == note } }.single()
            assertEquals(categoryId, saved.categoryId)
            assertEquals(4825L, saved.amountCents)
            assertEquals(TransactionType.EXPENSE, saved.type)
            assertEquals(selectedAccount.id, saved.accountId)
            assertEquals(date.atTime(14, 35), saved.date.withSecond(0))
            assertEquals(setOf(quickTagId, overflowTagId),
                runBlocking { database.tagDao().getTagIdsForTransaction(saved.id).toSet() })
        } finally {
            runBlocking {
                dao.getAllSnapshot().filter { it.description == note }.forEach { dao.delete(it) }
                tags.zip(tagIds).forEach { (tag, id) -> database.tagDao().delete(tag.copy(id = id)) }
                database.categoryDao().delete(category.copy(id = categoryId))
            }
        }
    }
}
