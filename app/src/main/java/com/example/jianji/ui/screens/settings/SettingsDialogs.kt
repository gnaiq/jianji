package com.example.jianji.ui.screens.settings

import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import kotlinx.coroutines.CancellationException
import com.example.jianji.core.common.MoneyExpression
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.jianji.data.*
import com.example.jianji.ui.viewmodel.AccountViewModel
import com.example.jianji.ui.viewmodel.BudgetViewModel
import com.example.jianji.ui.viewmodel.SettingsViewModel
import com.example.jianji.core.common.AppPrefs
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.YearMonth
import java.time.format.DateTimeFormatter

/**
 * 设置页各功能弹窗（预算/账户/模板/周期交易/年度海报）。
 * 从 SettingsScreen.kt 纯搬移，函数签名、逻辑、状态提升方式均未改动。
 */

// ======== Budget Dialog ========
@Composable
fun BudgetSettingsDialog(
    budgetVM: BudgetViewModel?,
    month: YearMonth = YearMonth.now(),
    categories: List<Category> = emptyList(),
    manageAllBudgets: Boolean = false,
    onDismiss: () -> Unit
) {
    var selectedMonth by remember(month) { mutableStateOf(month) }
    var period by remember { mutableStateOf(BudgetPeriod.MONTHLY) }
    var categoryId by remember { mutableStateOf<Long?>(null) }
    val budgetMonth = if (period == BudgetPeriod.YEARLY) 0 else selectedMonth.monthValue
    val budgetYear = selectedMonth.year
    var categoriesOpen by remember { mutableStateOf(false) }
    var currentBudget by remember(categoryId, budgetYear, budgetMonth, period) { mutableStateOf<Budget?>(null) }
    var budgetAmount by remember(categoryId, budgetYear, budgetMonth, period) { mutableStateOf("") }
    var ready by remember(categoryId, budgetYear, budgetMonth, period) { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var error by remember(categoryId, budgetYear, budgetMonth, period) { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    var budgetProgress by remember(categoryId, budgetYear, budgetMonth, period) { mutableStateOf<BudgetProgress?>(null) }

    LaunchedEffect(budgetVM, categoryId, budgetYear, budgetMonth, period) {
        try {
            currentBudget = budgetVM?.getBudget(categoryId, budgetYear, budgetMonth, period)
            budgetAmount = currentBudget?.amountCents?.let(MoneyExpression::formatCents).orEmpty()
            ready = budgetVM != null
            budgetProgress = currentBudget?.let { budgetVM?.getBudgetProgress(it) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = "读取预算失败，请重新打开"
        }
    }

    fun writeBudget(operation: suspend () -> Unit) {
        if (!ready || saving) return
        saving = true
        error = null
        scope.launch {
            try {
                operation()
                onDismiss()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = "保存预算设置失败，请重试"
            } finally {
                saving = false
            }
        }
    }

    val amountCents = budgetAmount.toBigDecimalOrNull()?.let { amount ->
        runCatching { amount.movePointRight(2).longValueExact() }.getOrNull()?.takeIf { it > 0L }
    }
    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text("预算设置") },
        text = {
            Column(Modifier.heightIn(max = 430.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (manageAllBudgets) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(period == BudgetPeriod.MONTHLY, { period = BudgetPeriod.MONTHLY },
                            enabled = !saving, label = { Text("月度") })
                        FilterChip(period == BudgetPeriod.YEARLY, { period = BudgetPeriod.YEARLY },
                            enabled = !saving, label = { Text("年度") })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(enabled = !saving && budgetYear > 1900, onClick = {
                            selectedMonth = if (period == BudgetPeriod.YEARLY) selectedMonth.minusYears(1) else selectedMonth.minusMonths(1)
                        }) { Text("上一期") }
                        Text(if (period == BudgetPeriod.YEARLY) "${budgetYear}年" else "${budgetYear}年${budgetMonth}月")
                        TextButton(enabled = !saving && budgetYear < 9999, onClick = {
                            selectedMonth = if (period == BudgetPeriod.YEARLY) selectedMonth.plusYears(1) else selectedMonth.plusMonths(1)
                        }) { Text("下一期") }
                    }
                    Box {
                        OutlinedButton(enabled = !saving, onClick = { categoriesOpen = true }) {
                            Text(categories.firstOrNull { it.id == categoryId }?.name ?: "总预算")
                        }
                        DropdownMenu(expanded = categoriesOpen, onDismissRequest = { categoriesOpen = false }) {
                            DropdownMenuItem(text = { Text("总预算") }, onClick = { categoryId = null; categoriesOpen = false })
                            categories.filter { !it.isSystem && it.type == CategoryType.EXPENSE }.forEach { category ->
                                DropdownMenuItem(text = { Text(category.name) }, onClick = { categoryId = category.id; categoriesOpen = false })
                            }
                        }
                    }
                    budgetProgress?.let { progress -> Text("已支出 ${com.example.jianji.ui.components.formatCurrency(progress.spent)}") }
                } else {
                    Text("${budgetYear}年${budgetMonth}月")
                }
                OutlinedTextField(
                    value = budgetAmount,
                    onValueChange = { if (it.length <= 21 && it.matches(Regex("[0-9]*[.]?[0-9]{0,2}"))) budgetAmount = it },
                    label = { Text("预算金额") },
                    isError = budgetAmount.isNotEmpty() && amountCents == null,
                    supportingText = if (budgetAmount.isNotEmpty() && amountCents == null) {
                        { Text("请输入有效的正数金额") }
                    } else null,
                    enabled = ready && !saving,
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true
                )
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            Button(
                enabled = ready && !saving && amountCents != null,
                onClick = {
                    val cents = amountCents ?: return@Button
                    writeBudget {
                        requireNotNull(budgetVM).setBudget(
                            Budget(categoryId = categoryId, amountCents = cents, period = period, year = budgetYear, month = budgetMonth)
                        )
                    }
                }
            ) { Text(if (saving) "正在保存…" else "保存") }
        },
        dismissButton = {
            Row {
                currentBudget?.let { budget ->
                    TextButton(enabled = !saving, onClick = {
                        writeBudget { requireNotNull(budgetVM).deleteBudget(budget) }
                    }) { Text("删除预算", color = MaterialTheme.colorScheme.error) }
                }
                TextButton(onClick = onDismiss, enabled = !saving) { Text("取消") }
            }
        }
    )
}

// ======== Account Dialog ========
@Composable
fun AccountManagementDialog(accounts: List<Account>, accountVM: AccountViewModel?, onDismiss: () -> Unit, accountBalances: Map<Long, Double> = emptyMap()) {
    var showAdd by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var newIcon by remember { mutableStateOf("💳") }
    var pendingDelete by remember { mutableStateOf<Account?>(null) }
    var editing by remember { mutableStateOf<Account?>(null) }
    var deleting by remember { mutableStateOf(false) }
    var deleteError by remember { mutableStateOf<String?>(null) }
    val accountScope = rememberCoroutineScope()
    val accountScroll = rememberScrollState()
    LaunchedEffect(showAdd, accounts.size) {
        if (showAdd) accountScroll.scrollTo(accountScroll.maxValue)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("账户管理") },
        text = {
            Column(modifier = Modifier.fillMaxWidth().heightIn(max = 400.dp).verticalScroll(accountScroll), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                accounts.forEach { acc ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = if (acc.isDefault) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surface
                        )
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(acc.icon, style = MaterialTheme.typography.bodyLarge)
                                Column {
                                    Text(acc.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold,
                                    modifier = Modifier.clickable {
                                        editing = acc
                                        newName = acc.name
                                        newIcon = acc.icon
                                        showAdd = true
                                    })
                                    Text("余额 ¥%.2f".format(accountBalances[acc.id] ?: 0.0), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                                    if (acc.isDefault) Text("默认", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                TextButton(onClick = {
                                    editing = acc
                                    newName = acc.name
                                    newIcon = acc.icon
                                    showAdd = true
                                }) { Text("编辑") }
                                if (!acc.isDefault) {
                                    TextButton(onClick = { accountVM?.setDefaultAccount(acc.id) }) { Text("默认") }
                                }
                                if (accounts.size > 1 && !acc.isDefault) {
                                    TextButton(onClick = { deleteError = null; pendingDelete = acc },
                                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) { Text("删除") }
                                }
                            }
                        }
                    }
                }
                if (showAdd) {
                    OutlinedTextField(value = newName, onValueChange = { newName = it }, label = { Text("账户名称") },
                        modifier = Modifier.fillMaxWidth(), singleLine = true)
                    val iconOptions = listOf("💵","💬","🔵","🏦","💰","💳","🪙","📱","💲")
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        iconOptions.forEach { i ->
                            Text(i, modifier = Modifier.clickable { newIcon = i }, style = MaterialTheme.typography.headlineSmall)
                        }
                    }
                } else {
                    TextButton(onClick = {
                        editing = null
                        newName = ""
                        newIcon = "💳"
                        showAdd = true
                    }) { Text("+ 添加账户") }
                }
            }
        },
        confirmButton = {
            if (showAdd) {
                Button(onClick = {
                    val name = newName.trim()
                    if (name.isNotEmpty()) {
                        val account = editing
                        if (account == null) accountVM?.addAccount(name, newIcon)
                        else accountVM?.updateAccount(account.copy(name = name, icon = newIcon))
                        showAdd = false
                        editing = null
                    }
                }, enabled = newName.isNotBlank()) { Text(if (editing == null) "添加" else "保存修改") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("关闭") } }
    )

    if (pendingDelete != null) {
        AlertDialog(
            onDismissRequest = { if (!deleting) pendingDelete = null },
            title = { Text("删除账户") },
            text = { Text(deleteError ?: "只有未被流水、周期交易或模板使用的账户可删除。确认删除「${pendingDelete?.name}」？") },
            confirmButton = {
                TextButton(
                    enabled = !deleting && accountVM != null,
                    onClick = {
                        val account = pendingDelete ?: return@TextButton
                        deleting = true
                        accountScope.launch {
                            try {
                                accountVM?.deleteAccount(account)
                                pendingDelete = null
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                deleteError = (e as? IllegalArgumentException)?.message ?: "删除失败，请重试"
                            } finally {
                                deleting = false
                            }
                        }
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text("删除") }
            },
            dismissButton = { TextButton(enabled = !deleting, onClick = { pendingDelete = null }) { Text("取消") } }
        )
    }
}

