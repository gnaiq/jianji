package com.example.jianji.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.style.TextAlign
import com.example.jianji.ui.components.AMOUNT_FONT_FEATURES
import com.example.jianji.ui.components.formatCurrency
import com.example.jianji.ui.components.SummaryCard
import com.example.jianji.ui.theme.LocalLedgerColors
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.jianji.data.Category
import com.example.jianji.data.Transaction
import com.example.jianji.data.TransactionType
import com.github.mikephil.charting.charts.LineChart
import com.github.mikephil.charting.components.Description
import com.github.mikephil.charting.components.XAxis
import com.github.mikephil.charting.data.Entry
import com.github.mikephil.charting.data.LineData
import com.github.mikephil.charting.data.LineDataSet
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter
import com.github.mikephil.charting.interfaces.datasets.ILineDataSet
import com.github.mikephil.charting.formatter.ValueFormatter
import com.github.mikephil.charting.listener.OnChartValueSelectedListener
import com.github.mikephil.charting.highlight.Highlight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.jianji.ui.viewmodel.TransactionViewModel
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.WeekFields
import java.util.Locale

private typealias OpenCategory = (Long, TransactionType, LocalDateTime, LocalDateTime) -> Unit

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatisticsScreen(
    transactionVM: TransactionViewModel,
    categories: List<Category>,
    onOpenCategory: OpenCategory = { _, _, _, _ -> }
) {
    var selectedTab by rememberSaveable { mutableStateOf(1) }
    var weekOffset by rememberSaveable { mutableStateOf(0) }
    var monthOffset by rememberSaveable { mutableStateOf(0) }
    var yearOffset by rememberSaveable { mutableStateOf(0) }
    // 手动选日期作为统计基准日（默认今天），不影响原翻页逻辑
    var baseDate by rememberSaveable { mutableStateOf(LocalDate.now()) }
    var showDatePicker by remember { mutableStateOf(false) }

    val tabs = listOf("周", "月", "年")

    // category name lookup
    val categoryNames = remember(categories) {
        categories.associate { it.id to it.name }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Text("统计", Modifier.padding(start = 16.dp, top = 12.dp), style = MaterialTheme.typography.titleLarge)
        TabRow(selectedTabIndex = selectedTab) {
            tabs.forEachIndexed { index, title ->
                Tab(
                    selected = selectedTab == index,
                    onClick = { selectedTab = index },
                    text = { Text(title) }
                )
            }
        }

        when (selectedTab) {
            0 -> WeekStatistics(
                transactionVM = transactionVM,
                categoryNames = categoryNames,
                baseDate = baseDate,
                weekOffset = weekOffset,
                onPrevWeek = { weekOffset-- },
                onNextWeek = { if (weekOffset < 0) weekOffset++ else weekOffset = 0 },
                onPickDate = { showDatePicker = true },
                onOpenCategory = onOpenCategory
            )
            1 -> MonthStatistics(
                transactionVM = transactionVM,
                categoryNames = categoryNames,
                baseDate = baseDate,
                monthOffset = monthOffset,
                onPrevMonth = { monthOffset-- },
                onNextMonth = { if (monthOffset < 0) monthOffset++ else monthOffset = 0 },
                onPickDate = { showDatePicker = true },
                onOpenCategory = onOpenCategory
            )
            2 -> YearStatistics(
                transactionVM = transactionVM,
                categoryNames = categoryNames,
                baseDate = baseDate,
                yearOffset = yearOffset,
                onPrevYear = { yearOffset-- },
                onNextYear = { if (yearOffset < 0) yearOffset++ else yearOffset = 0 },
                onPickDate = { showDatePicker = true },
                onOpenCategory = onOpenCategory
            )
        }

        if (showDatePicker) {
            when (selectedTab) {
                1 -> MonthPickerDialog(
                    initial = baseDate,
                    onConfirm = {
                        baseDate = it
                        weekOffset = 0; monthOffset = 0; yearOffset = 0
                        showDatePicker = false
                    },
                    onDismiss = { showDatePicker = false }
                )
                2 -> YearPickerDialog(
                    initial = baseDate,
                    onConfirm = {
                        baseDate = it
                        weekOffset = 0; monthOffset = 0; yearOffset = 0
                        showDatePicker = false
                    },
                    onDismiss = { showDatePicker = false }
                )
                else -> {
                    val pickerState = rememberDatePickerState(
                        initialSelectedDateMillis = baseDate.toEpochDay() * 86_400_000L
                    )
                    DatePickerDialog(
                        onDismissRequest = { showDatePicker = false },
                        confirmButton = {
                            TextButton(onClick = {
                                pickerState.selectedDateMillis?.let { millis ->
                                    baseDate = LocalDate.ofEpochDay(millis / 86_400_000L)
                                    weekOffset = 0; monthOffset = 0; yearOffset = 0
                                }
                                showDatePicker = false
                            }) { Text("确定") }
                        },
                        dismissButton = {
                            TextButton(onClick = { showDatePicker = false }) { Text("取消") }
                        }
                    ) {
                        DatePicker(state = pickerState)
                    }
                }
            }
        }
    }
}

