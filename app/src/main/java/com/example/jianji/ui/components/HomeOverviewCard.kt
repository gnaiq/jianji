package com.example.jianji.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.jianji.ui.screens.MonthlyBudgetStatus
import com.example.jianji.ui.screens.monthlyBudgetUsage
import com.example.jianji.ui.theme.LocalLedgerColors
import java.time.LocalDate
import kotlin.math.roundToInt

/** Compact by default; FlowRow lets full amounts wrap below labels at large font sizes. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HomeOverviewCard(
    today: LocalDate,
    expense: Double,
    income: Double,
    todayExpenseCents: Long?,
    budget: Double?,
    onOpenBudget: () -> Unit
) {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val expenseColor = if (dark) Color(0xFFFFA694) else Color(0xFFBE392A)
    val incomeColor = if (dark) Color(0xFF69DEC0) else Color(0xFF00765B)
    val netColor = if (dark) Color(0xFF9ABFFF) else Color(0xFF215CC2)
    val todayColor = if (dark) Color(0xFFD1AEFF) else Color(0xFF7133CA)
    Card(
        onClick = onOpenBudget,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text("${today.year}年${today.monthValue}月收支", fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 16.sp)
            Spacer(Modifier.height(4.dp))
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                if (maxWidth / LocalDensity.current.fontScale < 240.dp) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        CompactMetric("本月支出", formatCurrency(expense), expenseColor, Modifier.fillMaxWidth())
                        CompactMetric("本月收入", formatCurrency(income), incomeColor, Modifier.fillMaxWidth())
                        CompactMetric("净收入", formatCurrency(income - expense), netColor, Modifier.fillMaxWidth())
                        CompactMetric("今日支出", todayExpenseCents?.let(::formatCurrencyCents) ?: "读取中…", todayColor, Modifier.fillMaxWidth())
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            CompactMetric("本月支出", formatCurrency(expense), expenseColor, Modifier.weight(1f))
                            CompactMetric("本月收入", formatCurrency(income), incomeColor, Modifier.weight(1f))
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            CompactMetric("净收入", formatCurrency(income - expense), netColor, Modifier.weight(1f))
                            CompactMetric("今日支出", todayExpenseCents?.let(::formatCurrencyCents) ?: "读取中…", todayColor, Modifier.weight(1f))
                        }
                    }
                }
            }
            CompactBudget(expense, budget ?: 0.0)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CompactMetric(label: String, value: String, color: Color, modifier: Modifier) {
    FlowRow(
        modifier = modifier.semantics(mergeDescendants = true) { contentDescription = "$label $value" },
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(0.dp)
    ) {
        Text(label, fontSize = 10.sp, lineHeight = 22.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(end = 4.dp))
        Text(value, fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold,
            color = color, style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = AMOUNT_FONT_FEATURES))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CompactBudget(expense: Double, budget: Double) {
    val usage = monthlyBudgetUsage(expense, budget)
    val color = when (usage.status) {
        MonthlyBudgetStatus.OVER -> MaterialTheme.colorScheme.error
        MonthlyBudgetStatus.FULL, MonthlyBudgetStatus.NEAR_LIMIT -> LocalLedgerColors.current.warning
        else -> MaterialTheme.colorScheme.primary
    }
    val text = when (usage.status) {
        MonthlyBudgetStatus.UNSET -> "设置月度预算"
        MonthlyBudgetStatus.OVER -> "已超支 ${formatCurrency(expense - budget)}"
        MonthlyBudgetStatus.FULL -> "预算已用满"
        else -> "剩余 ${formatCurrency(budget - expense)}"
    }
    // The full summary card opens the budget, so a thin strip still has a large touch target.
    Column(Modifier.fillMaxWidth().padding(top = 5.dp)) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
        Spacer(Modifier.height(4.dp))
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            if (usage.status != MonthlyBudgetStatus.UNSET) {
                Text("预算已用 ${(expense / budget * 100).coerceAtMost(99999.0).roundToInt()}%",
                    fontSize = 10.sp, lineHeight = 16.sp, color = color, modifier = Modifier.padding(end = 8.dp))
            }
            Text(text, fontSize = 10.sp, lineHeight = 16.sp, color = color)
        }
        if (usage.status != MonthlyBudgetStatus.UNSET) {
            Spacer(Modifier.height(3.dp))
            LinearProgressIndicator(progress = { usage.progress }, modifier = Modifier.fillMaxWidth().height(2.dp), color = color)
        }
    }
}
