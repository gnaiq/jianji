package com.example.jianji.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.jianji.data.Account
import com.example.jianji.data.Category
import com.example.jianji.data.TransactionType
import com.example.jianji.data.matchesAccount
import com.example.jianji.ui.components.BentoCard
import com.example.jianji.ui.components.BentoSegments
import com.example.jianji.ui.components.BentoSummary
import com.example.jianji.ui.components.LedgerButton
import com.example.jianji.ui.components.LedgerButtonStyle
import com.example.jianji.ui.components.ledgerRefresh
import com.example.jianji.ui.components.formatCurrencyCents
import com.example.jianji.ui.viewmodel.TransactionViewModel
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val MILLIS_PER_DAY = 86_400_000L
private val shortDate = DateTimeFormatter.ofPattern("M月d日")

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun StatisticsScreen(
    transactionVM: TransactionViewModel,
    categories: List<Category>,
    accounts: List<Account>,
    onOpenHistory: (LocalDate, LocalDate, Long?, TransactionType?, Long?, Boolean) -> Unit
) {
    val today by transactionVM.today.collectAsStateWithLifecycle()
    var period by rememberSaveable { mutableStateOf(StatisticsPeriod.MONTH) }
    var anchor by rememberSaveable { mutableStateOf<Long?>(null) }
    var accountId by rememberSaveable { mutableStateOf<Long?>(null) }
    var type by rememberSaveable { mutableStateOf(TransactionType.EXPENSE) }
    var byParent by rememberSaveable { mutableStateOf(true) }
    var showBreakdown by rememberSaveable { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showAccounts by remember { mutableStateOf(false) }

    val range = period.range(anchor?.let(LocalDate::ofEpochDay) ?: today, today)
    val selectedAccount = accounts.firstOrNull { it.id == accountId }
    val activeAccountId = selectedAccount?.id
    val rows = transactionVM.collectTransactionsInRangeOrNull(
        range.previousStart.atStartOfDay(), range.end.atStartOfDay()
    )
    val (current, previous) = remember(rows, range, activeAccountId) {
        val matching = rows.orEmpty().filter { activeAccountId == null || it.matchesAccount(activeAccountId) }
        matching.filter { it.date.toLocalDate() >= range.start } to
            matching.filter { it.date.toLocalDate() < range.previousEnd }
    }
    val expense = current.sumCentsByType(TransactionType.EXPENSE)
    val income = current.sumCentsByType(TransactionType.INCOME)
    val previousExpense = previous.sumCentsByType(TransactionType.EXPENSE)
    val buckets = remember(period, range, current, type) { period.buckets(range, current, type) }
    val ranking = remember(current, categories, type, byParent) { current.statisticsRanking(categories, type, byParent) }
    val categoryNames = remember(categories) { categories.associate { it.id to it.name } }
    var point by rememberSaveable(period, range.start.toEpochDay(), activeAccountId, type) { mutableStateOf<Long?>(null) }
    val active = buckets.firstOrNull { it.start.toEpochDay() == point } ?: buckets.maxByOrNull { it.cents }
    val measure = if (type == TransactionType.EXPENSE) "支出" else "收入"
    val scrollState = rememberScrollState()
    // Keep the restored offset until the data-backed content can be measured.
    val scrollModifier = if (rows == null) Modifier else Modifier.verticalScroll(scrollState)

    Column(
        Modifier.fillMaxSize().then(scrollModifier).padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column {
            Text("统计", style = MaterialTheme.typography.headlineMedium)
            Text(
                if (range.end < range.periodEnd) "截至 ${range.end.minusDays(1)}"
                else "${range.start} 至 ${range.end.minusDays(1)}",
                style = MaterialTheme.typography.bodySmall
            )
        }
        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
            FlowRow(
                Modifier.fillMaxWidth().padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.Start),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                BentoSegments(StatisticsPeriod.entries, period, { period = it }) { it.label }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { anchor = period.move(range.start, -1).toEpochDay() }) {
                        Icon(Icons.Default.ChevronLeft, "上一个周期")
                    }
                    LedgerButton(onClick = { showDatePicker = true }, style = LedgerButtonStyle.Outlined) {
                        Text(when (period) {
                            StatisticsPeriod.WEEK -> "${range.start.format(shortDate)} – ${range.periodEnd.minusDays(1).format(shortDate)}"
                            StatisticsPeriod.MONTH -> "${range.start.year}年${range.start.monthValue}月"
                            StatisticsPeriod.YEAR -> "${range.start.year}年"
                        })
                    }
                    IconButton(
                        enabled = !range.isCurrent,
                        onClick = { anchor = if (range.periodEnd == period.start(today)) null else range.periodEnd.toEpochDay() }
                    ) { Icon(Icons.Default.ChevronRight, "下一个周期") }
                }
                Box {
                    LedgerButton(onClick = { showAccounts = true }, style = LedgerButtonStyle.Outlined) {
                        Text(selectedAccount?.name ?: "全部账户")
                    }
                    DropdownMenu(expanded = showAccounts, onDismissRequest = { showAccounts = false }) {
                        DropdownMenuItem(text = { Text("全部账户") }, onClick = { accountId = null; showAccounts = false })
                        accounts.forEach { account ->
                            DropdownMenuItem(text = { Text(account.name) }, onClick = { accountId = account.id; showAccounts = false })
                        }
                    }
                }
                if (!range.isCurrent) LedgerButton(onClick = { anchor = null }, style = LedgerButtonStyle.Text) { Text("回到本期") }
            }
        }

        if (rows == null) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        } else {
            BentoSummary(expense, income, "本期支出") {
                val delta = expense - previousExpense
                val basis = if (range.end < range.periodEnd) "较上期同期" else "较上一完整周期"
                val percent = if (previousExpense > 0) {
                    val result = String.format(Locale.getDefault(), "%+.1f%%", delta.toDouble() / previousExpense * 100)
                    "（$result）"
                } else " · 上期无支出"
                Text("$basis ${if (delta > 0) "+" else ""}${formatCurrencyCents(delta)}$percent",
                    style = MaterialTheme.typography.bodySmall)
            }

            val trend: @Composable (Modifier) -> Unit = { modifier ->
                BentoCard(modifier) {
                    Text("${if (period == StatisticsPeriod.YEAR) "月度" else "每日"}${measure}趋势", style = MaterialTheme.typography.titleMedium)
                    BentoSegments(listOf(TransactionType.EXPENSE, TransactionType.INCOME), type, { type = it }) {
                        if (it == TransactionType.EXPENSE) "支出" else "收入"
                    }
                    if (buckets.any { it.cents > 0 } && active != null) {
                        StatisticsBars(buckets, active, { it.label(period) }, measure) { point = it.start.toEpochDay() }
                        val index = buckets.indexOf(active)
                        val peak = buckets.maxByOrNull { it.cents }
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth().ledgerRefresh(active)
                        ) {
                            Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                                Text("${active.label(period)} · $measure ${formatCurrencyCents(active.cents)}",
                                    style = MaterialTheme.typography.titleSmall)
                                if (active == peak) Text("当期最高$measure", style = MaterialTheme.typography.labelSmall)
                                FlowRow(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    IconButton(enabled = index > 0, onClick = { point = buckets[index - 1].start.toEpochDay() }) {
                                        Icon(Icons.Default.ChevronLeft, "上一个数据点")
                                    }
                                    IconButton(enabled = index < buckets.lastIndex, onClick = { point = buckets[index + 1].start.toEpochDay() }) {
                                        Icon(Icons.Default.ChevronRight, "下一个数据点")
                                    }
                                    LedgerButton(onClick = { onOpenHistory(active.start, active.end, activeAccountId, type, null, false) },
                                        style = LedgerButtonStyle.Tonal) { Text("查看流水") }
                                }
                            }
                        }
                    } else {
                        Text(
                            when {
                                current.isNotEmpty() && current.all { it.type == TransactionType.TRANSFER } -> "本期只有账户间转账"
                                activeAccountId != null -> "所选账户本期无${measure}记录"
                                current.isEmpty() -> "本期暂无收支记录"
                                else -> "本期暂无${measure}记录"
                            },
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    TextButton(onClick = { showBreakdown = !showBreakdown }) {
                        Text(if (showBreakdown) "收起金额明细" else if (period == StatisticsPeriod.YEAR) "查看每月金额" else "查看每日金额")
                    }
                    if (showBreakdown) Column(Modifier.ledgerRefresh(Unit)) {
                        buckets.asReversed().forEach { bucket ->
                        TextButton(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { onOpenHistory(bucket.start, bucket.end, activeAccountId, type, null, false) }
                        ) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(bucket.label(period))
                                Text(formatCurrencyCents(bucket.cents))
                            }
                        }
                        }
                    }
                }
            }
            val categoriesTile: @Composable (Modifier) -> Unit = { modifier ->
                BentoCard(modifier) {
                    Text("分类排行", style = MaterialTheme.typography.titleMedium)
                    BentoSegments(listOf(true, false), byParent, { byParent = it }) { if (it) "一级" else "明细" }
                    val total = current.sumCentsByType(type)
                    if (ranking.isEmpty()) Text("当前范围没有${measure}分类记录", style = MaterialTheme.typography.bodyMedium)
                    ranking.forEach { (id, cents) ->
                        val share = if (total > 0L) cents.toDouble() / total else 0.0
                        Column(Modifier.fillMaxWidth().clickable {
                            onOpenHistory(range.start, range.end, activeAccountId, type, id, byParent)
                        }.heightIn(min = 48.dp).padding(vertical = 5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${categoryNames[id] ?: "未分类"}  ${String.format(Locale.getDefault(), "%.1f%%", share * 100)}")
                                Text(formatCurrencyCents(cents))
                            }
                            LinearProgressIndicator(progress = { share.toFloat() }, modifier = Modifier.fillMaxWidth())
                        }
                    }
                    HorizontalDivider()
                    TextButton(onClick = { onOpenHistory(range.start, range.end, activeAccountId, null, null, false) }) {
                        Text("查看本期全部收支")
                    }
                    Text("收支汇总不含账户间转账", style = MaterialTheme.typography.bodySmall)
                }
            }
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                if (maxWidth >= 640.dp) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        trend(Modifier.weight(3f))
                        categoriesTile(Modifier.weight(2f))
                    }
                } else Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    trend(Modifier.fillMaxWidth())
                    categoriesTile(Modifier.fillMaxWidth())
                }
            }
            if (period == StatisticsPeriod.YEAR) {
                AnnualExpenseTile(transactionVM, range, activeAccountId) { selected ->
                    onOpenHistory(selected.start, selected.end, activeAccountId, TransactionType.EXPENSE, null, false)
                }
            }
        }
    }
    if (showDatePicker) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = (anchor ?: today.toEpochDay()) * MILLIS_PER_DAY,
            selectableDates = remember(today) {
                object : SelectableDates {
                    override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= today.toEpochDay() * MILLIS_PER_DAY
                    override fun isSelectableYear(year: Int) = year <= today.year
                }
            }
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(enabled = state.selectedDateMillis != null, onClick = {
                    anchor = state.selectedDateMillis?.let { Math.floorDiv(it, MILLIS_PER_DAY) }
                    if (anchor?.let(LocalDate::ofEpochDay)?.let(period::start) == period.start(today)) anchor = null
                    showDatePicker = false
                }) { Text("确定") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("取消") } }
        ) { DatePicker(state) }
    }
}

