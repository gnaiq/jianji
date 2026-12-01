package com.example.jianji.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.jianji.data.*
import com.example.jianji.ui.viewmodel.TransactionViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import com.example.jianji.ui.components.SwipeToDeleteItem
import com.example.jianji.ui.components.SummaryCard
import com.example.jianji.ui.components.AMOUNT_FONT_FEATURES
import com.example.jianji.ui.components.formatCurrency
import com.example.jianji.ui.components.formatCurrencyCents
import com.example.jianji.ui.components.formatTransactionAmount
import com.example.jianji.ui.theme.LocalLedgerColors
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    transactionVM: TransactionViewModel,
    today: LocalDate,
    categories: List<Category> = emptyList(),
    monthlyIncome: Double = 0.0,
    monthlyExpense: Double = 0.0,
    monthlyBudget: Double? = null,
    accounts: List<Account> = emptyList(),
    templates: List<QuickTemplate> = emptyList(),
    searchQuery: String = "",
    isSearching: Boolean = false,
    onSearchQueryChange: (String) -> Unit = {},
    onToggleSearch: () -> Unit = {},
    onTransactionClick: (Transaction) -> Unit = {},
    onDeleteTransaction: (Transaction) -> Unit = {},
    onUseTemplate: (QuickTemplate) -> Unit = {},
    transactionTagMap: Map<Long, List<Tag>> = emptyMap(),
    onOpenCalendar: () -> Unit = {},
    onOpenBudget: () -> Unit = {},
    onAddTransaction: () -> Unit = {},
    templateSaving: Boolean = false
) {
    var selectedDate by remember(today) { mutableStateOf(today) }

    val categoryMap = remember(categories) { categories.associateBy { it.id } }
    val accountMap = remember(accounts) { accounts.associateBy { it.id } }

    val hasTransactions by transactionVM.hasTransactions.collectAsStateWithLifecycle()
    val recent = transactionVM.collectTransactionsInRangeOrNull(
        today.minusDays(6).atStartOfDay(), today.plusDays(1).atStartOfDay()
    )
    val byDate = remember(recent) { recent.orEmpty().groupBy { it.date.toLocalDate() } }
    val activeSearch = searchQuery.trim().takeIf { isSearching && it.isNotEmpty() }
    val searchResults = key(activeSearch) {
        produceState<List<Transaction>?>(null, transactionVM) {
            if (activeSearch != null) {
                delay(250)
                transactionVM.searchByText(activeSearch).collect { value = it }
            }
        }.value
    }
    val selectedDayTransactions = byDate[selectedDate].orEmpty()
    val displayTransactions = if (activeSearch != null) searchResults.orEmpty() else selectedDayTransactions
    val selectedDayExpense = remember(recent, selectedDate) {
        recent?.let { selectedDayTransactions.sumCentsByType(TransactionType.EXPENSE) }
    }
    val isLoading = if (isSearching) {
        activeSearch != null && searchResults == null
    } else {
        recent == null || hasTransactions == null || categories.isEmpty()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 96.dp)
    ) {
        // === 标题 + 搜索按钮 ===
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("简记", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                IconButton(onClick = onToggleSearch) {
                    Icon(
                        if (isSearching) Icons.Default.Close else Icons.Default.Search,
                        contentDescription = if (isSearching) "关闭搜索" else "搜索"
                    )
                }
            }
        }

        // === 搜索栏 ===
        if (isSearching) {
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("搜索描述或分类...") },
                    leadingIcon = { Icon(Icons.Default.Search, "搜索") },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchQueryChange("") }) {
                                Icon(Icons.Default.Close, "清空")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )
            }
        }

        if (!isSearching && !isLoading) {
            item { SummaryCard(monthlyExpense, monthlyIncome) }
            monthlyBudget?.let { budget ->
                item { MonthlyBudgetCard(monthlyExpense, budget, onOpenBudget) }
            }
        }

        item {
            var showDates by remember(today) { mutableStateOf(false) }
            Column {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (isSearching) "搜索结果"
                        else if (selectedDate == today) "今日流水"
                        else "${selectedDate.format(DateTimeFormatter.ofPattern("M月d日"))}流水",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium
                    )
                    if (!isSearching) {
                        TextButton(onClick = { showDates = !showDates }) {
                            Text(selectedDate.format(DateTimeFormatter.ofPattern("M月d日")))
                        }
                        IconButton(onClick = onOpenCalendar) { Icon(Icons.Default.DateRange, "打开月历") }
                    }
                }
                if (!isSearching) {
                    val expenseLabel = when (selectedDate) {
                        today -> "今日支出"
                        today.minusDays(1) -> "昨日支出"
                        else -> "${selectedDate.format(DateTimeFormatter.ofPattern("M月d日"))}支出"
                    }
                    val expenseValue = selectedDayExpense?.let(::formatCurrencyCents) ?: "读取中…"
                    Text(
                        text = "$expenseLabel $expenseValue",
                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = AMOUNT_FONT_FEATURES),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (!isSearching && showDates) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items((0..6).map { today.minusDays(it.toLong()) }) { date ->
                            FilterChip(
                                selected = date == selectedDate,
                                onClick = { selectedDate = date },
                                label = { Text(if (date == today) "今天" else date.format(DateTimeFormatter.ofPattern("M/d"))) }
                            )
                        }
                    }
                }
            }
        }

        if (isSearching && activeSearch == null) {
            item {
                Text(
                    "输入分类或备注搜索流水",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else if (isLoading) {
            item {
                Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
        } else if (displayTransactions.isEmpty()) {
            item {
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    when {
                        activeSearch != null -> {
                            Text("无匹配交易")
                            TextButton(onClick = { onSearchQueryChange("") }) { Text("清除条件") }
                        }
                        selectedDate != today -> {
                            Text("当天没有流水")
                            TextButton(onClick = { selectedDate = today }) { Text("回到今天") }
                        }
                        else -> {
                            Text(if (hasTransactions == false) "还没有流水" else "今天还没有流水")
                            TextButton(onClick = onAddTransaction) {
                                Text(if (hasTransactions == false) "记第一笔" else "记一笔")
                            }
                        }
                    }
                }
            }
        } else {
            items(displayTransactions, key = { it.id }) { transaction ->
                SwipeToDeleteItem(
                    transaction = transaction,
                    category = categoryMap[transaction.categoryId],
                    accountName = transaction.accountId?.let { accountMap[it]?.name },
                    toAccountName = transaction.toAccountId?.let { accountMap[it]?.name },
                    tags = transactionTagMap[transaction.id] ?: emptyList(),
                    onClick = { onTransactionClick(transaction) },
                    onDelete = { onDeleteTransaction(transaction) }
                )
            }
        }

        // === 快捷模板 ===
        if (templates.isNotEmpty() && !isSearching) {
            item {
                var templateExpanded by remember { mutableStateOf(false) }
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { templateExpanded = !templateExpanded },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("快捷模板", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Icon(
                                imageVector = if (templateExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                contentDescription = if (templateExpanded) "收起" else "展开"
                            )
                        }
                        if (templateExpanded) {
                            Spacer(Modifier.height(8.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(templates.take(8)) { template ->
                                    val cat = categoryMap[template.categoryId]
                                    Card(
                                        modifier = Modifier.clickable(enabled = !templateSaving) { onUseTemplate(template) },
                                        colors = CardDefaults.cardColors(
                                            containerColor = if (template.type == TransactionType.EXPENSE)
                                                MaterialTheme.colorScheme.errorContainer
                                            else MaterialTheme.colorScheme.primaryContainer
                                        ),
                                        shape = RoundedCornerShape(20.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(cat?.icon ?: "📁", style = MaterialTheme.typography.bodyLarge)
                                            Column {
                                                Text(
                                                    template.description.ifEmpty { cat?.name ?: "" },
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1
                                                )
                                                Text(
                                                    formatTransactionAmount(template.amountCents, template.type),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (template.type == TransactionType.EXPENSE)
                                                        LocalLedgerColors.current.expense else LocalLedgerColors.current.income
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthlyBudgetCard(expense: Double, budget: Double, onOpenBudget: () -> Unit) {
    val budgetUsage = monthlyBudgetUsage(expense, budget)
    val color = when (budgetUsage.status) {
        MonthlyBudgetStatus.OVER -> MaterialTheme.colorScheme.error
        MonthlyBudgetStatus.NEAR_LIMIT, MonthlyBudgetStatus.FULL -> LocalLedgerColors.current.warning
        else -> MaterialTheme.colorScheme.primary
    }
    val status = when (budgetUsage.status) {
        MonthlyBudgetStatus.UNSET -> "未设置预算"
        MonthlyBudgetStatus.OVER -> "已超支 ${formatCurrency(expense - budget)}"
        MonthlyBudgetStatus.FULL -> "预算已用满"
        MonthlyBudgetStatus.NEAR_LIMIT -> "接近上限 · 剩余 ${formatCurrency(budget - expense)}"
        MonthlyBudgetStatus.NORMAL -> "剩余 ${formatCurrency(budget - expense)}"
    }
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("月度预算", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                TextButton(onClick = onOpenBudget) { Text(if (budget > 0) "编辑预算" else "设置预算") }
            }
            Text(status, style = MaterialTheme.typography.bodyMedium)
            if (budgetUsage.status != MonthlyBudgetStatus.UNSET) {
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { budgetUsage.progress },
                    modifier = Modifier.fillMaxWidth(),
                    color = color
                )
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
