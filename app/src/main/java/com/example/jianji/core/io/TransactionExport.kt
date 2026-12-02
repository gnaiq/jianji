package com.example.jianji.core.io

import com.example.jianji.core.common.MoneyExpression
import com.example.jianji.data.Transaction
import com.example.jianji.data.TransactionType
import org.apache.commons.csv.CSVFormat
import org.apache.commons.csv.CSVPrinter

internal fun transactionExportType(type: TransactionType): String = when (type) {
    TransactionType.EXPENSE -> "支出"
    TransactionType.INCOME -> "收入"
    TransactionType.TRANSFER -> "转账"
}

internal fun transactionCsv(transactions: List<Transaction>): String = buildString {
    CSVPrinter(this, CSVFormat.DEFAULT).use { writer ->
        writer.printRecord("ID", "日期", "类型", "分类ID", "金额", "描述")
        transactions.sortedByDescending { it.date }.forEach { tx ->
            val description = tx.description
            val safeDescription = if (description.trimStart().firstOrNull() in setOf('=', '+', '-', '@')) {
                "'$description"
            } else description
            writer.printRecord(
                tx.id, tx.date, tx.type.name, tx.categoryId,
                MoneyExpression.formatCents(tx.amountCents), safeDescription
            )
        }
    }
}
