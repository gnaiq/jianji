package com.example.jianji.ui

import android.content.Intent
import android.graphics.BitmapFactory
import android.os.Build
import android.provider.OpenableColumns
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.jianji.MainActivity
import com.example.jianji.core.common.AnnualPosterCalculator
import com.example.jianji.core.common.AnnualPosterContent
import com.example.jianji.core.common.AnnualPosterRenderer
import com.example.jianji.core.common.PosterGenerator
import com.example.jianji.data.Category
import com.example.jianji.data.CategoryType
import com.example.jianji.data.Transaction
import com.example.jianji.data.TransactionType
import com.example.jianji.ui.screens.settings.AnnualPosterDialog
import java.io.IOException
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AnnualPosterTest {
    @get:Rule val compose = createComposeRule()

    private val today = LocalDate.now()
    private val longCategory = "日常生活与家庭采购及房屋维修用品"
    private val categories = listOf(Category(id = 1, name = longCategory, type = CategoryType.EXPENSE))

    @Test
    fun retriesLoadingAndKeepsPreviewInSyncWithYearAndPrivacy() {
        val previous = today.year - 1
        val earlier = today.year - 2
        val rows = listOf(expense(previous, 12_345), expense(earlier, 7_999))
        var attempts = 0
        compose.setContent {
            val context = LocalContext.current
            val generator = remember { PosterGenerator(context.applicationContext) }
            MaterialTheme {
                AnnualPosterDialog(generator, {
                    if (++attempts == 1) throw IOException("test")
                    rows
                }, categories, onDismiss = {})
            }
        }

        waitForText("读取年度账单失败")
        compose.onNodeWithText("重试").performClick()
        waitForText("该年度暂无收支记录")
        compose.onNodeWithText("保存 PNG").assertIsNotEnabled()
        compose.onNodeWithText("分享").assertIsNotEnabled()

        compose.onNodeWithText(previous.toString()).performClick()
        compose.onNodeWithText(earlier.toString()).performClick()
        waitForDescription("$earlier 年度账单")
        compose.onNodeWithContentDescription("¥79.99", substring = true).assertExists()
        compose.onNodeWithText("保存 PNG").assertIsEnabled()

        compose.onNodeWithText("隐藏金额").performClick()
        waitForDescription("金额已隐藏")
        compose.onNodeWithContentDescription(longCategory, substring = true).assertExists()
        assertTrue(compose.onAllNodesWithContentDescription("¥", substring = true).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun openPreviewRefreshesCutoffAndFollowsTheCurrentYear() {
        val clock = mutableStateOf(LocalDate.of(2025, 12, 31))
        val rows = listOf(expense(2025, 100), expense(2026, 200).copy(date = LocalDateTime.of(2026, 1, 1, 0, 0)))
        compose.setContent {
            val context = LocalContext.current
            val generator = remember { PosterGenerator(context.applicationContext) }
            MaterialTheme {
                AnnualPosterDialog(generator, { rows }, categories, today = clock.value, onDismiss = {})
            }
        }
        waitForDescription("截至 2025-12-31")
        compose.runOnIdle { clock.value = LocalDate.of(2026, 1, 1) }
        waitForDescription("截至 2026-01-01")
        compose.onNodeWithContentDescription("总支出 ¥2.00", substring = true).assertExists()
    }

    @Test
    fun shareFileIsReadableAndMatchesPrivatePreview() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val generator = PosterGenerator(context)
        val year = today.year - 1
        val stats = AnnualPosterCalculator.calculate(listOf(expense(year, 12_345)), categories, year, today)
        val content = AnnualPosterContent(stats, hideAmounts = true)
        val intent = generator.prepareShare(content)
        assertEquals(Intent.ACTION_SEND, intent.action)
        assertEquals("image/png", intent.type)
        assertTrue(intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        val uri = requireNotNull(intent.clipData).getItemAt(0).uri
        assertEquals("annual_poster", uri.pathSegments.first())
        assertEquals(content.fileName, uri.lastPathSegment)
        try {
            val preview = AnnualPosterRenderer.render(content, preview = true)
            val publicPreview = AnnualPosterRenderer.render(content.copy(hideAmounts = false), preview = true)
            val exported = requireNotNull(context.contentResolver.openInputStream(uri)).use(BitmapFactory::decodeStream)
            assertNotNull(exported)
            try {
                assertEquals(1080, exported.width)
                assertEquals(1920, exported.height)
                assertNotEquals(content.description(), content.copy(hideAmounts = false).description())
                assertTrue(preview.getPixel(220, 349) == exported.getPixel(440, 698))
                assertTrue(!preview.sameAs(publicPreview))
                assertTrue(!content.description().contains('¥'))
            } finally {
                preview.recycle()
                publicPreview.recycle()
                exported.recycle()
            }
        } finally {
            context.contentResolver.delete(uri, null, null)
        }
    }

    @Test
    fun explicitSavePublishesReadablePngToGallery() = runBlocking {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return@runBlocking
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val year = today.year - 1
        val stats = AnnualPosterCalculator.calculate(listOf(expense(year, 12_345)), categories, year, today)
        val content = AnnualPosterContent(stats, hideAmounts = true)
        val uri = PosterGenerator(context).saveToGallery(content)
        val resolver = context.contentResolver
        try {
            assertEquals("media", uri.authority)
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                assertTrue(it.moveToFirst())
                assertTrue(it.getString(0).endsWith(".png"))
            } ?: error("Gallery image is missing")
            val image = requireNotNull(resolver.openInputStream(uri)).use(BitmapFactory::decodeStream)
            try {
                assertEquals(1080, image.width)
                assertEquals(1920, image.height)
            } finally {
                image.recycle()
            }
        } finally {
            resolver.delete(uri, null, null)
        }
    }

    private fun expense(year: Int, cents: Long) =
        Transaction(categoryId = 1, date = LocalDate.of(year, 1, 2).atStartOfDay(),
            amountCents = cents, type = TransactionType.EXPENSE)

    private fun waitForText(text: String) = compose.waitUntil(timeoutMillis = 10_000) {
        compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    }

    private fun waitForDescription(text: String) = compose.waitUntil(timeoutMillis = 10_000) {
        compose.onAllNodesWithContentDescription(text, substring = true).fetchSemanticsNodes().isNotEmpty()
    }
}

@RunWith(AndroidJUnit4::class)
class AnnualPosterEntryTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun reachesAnnualPosterPreviewFromSettings() {
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodesWithText("设置").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("设置").performClick()
        compose.onNodeWithText("功能管理").performClick()
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("年度账单海报"))
        compose.onNodeWithText("年度账单海报").performClick()
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodesWithText("隐藏金额").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("关闭").performClick()
        compose.onNodeWithText("年度账单海报").assertExists()
    }
}
