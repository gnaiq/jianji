package com.example.jianji.data

import androidx.room.withTransaction
import com.example.jianji.core.common.nextRecurringOccurrence
import java.time.LocalDateTime
import kotlinx.coroutines.CancellationException
import timber.log.Timber

internal class RecurringTransactionProcessor(private val database: JianjiDatabase) {
    suspend fun processDue(now: LocalDateTime = LocalDateTime.now()) {
        val rules = database.recurringTransactionDao()
        for (due in rules.getDue(now)) {
            try {
                while (database.withTransaction { postBatch(due.id, now) }) {
                    // Each commit advances only past the occurrences written in that batch.
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.w(e, "周期交易处理失败，保留待处理日期")
            }
        }
    }

    private suspend fun postBatch(ruleId: Long, now: LocalDateTime): Boolean {
        val rules = database.recurringTransactionDao()
        val rule = rules.getById(ruleId) ?: return false
        if (!rule.isActive || rule.nextRunDate > now) return false
        check(rule.type != TransactionType.TRANSFER && rule.amountCents > 0)
        val category = requireNotNull(database.categoryDao().getById(rule.categoryId)) { "周期规则的分类已不存在" }
        require(!category.isSystem && category.type.name == rule.type.name) { "周期规则的分类与收支类型不一致" }
        val accounts = database.accountDao()
        val accountId = rule.accountId?.let { id ->
            requireNotNull(accounts.getById(id)) { "周期规则的账户已不存在" }.id
        } ?: accounts.getDefault()?.id
        val batch = ArrayList<Transaction>(BATCH_SIZE)
        var next = rule.nextRunDate
        while (next <= now && batch.size < BATCH_SIZE) {
            batch.add(
                Transaction(
                    categoryId = rule.categoryId,
                    amountCents = rule.amountCents,
                    type = rule.type,
                    description = rule.description,
                    accountId = accountId,
                    date = next
                )
            )
            next = nextRecurringOccurrence(next, rule)
        }
        database.transactionDao().insertAll(batch)
        rules.update(rule.copy(nextRunDate = next))
        return next <= now
    }

    private companion object {
        const val BATCH_SIZE = 250
    }
}