// ─── 月 / 年 选择器（不出现日 / 月+日） ─────────────────────

@Composable
private fun MonthPickerDialog(
    initial: LocalDate,
    onConfirm: (LocalDate) -> Unit,
    onDismiss: () -> Unit
) {
    var displayYear by remember { mutableStateOf(initial.year) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("选择月份") },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { displayYear-- }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "上一年")
                    }
                    Text("${displayYear}年", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
                    IconButton(onClick = { displayYear++ }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "下一年")
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.heightIn(max = 240.dp)
                ) {
                    items((1..12).toList()) { m ->
                        val selected = displayYear == initial.year && m == initial.monthValue
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onConfirm(LocalDate.of(displayYear, m, 1)) },
                            colors = CardDefaults.cardColors(
                                containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surface
                            )
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp)
                            ) {
                                Text("${m}月", style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

@Composable
private fun YearPickerDialog(
    initial: LocalDate,
    onConfirm: (LocalDate) -> Unit,
    onDismiss: () -> Unit
) {
    val years = remember(initial) { ((initial.year - 10)..(initial.year + 1)).toList().reversed() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("选择年份") },
        text = {
            LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 300.dp)) {
                items(years) { y ->
                    val selected = y == initial.year
                    TextButton(
                        onClick = { onConfirm(LocalDate.of(y, 1, 1)) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "${y}年",
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

// 选中数据点后展示的时段费用
private data class ChartPoint(val label: String, val expense: Double, val income: Double)

// ─── Trend Line Chart (MPAndroidChart) ────────────────────

@Composable
private fun TrendLineChart(
    title: String,
    labels: List<String>,
    expense: List<Double>,
    income: List<Double> = emptyList(),
    initiallyExpanded: Boolean = true
) {
    if (labels.isEmpty()) return
    if (expense.none { it > 0.0 } && income.none { it > 0.0 }) return

    var expanded by remember { mutableStateOf(initiallyExpanded) }
    val ledgerColors = LocalLedgerColors.current
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant.toArgb()
    val gridColor = MaterialTheme.colorScheme.outlineVariant.toArgb()
    val selectedPoint = remember { mutableStateOf<ChartPoint?>(null) }

    val valueFormatter = remember {
        object : ValueFormatter() {
            override fun getFormattedValue(value: Float): String =
                if (value >= 10000f) "¥%.0f".format(value) else "¥%.1f".format(value)
        }
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Icon(
                    imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (expanded) "收起" else "展开"
                )
            }
            if (expanded) {
                Spacer(modifier = Modifier.height(8.dp))
                AndroidView(
                modifier = Modifier.fillMaxWidth().height(200.dp),
                factory = { ctx ->
                    LineChart(ctx).apply {
                        description = Description().apply { isEnabled = false }
                        setScaleEnabled(false)
                        setTouchEnabled(true)
                        setPinchZoom(false)
                        legend.isEnabled = true
                        xAxis.position = XAxis.XAxisPosition.BOTTOM
                        xAxis.setDrawGridLines(false)
                        xAxis.granularity = 1f
                        xAxis.labelRotationAngle = -45f
                        xAxis.setLabelCount(6, false)
                        axisRight.isEnabled = false
                        axisLeft.setDrawGridLines(true)
                        axisLeft.axisMinimum = 0f
                    }
                },
                update = { chart ->
                    val dataSets = mutableListOf<ILineDataSet>()
                    if (expense.any { it > 0.0 }) {
                        val ds = LineDataSet(
                            expense.mapIndexed { i, v -> Entry(i.toFloat(), v.toFloat()) }, "支出"
                        ).apply {
                            color = ledgerColors.expense.toArgb()
                            setCircleColor(ledgerColors.expense.toArgb())
                            lineWidth = 2f
                            circleRadius = 3f
                            setDrawCircles(false)
                            setDrawValues(false)
                            setValueTextSize(9f)
                            setValueTextColor(ledgerColors.expense.toArgb())
                            setValueFormatter(valueFormatter)
                            mode = LineDataSet.Mode.LINEAR
                        }
                        dataSets.add(ds)
                    }
                    if (income.any { it > 0.0 }) {
                        val ds = LineDataSet(
                            income.mapIndexed { i, v -> Entry(i.toFloat(), v.toFloat()) }, "收入"
                        ).apply {
                            color = ledgerColors.income.toArgb()
                            setCircleColor(ledgerColors.income.toArgb())
                            lineWidth = 2f
                            circleRadius = 3f
                            setDrawCircles(false)
                            setDrawValues(false)
                            setValueTextSize(9f)
                            setValueTextColor(ledgerColors.income.toArgb())
                            setValueFormatter(valueFormatter)
                            mode = LineDataSet.Mode.LINEAR
                        }
                        dataSets.add(ds)
                    }
                    chart.legend.textColor = labelColor
                    chart.xAxis.textColor = labelColor
                    chart.axisLeft.textColor = labelColor
                    chart.axisLeft.gridColor = gridColor
                    chart.xAxis.axisLineColor = gridColor
                    chart.axisLeft.axisLineColor = gridColor
                    chart.data = LineData(dataSets)
                    chart.xAxis.valueFormatter = IndexAxisValueFormatter(labels)
                    chart.setOnChartValueSelectedListener(object : OnChartValueSelectedListener {
                        override fun onValueSelected(e: Entry?, h: Highlight?) {
                            val idx = e?.x?.toInt() ?: return
                            if (idx in labels.indices) {
                                selectedPoint.value = ChartPoint(
                                    labels[idx],
                                    expense.getOrElse(idx) { 0.0 },
                                    income.getOrElse(idx) { 0.0 }
                                )
                            }
                        }
                        override fun onNothingSelected() {
                            selectedPoint.value = null
                        }
                    })
                    chart.invalidate()
                }
            )
                val chartInfo = selectedPoint.value
                Text(
                    text = if (chartInfo != null) {
                        if (chartInfo.income > 0.0) {
                            "${chartInfo.label} · 支出 ${formatCurrency(chartInfo.expense)} · 收入 ${formatCurrency(chartInfo.income)}"
                        } else {
                            "${chartInfo.label} · 支出 ${formatCurrency(chartInfo.expense)}"
                        }
                    } else {
                        "轻点折线上的数据点，查看该时段费用"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
        }
    }
    }
}

// ─── Week ──────────────────────────────────────────────────

@Composable
private fun WeekStatistics(
    transactionVM: TransactionViewModel,
    categoryNames: Map<Long, String>,
    baseDate: LocalDate,
    weekOffset: Int,
    onPrevWeek: () -> Unit,
    onNextWeek: () -> Unit,
    onPickDate: () -> Unit,
    onOpenCategory: OpenCategory
) {
    val range = getWeekRange(baseDate, weekOffset)
    val entries = transactionVM.collectTransactionsInRangeOrNull(range.first, range.second)
    val filtered = entries.orEmpty()
    val incomeTotal = filtered.sumByType(TransactionType.INCOME)
    val expenseTotal = filtered.sumByType(TransactionType.EXPENSE)

    val weekStart = range.first.toLocalDate()
    val weekDays = (0..6).map { weekStart.plusDays(it.toLong()) }
    val weekLabels = weekDays.map { it.format(DateTimeFormatter.ofPattern("M/d")) }
    val byDay = remember(filtered) { filtered.groupBy { it.date.toLocalDate() } }
    val weekExpense = weekDays.map { d ->
        byDay[d].orEmpty().sumByType(TransactionType.EXPENSE)
    }
    val weekIncome = weekDays.map { d ->
        byDay[d].orEmpty().sumByType(TransactionType.INCOME)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        PeriodNavigator(
            label = formatWeekLabel(range.first.toLocalDate()),
            onPrev = onPrevWeek,
            onNext = onNextWeek,
            allowNext = weekOffset < 0,
            onPickDate = onPickDate
        )
        StatisticsContent(
            incomeTotal = incomeTotal,
            expenseTotal = expenseTotal,
            transactions = entries,
            categoryNames = categoryNames,
            onSelectCategory = { id, type -> onOpenCategory(id, type, range.first, range.second) }
        ) {
            key(range) {
                TrendLineChart("每日趋势", weekLabels, weekExpense, weekIncome)
            }
        }
    }
}

private fun getWeekRange(base: LocalDate, weekOffset: Int): Pair<LocalDateTime, LocalDateTime> {
    val monday = base.plusWeeks(weekOffset.toLong()).with(DayOfWeek.MONDAY)
    return Pair(monday.atStartOfDay(), monday.plusWeeks(1).atStartOfDay())
}

private fun formatWeekLabel(monday: LocalDate): String {
    val sunday = monday.plusDays(6)
    val year = monday.year
    val weekNum = monday.get(WeekFields.of(Locale.getDefault()).weekOfYear())
    return "${year}年 第${weekNum}周  ${monday.monthValue}月${monday.dayOfMonth}日 - ${sunday.monthValue}月${sunday.dayOfMonth}日"
}

// ─── Month ─────────────────────────────────────────────────

@Composable
private fun MonthStatistics(
    transactionVM: TransactionViewModel,
    categoryNames: Map<Long, String>,
    baseDate: LocalDate,
    monthOffset: Int,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onPickDate: () -> Unit,
    onOpenCategory: OpenCategory
) {
    val range = getMonthRange(baseDate, monthOffset)
    val entries = transactionVM.collectTransactionsInRangeOrNull(range.first, range.second)
    val filtered = entries.orEmpty()
    val incomeTotal = filtered.sumByType(TransactionType.INCOME)
    val expenseTotal = filtered.sumByType(TransactionType.EXPENSE)

    val monthStart = range.first.toLocalDate()
    val daysInMonth = monthStart.lengthOfMonth()
    val monthDays = (1..daysInMonth).map { monthStart.withDayOfMonth(it) }
    val monthLabels = monthDays.map { it.format(DateTimeFormatter.ofPattern("M/d")) }
    val byDay = remember(filtered) { filtered.groupBy { it.date.toLocalDate() } }
    val monthExpense = monthDays.map { d ->
        byDay[d].orEmpty().sumByType(TransactionType.EXPENSE)
    }
    val monthIncome = monthDays.map { d ->
        byDay[d].orEmpty().sumByType(TransactionType.INCOME)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        PeriodNavigator(
            label = range.first.toLocalDate().run { "${year}年 ${monthValue}月" },
            onPrev = onPrevMonth,
            onNext = onNextMonth,
            allowNext = monthOffset < 0,
            onPickDate = onPickDate
        )
        StatisticsContent(
            incomeTotal = incomeTotal,
            expenseTotal = expenseTotal,
            transactions = entries,
            categoryNames = categoryNames,
            onSelectCategory = { id, type -> onOpenCategory(id, type, range.first, range.second) }
        ) {
            key(range) {
                TrendLineChart("每日趋势", monthLabels, monthExpense, monthIncome)
            }
        }
    }
}

private fun getMonthRange(base: LocalDate, monthOffset: Int): Pair<LocalDateTime, LocalDateTime> {
    val firstDay = base.plusMonths(monthOffset.toLong()).withDayOfMonth(1)
    return Pair(firstDay.atStartOfDay(), firstDay.plusMonths(1).atStartOfDay())
}

// ─── Year ──────────────────────────────────────────────────

@Composable
private fun YearStatistics(
    transactionVM: TransactionViewModel,
    categoryNames: Map<Long, String>,
    baseDate: LocalDate,
    yearOffset: Int,
    onPrevYear: () -> Unit,
    onNextYear: () -> Unit,
    onPickDate: () -> Unit,
    onOpenCategory: OpenCategory
) {
    val range = getYearRange(baseDate, yearOffset)
    val entries = transactionVM.collectTransactionsInRangeOrNull(range.first, range.second)
    val filtered = entries.orEmpty()
    val incomeTotal = filtered.sumByType(TransactionType.INCOME)
    val expenseTotal = filtered.sumByType(TransactionType.EXPENSE)

    val year = range.first.year
    val byMonth = remember(filtered) { filtered.groupBy { it.date.monthValue } }
    val monthLabels = (1..12).map { "${it}月" }
    val monthExpense = (1..12).map { m ->
        byMonth[m].orEmpty().sumByType(TransactionType.EXPENSE)
    }
    val monthIncome = (1..12).map { m ->
        byMonth[m].orEmpty().sumByType(TransactionType.INCOME)
    }
    val years = ((year - 4)..year).toList()
    val fiveYearLabels = years.map { "$it" }
    val annualExpenses = key(year) {
        val expenses = remember(transactionVM, year) {
            transactionVM.observeAnnualExpenses(range.first.minusYears(4), range.second)
        }
        expenses.collectAsStateWithLifecycle(initialValue = emptyList()).value
    }
    val annualByYear = remember(annualExpenses) { annualExpenses.associate { it.year to it.expenseCents } }
    val fiveYearExpense = years.map { (annualByYear[it] ?: 0L) / 100.0 }

    Column(modifier = Modifier.fillMaxSize()) {
        PeriodNavigator(
            label = "${range.first.year}年",
            onPrev = onPrevYear,
            onNext = onNextYear,
            allowNext = yearOffset < 0,
            onPickDate = onPickDate
        )
        StatisticsContent(
            incomeTotal = incomeTotal,
            expenseTotal = expenseTotal,
            transactions = entries,
            categoryNames = categoryNames,
            onSelectCategory = { id, type -> onOpenCategory(id, type, range.first, range.second) }
        ) {
            key(range) {
                TrendLineChart("月度趋势", monthLabels, monthExpense, monthIncome)
                TrendLineChart("近五年支出", fiveYearLabels, fiveYearExpense, initiallyExpanded = false)
            }
        }
    }
}

private fun getYearRange(base: LocalDate, yearOffset: Int): Pair<LocalDateTime, LocalDateTime> {
    val firstDay = base.plusYears(yearOffset.toLong()).withDayOfYear(1)
    return Pair(firstDay.atStartOfDay(), firstDay.plusYears(1).atStartOfDay())
}

// ─── Shared Components ─────────────────────────────────────

@Composable
private fun PeriodNavigator(
    label: String,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    allowNext: Boolean,
    onPickDate: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onPrev) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "上一个")
        }
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Medium
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onPickDate) {
                Icon(Icons.Filled.DateRange, contentDescription = "选择日期", tint = MaterialTheme.colorScheme.primary)
            }
            if (allowNext) {
                IconButton(onClick = onNext) {
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "下一个")
                }
            } else {
                Spacer(modifier = Modifier.size(48.dp))
            }
        }
    }
}

