package com.example.jianji.core.io

import com.example.jianji.data.Transaction
import com.example.jianji.data.TransactionType
import java.time.LocalDateTime
import org.apache.commons.csv.CSVFormat
import org.junit.Assert.assertEquals
import org.junit.Test

class TransactionExportTest {
    @Test
    fun csvPreservesCommasQuotesNewlinesAndCents() {
        val description = "午餐,饮料\n备注=\"已对账\""
        val transaction = Transaction(
            id = 1, categoryId = 2, amountCents = 49, date = LocalDateTime.of(2026, 4, 1, 12, 0),
            type = TransactionType.EXPENSE, description = description
        )
        CSVFormat.DEFAULT.parse(transactionCsv(listOf(transaction)).reader()).use { parser ->
            val records = parser.records
            assertEquals(2, records.size)
            assertEquals(6, records[1].size())
            assertEquals("0.49", records[1][4])
            assertEquals(description, records[1][5])
        }
    }

    @Test
    fun exportDistinguishesAllTransactionTypes() {
        assertEquals("支出", transactionExportType(TransactionType.EXPENSE))
        assertEquals("收入", transactionExportType(TransactionType.INCOME))
        assertEquals("转账", transactionExportType(TransactionType.TRANSFER))
    }
}