// ======== Template Dialog ========
@Composable
fun TemplateManagementDialog(
    templates: List<QuickTemplate>,
    categories: List<Category>,
    settingsVM: SettingsViewModel?,
    onDismiss: () -> Unit
) {
    var showAdd by remember { mutableStateOf(false) }
    var tmpAmount by remember { mutableStateOf("") }
    var tmpDesc by remember { mutableStateOf("") }
    var tmpCatId by remember { mutableStateOf<Long?>(null) }
    var tmpType by remember { mutableStateOf(TransactionType.EXPENSE) }
    val tmpCt = if (tmpType == TransactionType.EXPENSE) CategoryType.EXPENSE else CategoryType.INCOME
    val filteredCats = categories.filter { it.type == tmpCt && !it.isSystem }
    val templateAmount = MoneyExpression.evaluate(tmpAmount)?.let(MoneyExpression::toCents)
    val templateCategory = filteredCats.firstOrNull { it.id == tmpCatId }
    var templateSaving by remember { mutableStateOf(false) }
    var templateError by remember { mutableStateOf<String?>(null) }
    val templateScope = rememberCoroutineScope()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("快捷模板") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 400.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (templates.isEmpty() && !showAdd) {
                    Text("暂无模板，点击下方按钮创建", style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
                }
                templates.forEach { t ->
                    val cat = categories.find { it.id == t.categoryId }
                    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(cat?.icon ?: "📁")
                                Column {
                                    Text(t.description.ifEmpty { cat?.name ?: "" }, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                                    Text("${if (t.type == TransactionType.EXPENSE) "-" else "+"}¥${"%.2f".format(t.amountCents / 100.0)} · 使用${t.useCount}次",
                                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
                                }
                            }
                            TextButton(onClick = { settingsVM?.deleteTemplate(t) },
                                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) { Text("删除") }
                        }
                    }
                }
                if (showAdd) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { if (tmpType != TransactionType.INCOME) tmpCatId = null; tmpType = TransactionType.INCOME }, modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (tmpType == TransactionType.INCOME) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surfaceVariant)) { Text("收入") }
                        Button(onClick = { if (tmpType != TransactionType.EXPENSE) tmpCatId = null; tmpType = TransactionType.EXPENSE }, modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (tmpType == TransactionType.EXPENSE) MaterialTheme.colorScheme.error
                                else MaterialTheme.colorScheme.surfaceVariant)) { Text("支出") }
                    }
                    OutlinedTextField(value = tmpAmount, onValueChange = { tmpAmount = it.take(128) },
                        isError = tmpAmount.isNotEmpty() && templateAmount == null,
                        label = { Text("金额") },
                        modifier = Modifier.fillMaxWidth(), singleLine = true)
                    OutlinedTextField(value = tmpDesc, onValueChange = { tmpDesc = it }, label = { Text("描述") },
                        modifier = Modifier.fillMaxWidth(), singleLine = true)
                    templateError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    Text("选择分类", style = MaterialTheme.typography.labelMedium)
                    LazyColumn(modifier = Modifier.heightIn(max = 150.dp)) {
                        items(filteredCats) { cat ->
                            Card(
                                modifier = Modifier.fillMaxWidth().clickable { tmpCatId = cat.id },
                                colors = CardDefaults.cardColors(
                                    containerColor = if (tmpCatId == cat.id) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surface
                                )
                            ) {
                                Text("${cat.icon} ${cat.name}", modifier = Modifier.padding(8.dp), style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                } else {
                    TextButton(onClick = { showAdd = true }) { Text("+ 创建模板") }
                }
            }
        },
        confirmButton = {
            if (showAdd) {
                Button(onClick = {
                    val cents = templateAmount ?: return@Button
                    val category = templateCategory ?: return@Button
                    val viewModel = settingsVM ?: return@Button
                    templateSaving = true
                    templateError = null
                    templateScope.launch {
                        try {
                            viewModel.addTemplate(QuickTemplate(categoryId = category.id, amountCents = cents, type = tmpType, description = tmpDesc))
                            showAdd = false
                            tmpAmount = ""
                            tmpDesc = ""
                            tmpCatId = null
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            templateError = (e as? IllegalArgumentException)?.message ?: "保存模板失败，请重试"
                        } finally {
                            templateSaving = false
                        }
                    }
                }, enabled = !templateSaving && templateAmount != null && templateCategory != null && settingsVM != null) {
                    Text(if (templateSaving) "保存中…" else "添加")
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("关闭") } }
    )
}

