package com.example.jianji.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.jianji.data.Category
import com.example.jianji.data.Tag
import com.example.jianji.data.Transaction
import com.example.jianji.data.TransactionType
import com.example.jianji.ui.theme.LocalLedgerColors
import java.time.format.DateTimeFormatter

@Composable
fun TransactionItemCard(
    transaction: Transaction,
    category: Category? = null,
    accountName: String? = null,
    toAccountName: String? = null,
    tags: List<Tag> = emptyList(),
    onClick: (() -> Unit)? = null,
    onRequestDelete: (() -> Unit)? = null
) {
    val transfer = transaction.type == TransactionType.TRANSFER
    val accountLabel = if (transfer) {
        "${accountName ?: "未指定"} → ${toAccountName ?: "未指定"}"
    } else accountName
    var menuOpen by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.small
    ) {
        Row(Modifier.padding(start = 10.dp, end = if (onRequestDelete == null) 10.dp else 0.dp, top = 8.dp, bottom = 8.dp)) {
            Box(
                Modifier.align(Alignment.Top).size(36.dp).clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Text(if (transfer) "⇄" else category?.icon ?: "•", color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            Spacer(Modifier.width(8.dp))
            BoxWithConstraints(Modifier.weight(1f).align(Alignment.CenterVertically)) {
                val stackAmount = maxWidth < 220.dp || LocalDensity.current.fontScale > 1.2f
                val details: @Composable () -> Unit = {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            if (transfer) "转账" else category?.name ?: "未分类",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        listOfNotNull(accountLabel, transaction.description.takeIf(String::isNotBlank)).forEach { detail ->
                            Text(
                                detail,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (tags.isNotEmpty()) {
                            Row(
                                Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                tags.forEach { tag ->
                                    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.small) {
                                        Text(
                                            "${tag.icon} ${tag.name}",
                                            Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                if (stackAmount) {
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        details()
                        Box(Modifier.align(Alignment.End)) { TransactionAmount(transaction) }
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.weight(1f)) { details() }
                        TransactionAmount(transaction)
                    }
                }
            }
            if (onRequestDelete != null) {
                Box(Modifier.align(Alignment.CenterVertically)) {
                    IconButton(onClick = { menuOpen = true }) { Icon(Icons.Default.MoreVert, "更多交易操作") }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(text = { Text("删除") }, onClick = {
                            menuOpen = false
                            onRequestDelete()
                        })
                    }
                }
            }
        }
    }
}

@Composable
private fun TransactionAmount(transaction: Transaction) {
    val colors = LocalLedgerColors.current
    Column(horizontalAlignment = Alignment.End) {
        Text(
            formatTransactionAmount(transaction.amountCents, transaction.type),
            style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = AMOUNT_FONT_FEATURES),
            color = when (transaction.type) {
                TransactionType.INCOME -> colors.income
                TransactionType.EXPENSE -> colors.expense
                TransactionType.TRANSFER -> colors.transfer
            }
        )
        Text(
            transaction.date.format(DateTimeFormatter.ofPattern("HH:mm")),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
