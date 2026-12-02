package com.example.jianji.ui.screens.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.jianji.core.common.MoneyExpression
import com.example.jianji.core.common.computeRecurringNextRun
import com.example.jianji.core.common.nextRecurringOccurrence
import com.example.jianji.data.*
import com.example.jianji.ui.viewmodel.SettingsViewModel
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecurringManagementDialog(
    recurringTransactions: List<RecurringTransaction>,
    categories: List<Category>,
    accounts: List<Account>,
    settingsVM: SettingsViewModel?,
    onDismiss: () -> Unit
) {
    var editing by remember { mutableStateOf<RecurringTransaction?>(null) }
    var adding by remember { mutableStateOf(false) }
    var working by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var pendingDelete by remember { mutableStateOf<RecurringTransaction?>(null) }
    val scope = rememberCoroutineScope()
    val names = remember(categories) { categories.associateBy { it.id } }

    fun apply(message: String, action: suspend () -> Unit) {
        if (working || settingsVM == null) return
        working = true
        error = null
        scope.launch {
            try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = (e as? IllegalArgumentException)?.message ?: message
            } finally {
                working = false
            }
        }
    }

    if (adding || editing != null) {
        RecurringRuleEditor(editing, categories, accounts, working, error, onDismiss = {
            if (!working) {
                editing = null
                adding = false
                error = null
            }
        }) { rule ->
            apply("保存周期规则失败，请重试") {
                checkNotNull(settingsVM).saveRecurring(rule)
                editing = null
                adding = false
            }
        }
    } else {
        AlertDialog(
            onDismissRequest = { if (!working) onDismiss() },
            title = { Text("周期交易") },
            text = {
                Column(
                    Modifier.fillMaxWidth().heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("到期后自动入账，系统可能延后后台任务。打开简记会补记到期流水。")
                    if (recurringTransactions.isEmpty()) Text("暂无周期交易")
                    recurringTransactions.forEach { rule ->
                        val category = names[rule.categoryId]
                        val account = accounts.firstOrNull { it.id == rule.accountId }
                        val invalid = category == null || category.isSystem || category.type.name != rule.type.name ||
                            rule.amountCents <= 0 || (rule.accountId != null && account == null)
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(10.dp)) {
                                Text(rule.description.ifBlank { category?.name ?: "未指定分类" }, style = MaterialTheme.typography.titleSmall)
                                Text("¥${MoneyExpression.formatCents(rule.amountCents)} · ${rule.frequency.label()} · ${account?.name ?: "默认账户"}")
                                Text(
                                    when {
                                        invalid -> "需修复规则后才能入账"
                                        !rule.isActive -> "已暂停"
                                        else -> "下次执行 ${rule.nextRunDate.toLocalDate()}"
                                    },
                                    style = MaterialTheme.typography.bodySmall
                                )
                                FlowRow {
                                    TextButton(enabled = !working, onClick = { editing = rule; error = null }) { Text("编辑") }
                                    TextButton(enabled = !working && (rule.isActive || !invalid), onClick = {
                                        apply("更新周期规则失败，请重试") {
                                            checkNotNull(settingsVM).setRecurringActive(rule.id, !rule.isActive)
                                        }
                                    }) { Text(if (rule.isActive) "暂停" else "恢复") }
                                    TextButton(enabled = !working, onClick = { pendingDelete = rule }) { Text("删除") }
                                }
                            }
                        }
                    }
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                Button(enabled = !working && settingsVM != null, onClick = { adding = true; error = null }) { Text("添加规则") }
            },
            dismissButton = { TextButton(enabled = !working, onClick = onDismiss) { Text("关闭") } }
        )
    }

    pendingDelete?.let { selected ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("删除周期规则？") },
            text = { Text("已入账的流水会保留。") },
            confirmButton = {
                TextButton(onClick = {
                    pendingDelete = null
                    apply("删除周期规则失败，请重试") { checkNotNull(settingsVM).deleteRecurring(selected) }
                }) { Text("删除") }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("取消") } }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecurringRuleEditor(
    rule: RecurringTransaction?,
    categories: List<Category>,
    accounts: List<Account>,
    working: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onSave: (RecurringTransaction) -> Unit
) {
    var type by remember(rule) { mutableStateOf(rule?.type ?: TransactionType.EXPENSE) }
    var frequency by remember(rule) { mutableStateOf(rule?.frequency ?: RecurringFrequency.MONTHLY) }
    var categoryId by remember(rule) { mutableStateOf(rule?.categoryId) }
    var accountId by remember(rule) { mutableStateOf(rule?.accountId) }
    var amount by remember(rule) { mutableStateOf(rule?.amountCents?.let(MoneyExpression::formatCents).orEmpty()) }
    var description by remember(rule) { mutableStateOf(rule?.description.orEmpty()) }
    var interval by remember(rule) { mutableStateOf((rule?.interval ?: 1).toString()) }
    var day by remember(rule) { mutableStateOf((rule?.dayOfMonth ?: 1).toString()) }
    var month by remember(rule) { mutableStateOf((rule?.monthOfYear ?: 1).toString()) }
    var weekday by remember(rule) { mutableIntStateOf(rule?.dayOfWeek ?: 1) }

    val candidates = categories.filter { !it.isSystem && it.type.name == type.name }
    val cents = MoneyExpression.evaluate(amount)?.let(MoneyExpression::toCents)
    val iv = interval.toIntOrNull()?.takeIf { it in 1..120 }
    val dom = if (frequency == RecurringFrequency.MONTHLY || frequency == RecurringFrequency.YEARLY) {
        day.toIntOrNull()?.takeIf { it in 1..31 }
    } else 1
    val moy = if (frequency == RecurringFrequency.YEARLY) month.toIntOrNull()?.takeIf { it in 1..12 } else 1
    val candidate = candidates.firstOrNull { it.id == categoryId }
    val account = accounts.firstOrNull { it.id == accountId }
    val now = LocalDateTime.now()
    val draft = if (cents != null && iv != null && dom != null && moy != null && candidate != null &&
        (accountId == null || account != null)
    ) RecurringTransaction(
        id = rule?.id ?: 0L, categoryId = candidate.id, accountId = accountId,
        amountCents = cents, type = type, description = description,
        frequency = frequency, interval = iv, dayOfMonth = dom, monthOfYear = moy, dayOfWeek = weekday,
        nextRunDate = computeRecurringNextRun(frequency, dom, iv, weekday, moy, now),
        isActive = rule?.isActive ?: true, createdAt = rule?.createdAt ?: now
    ) else null
    val preview = draft?.let {
        val sameSchedule = rule != null && rule.frequency == it.frequency && rule.interval == it.interval &&
            rule.dayOfMonth == it.dayOfMonth && rule.monthOfYear == it.monthOfYear && rule.dayOfWeek == it.dayOfWeek
        when {
            sameSchedule -> rule?.nextRunDate
            rule != null && !it.nextRunDate.isAfter(now) -> nextRecurringOccurrence(it.nextRunDate, it)
            else -> it.nextRunDate
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (rule == null) "添加周期规则" else "编辑周期规则") },
        text = {
            Column(
                Modifier.fillMaxWidth().heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(TransactionType.EXPENSE, TransactionType.INCOME).forEach { option ->
                        FilterChip(type == option, {
                            if (type != option) categoryId = null
                            type = option
                        }, label = { Text(if (option == TransactionType.EXPENSE) "支出" else "收入") })
                    }
                }
                OutlinedTextField(amount, { amount = it.take(128) }, label = { Text("金额") },
                    isError = amount.isNotEmpty() && cents == null, singleLine = true)
                if (amount.isNotEmpty() && cents == null) Text("请输入有效金额（至少 ¥0.01）", color = MaterialTheme.colorScheme.error)
                OutlinedTextField(description, { description = it.take(100) }, label = { Text("备注") }, singleLine = true)
                RuleOptions("分类", candidate?.name ?: "请选择", candidates, { it.name }) { categoryId = it.id }
                RuleOptions("账户", account?.name ?: if (accountId == null) "默认账户" else "请选择",
                    listOf<Account?>(null) + accounts, { it?.name ?: "默认账户" }) { accountId = it?.id }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    RecurringFrequency.entries.forEach { option ->
                        FilterChip(frequency == option, { frequency = option }, label = { Text(option.label()) })
                    }
                }
                OutlinedTextField(interval, { interval = it.take(3) }, label = { Text("周期间隔（1–120）") },
                    isError = iv == null, singleLine = true)
                if (frequency == RecurringFrequency.WEEKLY) {
                    val labels = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
                    RuleOptions("执行日", labels[weekday.coerceIn(1, 7) - 1], (1..7).toList(), { labels[it - 1] }) { weekday = it }
                }
                if (frequency == RecurringFrequency.MONTHLY || frequency == RecurringFrequency.YEARLY) {
                    OutlinedTextField(day, { day = it.take(2) }, label = { Text("日期（1–31）") }, isError = dom == null, singleLine = true)
                }
                if (frequency == RecurringFrequency.YEARLY) {
                    OutlinedTextField(month, { month = it.take(2) }, label = { Text("月份（1–12）") }, isError = moy == null, singleLine = true)
                }
                preview?.let { Text("下次入账日：${it.format(DateTimeFormatter.ISO_LOCAL_DATE)}") }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            Button(enabled = draft != null && !working, onClick = { draft?.let(onSave) }) { Text(if (working) "保存中…" else "保存") }
        },
        dismissButton = { TextButton(enabled = !working, onClick = onDismiss) { Text("取消") } }
    )
}

@Composable
private fun <T> RuleOptions(label: String, selected: String, items: List<T>, name: (T) -> String, onSelect: (T) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(enabled = items.isNotEmpty(), onClick = { expanded = true }) { Text("$label：$selected") }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            items.forEach { item ->
                DropdownMenuItem(text = { Text(name(item)) }, onClick = { onSelect(item); expanded = false })
            }
        }
    }
}

private fun RecurringFrequency.label() = when (this) {
    RecurringFrequency.DAILY -> "每天"
    RecurringFrequency.WEEKLY -> "每周"
    RecurringFrequency.MONTHLY -> "每月"
    RecurringFrequency.YEARLY -> "每年"
}
