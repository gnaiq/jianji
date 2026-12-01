package com.example.jianji.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.jianji.data.Category
import com.example.jianji.data.Account
import com.example.jianji.data.Tag
import com.example.jianji.ui.components.TransactionItemCard
import com.example.jianji.ui.components.BentoCard
import com.example.jianji.ui.components.formatCurrencyCents
import com.example.jianji.data.Transaction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.example.jianji.data.TransactionType
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import com.example.jianji.ui.viewmodel.TransactionViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarScreen(
    transactionVM: TransactionViewModel,
    categories: List<Category> = emptyList(),
    accounts: List<Account> = emptyList(),
    transactionTagMap: Map<Long, List<Tag>> = emptyMap(),
    onAddForDate: ((LocalDate) -> Unit)? = null,
    onTransactionClick: ((Transaction) -> Unit)? = null,
    onBack: () -> Unit = {}
) {
    var month by remember { mutableStateOf(YearMonth.now()) }
    val accountMap = remember(accounts) { accounts.associateBy { it.id } }
    val categoryMap = remember(categories) { categories.associateBy { it.id } }
    val transactions = transactionVM.collectTransactionsInRange(
        month.atDay(1).atStartOfDay(), month.plusMonths(1).atDay(1).atStartOfDay()
    )
    val txByDay = remember(transactions) { transactions.groupBy { it.date.toLocalDate() } }
    var selectedDay by remember { mutableStateOf<LocalDate?>(null) }
    val sheetState = rememberModalBottomSheetState()

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "返回") }
            Text(
                month.format(DateTimeFormatter.ofPattern("yyyy 年 M 月")),
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold
            )
            Row {
                IconButton(onClick = { month = month.minusMonths(1) }) { Icon(Icons.Default.ChevronLeft, "上月") }
                IconButton(onClick = { month = month.plusMonths(1) }) { Icon(Icons.Default.ChevronRight, "下月") }
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            listOf("一", "二", "三", "四", "五", "六", "日").forEach {
                Text(it, modifier = Modifier.weight(1f), textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
            }
        }
        Spacer(Modifier.height(8.dp))

        val firstDay = month.atDay(1)
        val leading = firstDay.dayOfWeek.value - 1
        val daysInMonth = month.lengthOfMonth()
        val totalCells = ((leading + daysInMonth + 6) / 7) * 7

        LazyVerticalGrid(
            columns = GridCells.Fixed(7),
            modifier = Modifier.fillMaxWidth().weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items(totalCells) { index ->
                val day = index - leading + 1
                if (day in 1..daysInMonth) {
                    val date = month.atDay(day)
                    val dayTx = txByDay[date] ?: emptyList()
                    val isToday = date == LocalDate.now()
                    Column(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                if (isToday) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surface
                            )
                            .semantics { contentDescription = if (dayTx.isEmpty()) "$date，无流水" else "$date，${dayTx.size} 笔流水" }
                            .clickable { selectedDay = date }
                            .padding(4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(date.dayOfMonth.toString(), style = MaterialTheme.typography.labelMedium)
                        if (dayTx.isNotEmpty()) Box(
                            Modifier.padding(top = 3.dp).size(5.dp)
                                .background(MaterialTheme.colorScheme.primary, CircleShape)
                        )
                    }
                } else {
                    Box(Modifier.height(48.dp))
                }
            }
        }
    }

    if (selectedDay != null) {
        val day = selectedDay!!
        val dayTx = txByDay[day] ?: emptyList()
        ModalBottomSheet(onDismissRequest = { selectedDay = null }, sheetState = sheetState) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(day.format(DateTimeFormatter.ofPattern("M 月 d 日")),
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                BentoCard {
                    Text("当天支出 ${formatCurrencyCents(dayTx.sumCentsByType(TransactionType.EXPENSE))}",
                        style = MaterialTheme.typography.titleMedium)
                    if (onAddForDate != null && day <= LocalDate.now()) {
                        Button(onClick = { onAddForDate(day) }) { Text("记在这一天") }
                    }
                }
                Spacer(Modifier.height(12.dp))
                if (dayTx.isEmpty()) {
                    Text("当日无交易", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                } else {
                    dayTx.forEach { tx ->
                        TransactionItemCard(
                            transaction = tx,
                            category = categoryMap[tx.categoryId],
                            accountName = accountMap[tx.accountId]?.name,
                            toAccountName = accountMap[tx.toAccountId]?.name,
                            tags = transactionTagMap[tx.id].orEmpty(),
                            onClick = onTransactionClick?.let { edit -> { edit(tx) } }
                        )
                        HorizontalDivider()
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}
