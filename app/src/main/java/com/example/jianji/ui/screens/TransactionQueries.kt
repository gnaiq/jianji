package com.example.jianji.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.jianji.data.Transaction
import com.example.jianji.data.TransactionType
import com.example.jianji.ui.viewmodel.TransactionViewModel
import java.time.LocalDateTime
import kotlinx.coroutines.flow.map

@Composable
internal fun TransactionViewModel.collectTransactionsInRange(
    start: LocalDateTime,
    end: LocalDateTime
): List<Transaction> = key(start, end) {
    val flow = remember(this, start, end) { transactionsInRange(start, end) }
    flow.collectAsStateWithLifecycle(initialValue = emptyList()).value
}

@Composable
internal fun TransactionViewModel.collectTransactionsInRangeOrNull(
    start: LocalDateTime,
    end: LocalDateTime
): List<Transaction>? = key(start, end) {
    val flow = remember(this, start, end) { transactionsInRange(start, end).map<List<Transaction>, List<Transaction>?> { it } }
    flow.collectAsStateWithLifecycle(initialValue = null).value
}

internal fun List<Transaction>.sumCentsByType(type: TransactionType): Long =
    sumOf { if (it.type == type && it.deletedAt == null) it.amountCents else 0L }

internal fun List<Transaction>.sumByType(type: TransactionType): Double =
    sumCentsByType(type) / 100.0