// ======== 备份加密口令设置（P6-1 收尾）========
/**
 * 设置/清除备份加密口令。
 * - 设置时二次确认输入，避免误输入（口令无法找回，见 backup-encryption-design.md §5）。
 * - 清除后备份恢复为明文（向下兼容旧备份恢复）。
 */
@Composable
fun BackupPassphraseDialog(
    initialSet: Boolean,
    onDismiss: () -> Unit,
    onSaved: () -> Unit,
    onCleared: () -> Unit
) {
    val context = LocalContext.current
    var pass by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initialSet) "修改/清除备份加密口令" else "设置备份加密口令") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "口令一旦遗忘，对应加密备份将永久无法恢复。请务必牢记口令。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
                OutlinedTextField(
                    value = pass, onValueChange = { pass = it; error = null },
                    label = { Text("加密口令") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = confirm, onValueChange = { confirm = it; error = null },
                    label = { Text("确认口令") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (error != null) {
                    Text(error!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                when {
                    pass.length < 4 -> error = "口令至少 4 位"
                    pass != confirm -> error = "两次输入不一致"
                    else -> {
                        AppPrefs.setBackupPassphrase(context, pass)
                        Toast.makeText(context, "备份加密口令已设置", Toast.LENGTH_SHORT).show()
                        onSaved()
                    }
                }
            }) { Text("设置口令") }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (initialSet) {
                    TextButton(onClick = {
                        AppPrefs.setBackupPassphrase(context, "")
                        Toast.makeText(context, "已清除口令，备份将恢复明文", Toast.LENGTH_SHORT).show()
                        onCleared()
                    }) { Text("清除口令") }
                }
                TextButton(onClick = onDismiss) { Text("取消") }
            }
        }
    )
}
