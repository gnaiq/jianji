package com.example.jianji.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.jianji.data.*
import com.example.jianji.ui.components.BentoCard
import com.example.jianji.ui.components.LedgerButton
import com.example.jianji.ui.components.LedgerButtonStyle
import com.example.jianji.ui.components.TransactionItemCard
import com.example.jianji.ui.components.formatCurrencyCents
import com.example.jianji.ui.components.ledgerRefresh
import com.example.jianji.ui.viewmodel.TransactionViewModel
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

internal fun List<Transaction>.calendarExpenseTotals(): Map<LocalDate, Long> =
    filter { it.type == TransactionType.EXPENSE && it.deletedAt == null }
        .groupingBy { it.date.toLocalDate() }.fold(0L) { sum, row -> sum + row.amountCents }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CalendarScreen(
    transactionVM: TransactionViewModel,
    categories: List<Category> = emptyList(),
    accounts: List<Account> = emptyList(),
    transactionTagMap: Map<Long, List<Tag>> = emptyMap(),
    onAddForDate: ((LocalDate) -> Unit)? = null,
    onTransactionClick: ((Transaction) -> Unit)? = null,
    onDeleteTransaction: ((Transaction) -> Unit)? = null,
    onBack: () -> Unit = {}
) {
    val today by transactionVM.today.collectAsStateWithLifecycle()
    val currentMonth = YearMonth.from(today)
    var month by rememberSaveable { mutableStateOf(currentMonth) }
    var selectedDay by rememberSaveable { mutableStateOf(today) }
    val accountMap = remember(accounts) { accounts.associateBy { it.id } }
    val categoryMap = remember(categories) { categories.associateBy { it.id } }
    val transactions = transactionVM.collectTransactionsInRangeOrNull(
        month.atDay(1).atStartOfDay(), month.plusMonths(1).atDay(1).atStartOfDay()
    )
    val rows = transactions.orEmpty()
    val totals = remember(transactions) { rows.calendarExpenseTotals() }
    val dayRows = remember(transactions, selectedDay) {
        rows.filter { it.date.toLocalDate() == selectedDay }.sortedByDescending { it.date }
    }
    val compact = LocalConfiguration.current.screenWidthDp < 540

    fun move(months: Long) {
        val next = month.plusMonths(months)
        month = next
        selectedDay = if (next == currentMonth) today else next.atDay(1)
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回") }
                Column {
                    Text("月历", style = MaterialTheme.typography.headlineMedium)
                    Text(month.format(DateTimeFormatter.ofPattern("yyyy 年 M 月")), style = MaterialTheme.typography.bodySmall)
                }
            }
            Row {
                IconButton(onClick = { move(-1) }) { Icon(Icons.Default.ChevronLeft, "上月") }
                IconButton(onClick = { move(1) }) { Icon(Icons.Default.ChevronRight, "下月") }
            }
        }
        BentoCard(contentPadding = 7.dp) {
            Text("每日支出（元）", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(start = 3.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                listOf("一", "二", "三", "四", "五", "六", "日").forEach { day ->
                    Text(day, Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
                }
            }
            val leading = month.atDay(1).dayOfWeek.value - 1
            val cellCount = ((leading + month.lengthOfMonth() + 6) / 7) * 7
            for (week in 0 until cellCount / 7) {
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    for (column in 0..6) {
                        val index = week * 7 + column - leading + 1
                        if (index !in 1..month.lengthOfMonth()) {
                            Spacer(Modifier.weight(1f))
                        } else {
                            val date = month.atDay(index)
                            val cents = totals[date] ?: 0L
                            val showExpense = transactions != null && date <= today
                            val display = when {
                                !showExpense -> ""
                                compact -> compactYuan(cents, compactThousands = true, maxFraction = 2)
                                else -> formatCurrencyCents(cents).removePrefix("¥")
                            }
                            val description = if (showExpense) "$date，支出 ${formatCurrencyCents(cents)}" else date.toString()
                            Column(
                                Modifier.weight(1f).heightIn(min = 52.dp).clip(MaterialTheme.shapes.small)
                                    .background(if (date == selectedDay) MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.surfaceContainer)
                                    .selectable(date == selectedDay, role = Role.Button, onClick = { selectedDay = date })
                                    .semantics { contentDescription = description }
                                    .padding(horizontal = 1.dp, vertical = 5.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(index.toString(), fontWeight = if (date == today) FontWeight.Bold else FontWeight.Normal)
                                if (showExpense) Text(
                                    display,
                                    fontSize = if (compact) 9.sp else 12.sp,
                                    fontWeight = if (cents > 0L) FontWeight.Bold else FontWeight.Normal,
                                    color = if (cents > 0L) MaterialTheme.colorScheme.onPrimaryContainer
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }
        }
        BentoCard(Modifier.fillMaxWidth().ledgerRefresh(selectedDay)) {
            val expense = totals[selectedDay] ?: 0L
            Text(
                "${selectedDay.format(DateTimeFormatter.ofPattern("M 月 d 日"))} · 当天支出 " +
                    if (transactions == null) "读取中…" else formatCurrencyCents(expense),
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold
            )
            if (onAddForDate != null && selectedDay <= today) {
                LedgerButton(onClick = { onAddForDate(selectedDay) }, style = LedgerButtonStyle.Tonal) {
                    Text("记在这一天")
                }
            }
            when {
                transactions == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
                dayRows.isEmpty() -> Text("当日无交易", color = MaterialTheme.colorScheme.onSurfaceVariant)
                else -> dayRows.forEach { tx ->
                    TransactionItemCard(
                        transaction = tx,
                        category = categoryMap[tx.categoryId],
                        accountName = accountMap[tx.accountId]?.name,
                        toAccountName = accountMap[tx.toAccountId]?.name,
                        tags = transactionTagMap[tx.id].orEmpty(),
                        onClick = onTransactionClick?.let { edit -> { edit(tx) } },
                        onRequestDelete = onDeleteTransaction?.let { delete -> { delete(tx) } }
                    )
                }
            }
        }
    }
}