@Composable
private fun StatisticsContent(
    incomeTotal: Double,
    expenseTotal: Double,
    transactions: List<Transaction>?,
    categoryNames: Map<Long, String>,
    onSelectCategory: (Long, TransactionType) -> Unit,
    trend: @Composable () -> Unit
) {
    if (transactions == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    val hasCashFlow = transactions.any { it.type != TransactionType.TRANSFER }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SummaryCard(expenseTotal, incomeTotal, title = "本期支出")
        trend()
        if (hasCashFlow) {
            Text("分类排行", style = MaterialTheme.typography.titleMedium)
            CategoryRanking(transactions, categoryNames, TransactionType.EXPENSE, "支出", onSelectCategory)
            CategoryRanking(transactions, categoryNames, TransactionType.INCOME, "收入", onSelectCategory)
            DailyBreakdown(transactions)
        } else {
            Column(Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("本期暂无收支记录", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                Text("该时段有收支记录后可查看趋势和分类排行", color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun CategoryRanking(
    transactions: List<Transaction>,
    categoryNames: Map<Long, String>,
    type: TransactionType,
    title: String,
    onSelect: (Long, TransactionType) -> Unit
) {
    val ranking = remember(transactions, type) {
        transactions.filter { it.type == type }.groupBy { it.categoryId }
            .mapValues { (_, entries) -> entries.sumOf { it.amountCents } }
            .entries.sortedByDescending { it.value }
    }
    if (ranking.isEmpty()) return
    val total = ranking.sumOf { it.value }.toDouble()
    var showAll by remember { mutableStateOf(false) }
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            val rows = if (showAll) ranking else ranking.take(5)
            rows.forEach { (categoryId, cents) ->
                val share = if (total > 0) (cents / total).coerceIn(0.0, 1.0) else 0.0
                Column(
                    Modifier.fillMaxWidth().clickable { onSelect(categoryId, type) }.padding(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(categoryNames[categoryId] ?: "未分类", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "${formatCurrency(cents / 100.0)} · ${"%.1f".format(share * 100)}%",
                        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = AMOUNT_FONT_FEATURES),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LinearProgressIndicator(progress = { share.toFloat() }, modifier = Modifier.fillMaxWidth())
                }
            }
            if (ranking.size > 5) {
                TextButton(onClick = { showAll = !showAll }) { Text(if (showAll) "收起" else "查看全部") }
            }
        }
    }
}

@Composable
private fun DailyBreakdown(transactions: List<Transaction>) {
    var expanded by remember { mutableStateOf(false) }
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
            TextButton(onClick = { expanded = !expanded }) { Text(if (expanded) "收起每日明细" else "查看每日明细") }
            if (expanded) {
                val days = remember(transactions) {
                    transactions.filter { it.type != TransactionType.TRANSFER }
                        .groupBy { it.date.toLocalDate() }.toSortedMap().entries.toList().takeLast(14)
                }
                days.forEach { (date, entries) ->
                    val income = entries.sumByType(TransactionType.INCOME)
                    val expense = entries.sumByType(TransactionType.EXPENSE)
                    HorizontalDivider()
                    Column(Modifier.padding(vertical = 8.dp)) {
                        Text(date.format(DateTimeFormatter.ofPattern("M月d日")), style = MaterialTheme.typography.labelLarge)
                        Text(
                            "收入 ${formatCurrency(income)} · 支出 ${formatCurrency(expense)} · 净额 ${formatCurrency(income - expense)}",
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = AMOUNT_FONT_FEATURES)
                        )
                    }
                }
            }
        }
    }
}
