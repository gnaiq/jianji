package com.example.jianji.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.jianji.data.Category
import com.example.jianji.ui.components.BentoCard
import com.example.jianji.ui.components.LedgerButton
import com.example.jianji.ui.components.LedgerButtonStyle
import com.example.jianji.ui.components.ledgerRefresh
import com.example.jianji.ui.components.formatTransactionAmount
import com.example.jianji.ui.viewmodel.TransactionViewModel
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import timber.log.Timber

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecycleBinScreen(
    transactionVM: TransactionViewModel,
    categories: List<Category> = emptyList(),
    onFeedback: (String) -> Unit = {},
    onBack: () -> Unit = {}
) {
    val deleted by transactionVM.deletedTransactions.collectAsStateWithLifecycle()
    val categoryMap = remember(categories) { categories.associateBy { it.id } }
    var pending by remember { mutableStateOf<List<Long>>(emptyList()) }
    var working by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun act(action: suspend () -> String) {
        if (working) return
        working = true
        scope.launch {
            try {
                onFeedback(action())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.w(e, "回收站操作失败")
                onFeedback("操作失败，请重试")
            } finally {
                working = false
            }
        }
    }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回") }
                Text("回收站", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
            LedgerButton(
                onClick = { pending = deleted.map { it.id } },
                enabled = deleted.isNotEmpty() && !working,
                style = LedgerButtonStyle.Danger
            ) { Text("永久清空") }
        }

        if (deleted.isEmpty()) {
            Text("回收站为空", color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(deleted, key = { it.id }) { tx ->
                    BentoCard {
                        val category = categoryMap[tx.categoryId]
                        Text(tx.description.ifBlank { category?.name ?: "未分类" }, fontWeight = FontWeight.Medium)
                        Text("${tx.date.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))} · ${formatTransactionAmount(tx.amountCents, tx.type)}",
                            style = MaterialTheme.typography.bodySmall)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            LedgerButton(
                                onClick = {
                                    act {
                                        transactionVM.restoreTransaction(tx.id)
                                        "流水已恢复"
                                    }
                                },
                                enabled = !working,
                                style = LedgerButtonStyle.Tonal
                            ) { Text("恢复") }
                            LedgerButton(
                                onClick = { pending = listOf(tx.id) },
                                enabled = !working,
                                style = LedgerButtonStyle.Text
                            ) { Text("永久删除", color = MaterialTheme.colorScheme.error) }
                        }
                    }
                }
            }
        }
    }

    if (pending.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { pending = emptyList() },
            modifier = Modifier.ledgerRefresh(Unit),
            title = { Text("永久删除流水？") },
            text = { Text("将永久删除 ${pending.size} 笔流水，此操作无法撤销。") },
            confirmButton = {
                LedgerButton(
                    onClick = {
                        val ids = pending
                        pending = emptyList()
                        act { "已永久删除 ${transactionVM.purgeConfirmedDeleted(ids)} 笔流水" }
                    },
                    style = LedgerButtonStyle.Danger
                ) { Text("永久删除 ${pending.size} 笔") }
            },
            dismissButton = {
                LedgerButton(onClick = { pending = emptyList() }, style = LedgerButtonStyle.Outlined) { Text("取消") }
            }
        )
    }
}
