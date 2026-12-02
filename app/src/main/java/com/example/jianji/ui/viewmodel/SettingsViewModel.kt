package com.example.jianji.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import com.example.jianji.data.*
import com.example.jianji.core.backup.AutoBackup
import com.example.jianji.core.common.MoneyExpression
import com.example.jianji.core.common.computeRecurringNextRun
import com.example.jianji.core.common.nextRecurringOccurrence
import com.example.jianji.data.RecurringWork
import java.time.LocalDateTime
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 设置与工具 ViewModel：模板管理、周期交易、备份、清除数据。
 */
class SettingsViewModel(
    application: Application,
    private val templateRepo: QuickTemplateRepository,
    private val recurringRepo: RecurringTransactionRepository,
    private val transactionRepository: TransactionRepository,
    private val categoryRepo: CategoryRepository,
    private val accountRepo: AccountRepository,
    private val budgetRepo: BudgetRepository,
    private val tagRepo: TagRepository,
    private val database: JianjiDatabase
) : AndroidViewModel(application) {

    private val clearing = AtomicBoolean(false)

    val allTemplates: StateFlow<List<QuickTemplate>> = templateRepo.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recurringTransactions: StateFlow<List<RecurringTransaction>> = recurringRepo.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // -- Templates --
    suspend fun addTemplate(template: QuickTemplate) = database.withTransaction {
        validateRule(template.categoryId, template.type, template.amountCents, template.accountId)
        templateRepo.insert(template)
    }

    fun deleteTemplate(template: QuickTemplate) {
        viewModelScope.launch { templateRepo.delete(template) }
    }

    fun useTemplate(templateId: Long) {
        viewModelScope.launch { templateRepo.incrementUseCount(templateId) }
    }

    fun deleteAllTemplates() {
        viewModelScope.launch { templateRepo.deleteAll() }
    }

    // -- Recurring --
    suspend fun saveRecurring(rule: RecurringTransaction) {
        database.withTransaction {
            validateRule(rule.categoryId, rule.type, rule.amountCents, rule.accountId)
            require(rule.interval in 1..120 && rule.dayOfMonth in 1..31 &&
                rule.monthOfYear in 1..12 && rule.dayOfWeek in 1..7) { "周期设置无效" }

            if (rule.id == 0L) {
                recurringRepo.insert(rule.copy(nextRunDate = nextDate(rule, LocalDateTime.now(), allowToday = true)))
            } else {
                val current = requireNotNull(recurringRepo.getById(rule.id)) { "该周期规则已不存在" }
                val sameSchedule = current.frequency == rule.frequency && current.interval == rule.interval &&
                    current.dayOfMonth == rule.dayOfMonth && current.monthOfYear == rule.monthOfYear &&
                    current.dayOfWeek == rule.dayOfWeek
                val nextRun = if (sameSchedule) current.nextRunDate
                    else nextDate(rule, LocalDateTime.now(), allowToday = false)
                recurringRepo.update(rule.copy(nextRunDate = nextRun, isActive = current.isActive, createdAt = current.createdAt))
            }
        }
        RecurringWork.runSoon(getApplication())
    }

    suspend fun setRecurringActive(id: Long, active: Boolean) {
        database.withTransaction {
            val rule = requireNotNull(recurringRepo.getById(id)) { "该周期规则已不存在" }
            if (active != rule.isActive) {
                if (active) validateRule(rule.categoryId, rule.type, rule.amountCents, rule.accountId)
                val next = if (active) nextDate(rule, LocalDateTime.now(), allowToday = false) else rule.nextRunDate
                recurringRepo.update(rule.copy(isActive = active, nextRunDate = next))
            }
        }
        if (active) RecurringWork.runSoon(getApplication())
    }

    suspend fun deleteRecurring(rule: RecurringTransaction) = recurringRepo.delete(rule)

    private fun nextDate(rule: RecurringTransaction, now: LocalDateTime, allowToday: Boolean): LocalDateTime {
        val first = computeRecurringNextRun(rule.frequency, rule.dayOfMonth, rule.interval, rule.dayOfWeek, rule.monthOfYear, now)
        return if (!allowToday && !first.isAfter(now)) nextRecurringOccurrence(first, rule) else first
    }

    private suspend fun validateRule(categoryId: Long, type: TransactionType, cents: Long, accountId: Long?) {
        require(cents in 1..MoneyExpression.MAX_CENTS) { "金额超出可记账范围" }
        require(type != TransactionType.TRANSFER) { "请选择收入或支出" }
        val category = database.categoryDao().getById(categoryId)
        require(category != null && !category.isSystem && category.type.name == type.name) {
            "请选择和收支类型一致的分类"
        }
        require(accountId == null || database.accountDao().getById(accountId) != null) { "所选账户已不存在" }
    }

    fun deleteAllRecurring() {
        viewModelScope.launch { recurringRepo.deleteAll() }
    }

    // -- Clear all data --
    /**
     * 清除全部业务数据并重置为默认分类/账户。
     *
     * 两个关键约束：
     *  1. 全部操作在**单一协程 + 单一 Room 事务**内顺序执行。历史实现由 UI 层并列调用
     *     8 个 ViewModel 方法（各自 viewModelScope.launch），Room 的查询线程池会并发调度它们，
     *     seedDefaults() 内的 getCount()/getAll() 与 deleteAll() 之间没有 happens-before 关系，
     *     WAL 模式下极易读到删除前的旧快照 → 守卫直接 return，清完数据后一条默认分类都不补种，
     *     用户将无法记任何一笔账。放进同一事务后，seedDefaults 能看到本事务内未提交的 DELETE。
     *  2. 标签表必须一并清空（历史实现遗漏），否则 transaction_tags 虽被 CASCADE 清理，
     *     标签本体仍全量残留。
     *
     * 破坏性操作前先落一份「操作前快照」备份，该文件不参与自动备份轮转，给误操作留后悔药。
     */
    fun clearAllData(onResult: (String?) -> Unit) {
        if (!clearing.compareAndSet(false, true)) return
        viewModelScope.launch {
            val error = try {
                performClear()
                null
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                e.message ?: "清除失败，原账本已保留"
            } finally {
                clearing.set(false)
            }
            onResult(error)
        }
    }

    /**
     * 实际清除逻辑（单 Room 事务），抽离为 suspend 以便单测直接调用，
     * 避免依赖 viewModelScope 的调度，测试可确定性地等待完成。
     */
    internal suspend fun performClear(
        snapshot: suspend () -> Unit = { AutoBackup.snapshotBeforeDestructive(getApplication(), "清除数据前") }
    ) {
        database.withTransaction {
            snapshot()
            transactionRepository.deleteAll()
            budgetRepo.deleteAll()
            categoryRepo.deleteAll()
            templateRepo.deleteAll()
            recurringRepo.deleteAll()
            accountRepo.deleteAll()
            tagRepo.deleteAll()
            categoryRepo.seedDefaults()
            accountRepo.seedDefaults()
        }
    }
}