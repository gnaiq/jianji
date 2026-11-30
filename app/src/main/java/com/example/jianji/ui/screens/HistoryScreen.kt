package com.example.jianji.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Close
import com.example.jianji.ui.components.formatCurrency
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import com.example.jianji.ui.viewmodel.TransactionViewModel
import kotlinx.coroutines.delay
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.jianji.data.*
import com.example.jianji.ui.components.SwipeToDeleteItem
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * 分页展示按日期分组的交易，支持搜索、筛选、编辑和移入回收站。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    transactionVM: TransactionViewModel,
    categories: List<Category> = emptyList(),
    accounts: List<Account> = emptyList(),
    tags: List<Tag> = emptyList(),
    onTransactionClick: (Transaction) -> Unit = {},
    onDeleteTransaction: (Transaction) -> Unit = {},
    onOpenRecycle: () -> Unit = {},
    initialFilters: SearchFilters = SearchFilters(),
    onAddTransaction: () -> Unit = {},
    transactionTagMap: Map<Long, List<Tag>> = emptyMap()
) {
    var query by remember { mutableStateOf("") }
    var filters by remember(initialFilters) { mutableStateOf(initialFilters) }
    var showFilters by remember { mutableStateOf(false) }
    var showStartPicker by remember { mutableStateOf(false) }
    var showEndPicker by remember { mutableStateOf(false) }
    // 金额区间用字符串中间态，避免非法输入直接崩；空串=不限制
    var minAmountText by remember { mutableStateOf("") }
    var maxAmountText by remember { mutableStateOf("") }

    val categoryMap = remember(categories) { categories.associateBy { it.id } }
    val accountMap = remember(accounts) { accounts.associateBy { it.id } }
    var debouncedQuery by remember { mutableStateOf("") }
    LaunchedEffect(query) {
        if (query.isNotEmpty()) delay(250)
        debouncedQuery = query
    }
    val effectiveFilters = filters.copy(text = debouncedQuery)
    val pages = remember(transactionVM, effectiveFilters) { transactionVM.pageHistory(effectiveFilters) }
    val transactions = pages.collectAsLazyPagingItems()
    val listState = rememberLazyListState()
    LaunchedEffect(effectiveFilters) { listState.scrollToItem(0) }

    fun clearFilters() {
        filters = SearchFilters()
        minAmountText = ""
        maxAmountText = ""
    }

    Column(Modifier.fillMaxSize()) {
        Text("历史", Modifier.padding(start = 16.dp, top = 12.dp), style = MaterialTheme.typography.titleLarge)
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            placeholder = { Text("搜索描述或分类...") },
            leadingIcon = { Icon(Icons.Default.Search, "搜索") },
            singleLine = true,
            shape = RoundedCornerShape(12.dp)
        )

        // 筛选开关 + 清除（复用 SettingsScreen 的 FilterChip 模式）
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = showFilters,
                onClick = { showFilters = !showFilters },
                label = { Text(if (showFilters) "收起筛选" else "筛选") }
            )
            if (!effectiveFilters.isEmpty && transactions.loadState.refresh is LoadState.NotLoading) {
                Text("${transactions.itemCount} 条", style = MaterialTheme.typography.labelMedium)
            }
            Spacer(Modifier.weight(1f))
            if (!filters.isEmpty) TextButton(onClick = ::clearFilters) { Text("清除筛选") }
            IconButton(onClick = onOpenRecycle) { Icon(Icons.Default.DeleteSweep, "回收站") }
        }

        if (!filters.isEmpty) {
            val dateFormat = DateTimeFormatter.ofPattern("M月d日")
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (filters.startDate != null || filters.endDate != null) {
                    val start = filters.startDate?.format(dateFormat)
                    val end = filters.endDate?.minusDays(1)?.format(dateFormat)
                    val label = when {
                        start == null -> "截至 $end"
                        end == null -> "$start 起"
                        else -> "$start – $end"
                    }
                    ActiveHistoryFilter(label) { filters = filters.copy(startDate = null, endDate = null) }
                }
                filters.type?.let { type ->
                    val label = when (type) {
                        TransactionType.INCOME -> "收入"
                        TransactionType.EXPENSE -> "支出"
                        TransactionType.TRANSFER -> "转账"
                    }
                    ActiveHistoryFilter(label) { filters = filters.copy(type = null) }
                }
                filters.accountId?.let { id ->
                    ActiveHistoryFilter(accountMap[id]?.name ?: "账户") { filters = filters.copy(accountId = null) }
                }
                filters.selectedCategories.forEach { id ->
                    ActiveHistoryFilter(categoryMap[id]?.name ?: "分类") {
                        filters = filters.copy(selectedCategories = filters.selectedCategories - id)
                    }
                }
                filters.selectedTags.forEach { id ->
                    ActiveHistoryFilter(tags.firstOrNull { it.id == id }?.name ?: "标签") {
                        filters = filters.copy(selectedTags = filters.selectedTags - id)
                    }
                }
                filters.minAmount?.let { amount ->
                    ActiveHistoryFilter("至少 ${formatCurrency(amount)}") {
                        minAmountText = ""
                        filters = filters.copy(minAmount = null)
                    }
                }
                filters.maxAmount?.let { amount ->
                    ActiveHistoryFilter("至多 ${formatCurrency(amount)}") {
                        maxAmountText = ""
                        filters = filters.copy(maxAmount = null)
                    }
                }
            }
        }

        if (showFilters) {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 280.dp).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // 类型
                Text("类型", style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        null to "全部",
                        TransactionType.INCOME to "收入",
                        TransactionType.EXPENSE to "支出",
                        TransactionType.TRANSFER to "转账"
                    ).forEach { (t, label) ->
                        FilterChip(
                            selected = filters.type == t,
                            onClick = { filters = filters.copy(type = t) },
                            label = { Text(label) }
                        )
                    }
                }

                // 账户
                Text("账户", style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = filters.accountId == null,
                        onClick = { filters = filters.copy(accountId = null) },
                        label = { Text("全部") }
                    )
                    accounts.forEach { acc ->
                        FilterChip(
                            selected = filters.accountId == acc.id,
                            onClick = { filters = filters.copy(accountId = acc.id) },
                            label = { Text(acc.name) }
                        )
                    }
                }

                // 分类多选（§6 搜索多选分类）
                Text("分类", style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = filters.selectedCategories.isEmpty(),
                        onClick = { filters = filters.copy(selectedCategories = emptySet()) },
                        label = { Text("全部") }
                    )
                    categories.forEach { cat ->
                        FilterChip(
                            selected = cat.id in filters.selectedCategories,
                            onClick = {
                                filters = filters.copy(
                                    selectedCategories = if (cat.id in filters.selectedCategories)
                                        filters.selectedCategories - cat.id
                                    else filters.selectedCategories + cat.id
                                )
                            },
                            label = { Text("${cat.icon} ${cat.name}") }
                        )
                    }
                }

                // 标签多选（§6）
                Text("标签", style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = filters.selectedTags.isEmpty(),
                        onClick = { filters = filters.copy(selectedTags = emptySet()) },
                        label = { Text("全部") }
                    )
                    tags.forEach { tag ->
                        FilterChip(
                            selected = tag.id in filters.selectedTags,
                            onClick = {
                                filters = filters.copy(
                                    selectedTags = if (tag.id in filters.selectedTags)
                                        filters.selectedTags - tag.id
                                    else filters.selectedTags + tag.id
                                )
                            },
                            label = { Text("${tag.icon} ${tag.name}") }
                        )
                    }
                }

                // 金额区间
                Text("金额区间", style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = minAmountText,
                        onValueChange = {
                            minAmountText = it
                            filters = filters.copy(minAmount = it.toDoubleOrNull())
                        },
                        modifier = Modifier.weight(1f),
                        label = { Text("最小") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                    OutlinedTextField(
                        value = maxAmountText,
                        onValueChange = {
                            maxAmountText = it
                            filters = filters.copy(maxAmount = it.toDoubleOrNull())
                        },
                        modifier = Modifier.weight(1f),
                        label = { Text("最大") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                }

                // 日期区间（含端：结束日 +1 天转为半开区间）
                Text("日期区间", style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { showStartPicker = true }) {
                        Text(
                            filters.startDate?.toLocalDate()?.format(DateTimeFormatter.ofPattern("yyyy-MM-dd"))
                                ?: "起始日"
                        )
                    }
                    OutlinedButton(onClick = { showEndPicker = true }) {
                        Text(
                            filters.endDate?.toLocalDate()?.minusDays(1)
                                ?.format(DateTimeFormatter.ofPattern("yyyy-MM-dd")) ?: "结束日"
                        )
                    }
                }
            }
        }

        if (transactions.itemCount == 0) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                when (transactions.loadState.refresh) {
                    is LoadState.Loading -> CircularProgressIndicator()
                    is LoadState.Error -> TextButton(onClick = transactions::retry) { Text("读取失败，重试") }
                    is LoadState.NotLoading -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        val isEmptyLedger = effectiveFilters.isEmpty && query.isBlank()
                        Text(if (isEmptyLedger) "还没有任何交易记录" else "无匹配交易")
                        TextButton(onClick = {
                            if (isEmptyLedger) onAddTransaction() else {
                                query = ""
                                clearFilters()
                            }
                        }) { Text(if (isEmptyLedger) "记第一笔" else "清除条件") }
                    }
                }
            }
        } else {
            val dateFormat = remember { DateTimeFormatter.ofPattern("yyyy年M月d日 EEEE") }
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 96.dp)
            ) {
                items(transactions.itemCount, key = transactions.itemKey { it.id }) { index ->
                    val transaction = transactions[index]
                    if (transaction == null) {
                        Spacer(Modifier.height(72.dp))
                    } else {
                        val day = transaction.date.toLocalDate()
                        val previousDay = if (index > 0) transactions.peek(index - 1)?.date?.toLocalDate() else null
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (day != previousDay) {
                                Text(
                                    day.format(dateFormat),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
                                )
                            }
                            SwipeToDeleteItem(
                                transaction = transaction,
                                category = categoryMap[transaction.categoryId],
                                accountName = transaction.accountId?.let { accountMap[it]?.name },
                                toAccountName = transaction.toAccountId?.let { accountMap[it]?.name },
                                tags = transactionTagMap[transaction.id].orEmpty(),
                                onClick = { onTransactionClick(transaction) },
                                onDelete = { onDeleteTransaction(transaction) }
                            )
                        }
                    }
                }
                if (transactions.loadState.append is LoadState.Error) {
                    item { TextButton(onClick = transactions::retry) { Text("读取失败，重试") } }
                }
            }
        }
    }

    if (showStartPicker) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = filters.startDate?.toLocalDate()?.toEpochDay()?.times(86_400_000L)
                ?: LocalDate.now().toEpochDay() * 86_400_000L
        )
        DatePickerDialog(
            onDismissRequest = { showStartPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { millis ->
                        val d = LocalDate.ofEpochDay(millis / 86_400_000L)
                        filters = filters.copy(startDate = d.atStartOfDay())
                    }
                    showStartPicker = false
                }) { Text("确定") }
            },
            dismissButton = { TextButton(onClick = { showStartPicker = false }) { Text("取消") } }
        ) { DatePicker(state = state) }
    }

    if (showEndPicker) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = (filters.endDate?.toLocalDate()?.minusDays(1))
                ?.toEpochDay()?.times(86_400_000L)
                ?: LocalDate.now().toEpochDay() * 86_400_000L
        )
        DatePickerDialog(
            onDismissRequest = { showEndPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { millis ->
                        val d = LocalDate.ofEpochDay(millis / 86_400_000L)
                        // 结束日含端：转为次日 00:00 的半开区间上界
                        filters = filters.copy(endDate = d.plusDays(1).atStartOfDay())
                    }
                    showEndPicker = false
                }) { Text("确定") }
            },
            dismissButton = { TextButton(onClick = { showEndPicker = false }) { Text("取消") } }
        ) { DatePicker(state = state) }
    }
}


@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ActiveHistoryFilter(label: String, onRemove: () -> Unit) {
    InputChip(
        selected = true,
        onClick = onRemove,
        label = { Text(label) },
        trailingIcon = { Icon(Icons.Default.Close, "移除 $label", Modifier.size(16.dp)) }
    )
}