private fun StatisticsBucket.label(period: StatisticsPeriod) =
    if (period == StatisticsPeriod.YEAR) "${start.monthValue}月" else start.format(shortDate)

@Composable
private fun StatisticsBars(
    buckets: List<StatisticsBucket>,
    active: StatisticsBucket,
    label: (StatisticsBucket) -> String,
    measure: String,
    onSelect: (StatisticsBucket) -> Unit
) {
    val peak = buckets.maxByOrNull { it.cents } ?: return
    val axis = remember(peak.cents) { StatisticsAxis.forPeak(peak.cents) }
    val density = LocalDensity.current
    val measureText = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelSmall
    val plotHeight = 144.dp
    val peakLabel = "最高 ${formatCurrencyCents(peak.cents)}"
    val peakTextSize = measureText.measure(peakLabel, style = labelStyle).size
    val badgeWidth = with(density) { peakTextSize.width.toDp() } + 14.dp
    val badgeHeight = with(density) { peakTextSize.height.toDp() } + 8.dp
    val reserve = badgeHeight + 4.dp
    val guideColor = MaterialTheme.colorScheme.outlineVariant
    val shape = RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp)

    Row(
        Modifier.fillMaxWidth().ledgerRefresh(buckets).padding(top = reserve, bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Box(Modifier.height(plotHeight).width(IntrinsicSize.Max)) {
            axis.ticks.forEach { cents ->
                val tick = "¥${compactYuan(cents)}"
                val halfHeight = with(density) { measureText.measure(tick, style = labelStyle).size.height.toDp() } / 2
                Text(
                    tick,
                    modifier = Modifier.align(Alignment.TopEnd)
                        .offset(y = plotHeight * (1f - axis.proportion(cents)) - halfHeight),
                    style = labelStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            BoxWithConstraints(Modifier.fillMaxWidth().height(plotHeight)) {
                val gap = 2.dp
                val barWidth = (maxWidth - gap * buckets.lastIndex) / buckets.size
                Canvas(Modifier.matchParentSize()) {
                    axis.ticks.forEach { cents ->
                        val y = size.height * (1f - axis.proportion(cents))
                        drawLine(guideColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                    }
                }
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    buckets.forEach { bucket ->
                        val selected = bucket == active
                        val description = "${label(bucket)} $measure ${formatCurrencyCents(bucket.cents)}"
                        Box(
                            Modifier.weight(1f).fillMaxHeight().clip(shape)
                                .background(if (selected) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent)
                                .selectable(selected, role = Role.Button, onClick = { onSelect(bucket) })
                                .semantics { contentDescription = description },
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            if (bucket.cents > 0L) Box(
                                Modifier.fillMaxWidth().fillMaxHeight(axis.proportion(bucket.cents)).clip(shape)
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = when {
                                        selected -> 1f
                                        bucket == peak -> .76f
                                        else -> .45f
                                    }))
                            )
                        }
                    }
                }
                if (peak.cents > 0L) {
                    val width = minOf(badgeWidth, maxWidth)
                    val center = (barWidth + gap) * buckets.indexOf(peak) + barWidth / 2
                    val x = (center - width / 2).coerceIn(0.dp, maxWidth - width)
                    val y = plotHeight * (1f - axis.proportion(peak.cents)) - reserve
                    Surface(
                        Modifier.offset(x = x, y = y).width(width),
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(peakLabel, Modifier.padding(horizontal = 4.dp, vertical = 3.dp),
                            style = labelStyle.copy(fontSize = labelStyle.fontSize * (width / badgeWidth)),
                            fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(label(buckets.first()), style = labelStyle)
                if (buckets.size > 1) Text(label(buckets.last()), style = labelStyle)
            }
        }
    }
}


@Composable
private fun AnnualExpenseTile(
    transactionVM: TransactionViewModel,
    range: StatisticsRange,
    accountId: Long?,
    onOpenHistory: (StatisticsBucket) -> Unit
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    BentoCard(Modifier.fillMaxWidth()) {
        TextButton(onClick = { expanded = !expanded }) {
            Text(if (expanded) "收起近五年支出" else "近五年支出")
        }
        if (expanded) {
            val first = range.start.minusYears(4)
            val flow = remember(transactionVM, first, range.end, accountId) {
                transactionVM.observeAnnualExpenses(first.atStartOfDay(), range.end.atStartOfDay(), accountId)
            }
            val totals = key(first, range.end, accountId) { flow.collectAsStateWithLifecycle(initialValue = emptyList()).value }
            val buckets = remember(totals, first, range.end) {
                val byYear = totals.associate { it.year to it.expenseCents }
                (0L..4L).map {
                    val yearStart = first.plusYears(it)
                    StatisticsBucket(yearStart, minOf(yearStart.plusYears(1), range.end), byYear[yearStart.year] ?: 0L)
                }
            }
            var selectedYear by rememberSaveable(range.start.toEpochDay(), accountId) { mutableStateOf(range.start.year) }
            val selected = buckets.first { it.start.year == selectedYear }
            StatisticsBars(buckets, selected, { "${it.start.year}年" }, "支出") { selectedYear = it.start.year }
            Text("${selected.start.year}年 · 支出 ${formatCurrencyCents(selected.cents)}",
                style = MaterialTheme.typography.titleSmall)
            if (range.end < range.periodEnd) Text("${range.start.year}年截至 ${range.end.minusDays(1)}",
                style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = { onOpenHistory(selected) }) { Text("查看年度流水") }
        }
    }
}
