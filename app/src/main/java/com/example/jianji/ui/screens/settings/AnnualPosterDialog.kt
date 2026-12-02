package com.example.jianji.ui.screens.settings

import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.jianji.core.common.AnnualPosterCalculator
import com.example.jianji.core.common.AnnualPosterContent
import com.example.jianji.core.common.AnnualPosterRenderer
import com.example.jianji.core.common.PosterGenerator
import com.example.jianji.data.Category
import com.example.jianji.data.Transaction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

private data class AnnualPosterPreview(val content: AnnualPosterContent, val bitmap: Bitmap?)

@Composable
internal fun AnnualPosterDialog(
    posterGenerator: PosterGenerator,
    loadTransactions: suspend () -> List<Transaction>,
    categories: List<Category>,
    today: LocalDate = LocalDate.now(),
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var transactions by remember { mutableStateOf<List<Transaction>?>(null) }
    var loadFailed by remember { mutableStateOf(false) }
    var loadAttempt by remember { mutableIntStateOf(0) }

    LaunchedEffect(loadAttempt, today) {
        transactions = null
        loadFailed = false
        try {
            transactions = loadTransactions()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            loadFailed = true
        }
    }

    val years = remember(transactions, today) { AnnualPosterCalculator.years(transactions.orEmpty(), today) }
    var selectedYear by rememberSaveable { mutableIntStateOf(today.year) }
    var lastTodayYear by rememberSaveable { mutableIntStateOf(today.year) }
    LaunchedEffect(today.year) {
        if (selectedYear == lastTodayYear || selectedYear > today.year) selectedYear = today.year
        lastTodayYear = today.year
    }
    var hideAmounts by rememberSaveable { mutableStateOf(false) }
    var preview by remember(transactions, categories, selectedYear, today, hideAmounts) {
        mutableStateOf<AnnualPosterPreview?>(null)
    }
    var previewFailed by remember(transactions, categories, selectedYear, today, hideAmounts) { mutableStateOf(false) }
    var previewAttempt by remember { mutableIntStateOf(0) }
    var status by remember { mutableStateOf<String?>(null) }
    var exporting by remember { mutableStateOf(false) }
    var pendingSave by remember { mutableStateOf<AnnualPosterContent?>(null) }

    val previewYear = minOf(selectedYear, today.year)
    val previewHidden = hideAmounts
    LaunchedEffect(transactions, categories, previewYear, today, previewHidden, previewAttempt) {
        val rows = transactions ?: return@LaunchedEffect
        try {
            preview = withContext(Dispatchers.Default) {
                val stats = AnnualPosterCalculator.calculate(rows, categories, previewYear, today)
                val content = AnnualPosterContent(stats, previewHidden)
                val bitmap = if (stats.transactionCount > 0) AnnualPosterRenderer.render(content, preview = true) else null
                AnnualPosterPreview(content, bitmap)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            previewFailed = true
        }
    }

    fun runExport(waiting: String, failure: String, operation: suspend () -> String?) {
        if (exporting) return
        exporting = true
        status = waiting
        scope.launch {
            try {
                status = operation()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                status = failure
            } finally {
                exporting = false
            }
        }
    }

    val createDocument = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri ->
        val content = pendingSave
        pendingSave = null
        if (uri != null && content != null) {
            runExport("正在保存 PNG…", "保存失败，请重试") {
                posterGenerator.saveToDocument(content, uri)
                "PNG 已保存到所选位置"
            }
        } else if (uri != null) {
            runExport("正在清理未写入的文件…", "请重新保存海报") {
                posterGenerator.discardDocument(uri)
                "请选择要保存的海报后重试"
            }
        }
    }

    fun exportableContent(): AnnualPosterContent? = preview?.takeIf {
        it.bitmap != null && it.content.stats.year == selectedYear && it.content.hideAmounts == hideAmounts &&
            (!it.content.stats.yearToDate || it.content.stats.through == today)
    }?.content

    val controlsEnabled = !exporting && pendingSave == null
    val canExport = controlsEnabled && exportableContent() != null
    val availableHeight = (LocalConfiguration.current.screenHeightDp.dp - 32.dp).coerceAtLeast(180.dp)

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.padding(horizontal = 16.dp).widthIn(max = 460.dp)
                .fillMaxWidth().heightIn(max = availableHeight),
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("年度账单海报", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = onDismiss) { Text("关闭") }
                }
                Column(
                    Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (transactions != null) {
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            years.forEach { year ->
                                FilterChip(
                                    selected = year == selectedYear,
                                    enabled = controlsEnabled,
                                    onClick = {
                                        if (selectedYear != year) {
                                            preview = null
                                            selectedYear = year
                                            status = null
                                        }
                                    },
                                    label = { Text(year.toString()) }
                                )
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                .toggleable(hideAmounts, enabled = controlsEnabled, role = Role.Switch) {
                                    preview = null
                                    hideAmounts = it
                                    status = null
                                },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("隐藏金额")
                            Switch(checked = hideAmounts, onCheckedChange = null, enabled = controlsEnabled)
                        }
                        Text(
                            "预览和导出同步隐藏具体金额，保留分类占比、趋势和笔数。",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    when {
                        loadFailed -> PosterMessage("读取年度账单失败") {
                            loadFailed = false
                            loadAttempt++
                        }
                        previewFailed -> PosterMessage("生成预览失败") {
                            previewFailed = false
                            previewAttempt++
                        }
                        preview == null -> {
                            val loading = if (transactions == null) "正在读取年度账单…" else "正在生成预览…"
                            Text(loading, Modifier.padding(vertical = 14.dp))
                        }
                        else -> {
                            val current = checkNotNull(preview)
                            val bitmap = current.bitmap
                            if (bitmap == null) {
                                Text("该年度暂无收支记录", Modifier.padding(top = 16.dp))
                                Text("账户间转账不计入年度账单。", Modifier.padding(bottom = 16.dp))
                            } else {
                                Image(
                                    bitmap = remember(bitmap) { bitmap.asImageBitmap() },
                                    contentDescription = remember(current.content) { current.content.description() },
                                    modifier = Modifier.fillMaxWidth().aspectRatio(9f / 16f).clip(RoundedCornerShape(18.dp))
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                status?.let { message ->
                    Text(
                        message,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        modifier = Modifier.weight(1f),
                        enabled = canExport,
                        onClick = save@{
                            val content = exportableContent() ?: return@save
                            if (exporting || pendingSave != null) return@save
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                runExport("正在保存 PNG…", "保存失败，请重试") {
                                    posterGenerator.saveToGallery(content)
                                    "PNG 已保存到相册"
                                }
                            } else {
                                pendingSave = content
                                try {
                                    createDocument.launch(content.fileName)
                                } catch (e: Exception) {
                                    pendingSave = null
                                    status = "无法打开文件选择器，请重试"
                                }
                            }
                        }
                    ) { Text("保存 PNG") }
                    FilledTonalButton(
                        modifier = Modifier.weight(1f),
                        enabled = canExport,
                        onClick = share@{
                            val content = exportableContent() ?: return@share
                            if (pendingSave != null) return@share
                            runExport("正在准备分享…", "分享失败，请重试") {
                                context.startActivity(Intent.createChooser(posterGenerator.prepareShare(content), "分享年度账单"))
                                null
                            }
                        }
                    ) { Text("分享") }
                }
            }
        }
    }
}

@Composable
private fun PosterMessage(message: String, retry: () -> Unit) {
    Text(message)
    TextButton(onClick = retry) { Text("重试") }
}
