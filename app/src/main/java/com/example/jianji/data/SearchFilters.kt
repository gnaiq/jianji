package com.example.jianji.data

import androidx.sqlite.db.SimpleSQLiteQuery
import java.time.LocalDateTime

/**
 * 历史/搜索的多维过滤条件（§1 P1 搜索过滤增强）。
 * 全部字段可选：null / 空串 表示「不限制该维度」。
 */
data class SearchFilters(
    val text: String = "",
    val type: TransactionType? = null,
    val accountId: Long? = null,
    val minAmount: Double? = null,
    val maxAmount: Double? = null,
    // 日期区间语义 [startDate, endDate)，与现有 date 范围查询一致
    val startDate: LocalDateTime? = null,
    val endDate: LocalDateTime? = null,
    // 多选分类过滤：非空时只保留命中所选分类之一的交易
    val selectedCategories: Set<Long> = emptySet(),
    // 多选标签过滤：非空时只保留命中全部所选标签的交易（AND 语义）
    val selectedTags: Set<Long> = emptySet(),
    val cashFlowOnly: Boolean = false
) {
    val isEmpty: Boolean
        get() = text.isBlank() && type == null && accountId == null &&
                minAmount == null && maxAmount == null &&
                startDate == null && endDate == null &&
                selectedCategories.isEmpty() && selectedTags.isEmpty() && !cashFlowOnly
}

/**
 * 在内存列表上应用 [SearchFilters]（复用已加载的全量交易，避免重复查询）。
 * - text：匹配描述或分类名（忽略大小写）
 * - type / accountId：精确匹配
 * - minAmount / maxAmount：金额闭区间
 * - startDate / endDate：日期半开区间 [start, end)
 * 结果按 date DESC 排序，与原列表展示顺序一致。
 */
fun List<Transaction>.applySearchFilters(
    filters: SearchFilters,
    categoryMap: Map<Long, Category>,
    transactionTagMap: Map<Long, List<Long>> = emptyMap()
): List<Transaction> {
    return filter { tx ->
        if (filters.text.isNotBlank()) {
            val catName = categoryMap[tx.categoryId]?.name
            val hit = catName?.contains(filters.text, ignoreCase = true) == true ||
                    tx.description.contains(filters.text, ignoreCase = true)
            if (!hit) return@filter false
        }
        if (filters.type != null && tx.type != filters.type) return@filter false
        if (filters.cashFlowOnly && tx.type == TransactionType.TRANSFER) return@filter false
        if (filters.accountId != null && !tx.matchesAccount(filters.accountId)) return@filter false
        if (filters.selectedCategories.isNotEmpty() && tx.categoryId !in filters.selectedCategories) return@filter false
        // 多选标签过滤：AND 语义（交易必须命中全部选中标签）
        if (filters.selectedTags.isNotEmpty()) {
            val txTags = transactionTagMap[tx.id] ?: emptyList()
            if (!filters.selectedTags.all { it in txTags }) return@filter false
        }
        if (filters.minAmount != null && (tx.amountCents / 100.0) < filters.minAmount) return@filter false
        if (filters.maxAmount != null && (tx.amountCents / 100.0) > filters.maxAmount) return@filter false
        if (filters.startDate != null && tx.date < filters.startDate) return@filter false
        if (filters.endDate != null && tx.date >= filters.endDate) return@filter false
        true
    }.sortedByDescending { it.date }
}


internal fun Transaction.matchesAccount(id: Long): Boolean =
    accountId == id || (type == TransactionType.TRANSFER && toAccountId == id)

data class HistoryTotals(val count: Int, val expenseCents: Long, val incomeCents: Long)

internal fun SearchFilters.toHistoryQuery(totals: Boolean = false): SimpleSQLiteQuery {
    val predicates = mutableListOf("t.deleted_at IS NULL")
    val args = mutableListOf<Any>()
    fun filter(predicate: String, value: Any?) {
        if (value != null) {
            predicates.add(predicate)
            args.add(value)
        }
    }

    if (text.isNotBlank()) {
        predicates.add("(t.description GLOB ? OR c.name GLOB ?)")
        val pattern = text.toSearchPattern()
        args.add(pattern)
        args.add(pattern)
    }
    filter("t.type = ?", type?.name)
    if (cashFlowOnly) predicates.add("t.type <> 'TRANSFER'")
    accountId?.let { id ->
        predicates.add("(t.accountId = ? OR (t.type = 'TRANSFER' AND t.toAccountId = ?))")
        args.add(id)
        args.add(id)
    }
    filter("t.amount_cents / 100.0 >= ?", minAmount?.takeUnless { it.isNaN() })
    filter("t.amount_cents / 100.0 <= ?", maxAmount?.takeUnless { it.isNaN() })
    val converters = Converters()
    filter("t.date >= ?", converters.fromLocalDateTime(startDate))
    filter("t.date < ?", converters.fromLocalDateTime(endDate))
    if (selectedCategories.isNotEmpty()) {
        predicates.add("t.categoryId IN (${selectedCategories.joinToString { "?" }})")
        args.addAll(selectedCategories)
    }
    if (selectedTags.isNotEmpty()) {
        predicates.add(
            "(SELECT COUNT(DISTINCT ref.tagId) FROM transaction_tags ref WHERE ref.transactionId = t.id " +
                "AND ref.tagId IN (${selectedTags.joinToString { "?" }})) = ?"
        )
        args.addAll(selectedTags)
        args.add(selectedTags.size)
    }
    val categoryJoin = if (text.isNotBlank()) " LEFT JOIN categories c ON c.id = t.categoryId" else ""
    val projection = if (totals) {
        "COUNT(*) AS count, " +
            "COALESCE(SUM(CASE WHEN t.type = 'EXPENSE' THEN t.amount_cents ELSE 0 END), 0) AS expenseCents, " +
            "COALESCE(SUM(CASE WHEN t.type = 'INCOME' THEN t.amount_cents ELSE 0 END), 0) AS incomeCents"
    } else "t.*"
    val order = if (totals) "" else " ORDER BY t.date DESC, t.id DESC"
    return SimpleSQLiteQuery(
        "SELECT $projection FROM transactions t$categoryJoin WHERE ${predicates.joinToString(" AND ")}$order",
        args.toTypedArray()
    )
}


// Match Kotlin's case-insensitive char comparison while keeping wildcard characters literal.
private val caseVariants by lazy {
    val variants = mutableMapOf<Char, MutableSet<Char>>()
    for (character in Char.MIN_VALUE..Char.MAX_VALUE) {
        val folded = character.uppercaseChar().lowercaseChar()
        if (character != folded) variants.getOrPut(folded) { linkedSetOf(folded) }.add(character)
    }
    variants
}

internal fun String.toSearchPattern(): String = buildString {
    append('*')
    for (character in this@toSearchPattern) {
        val variants = caseVariants[character.uppercaseChar().lowercaseChar()]
        when {
            variants != null -> {
                append('[')
                variants.forEach { append(it) }
                append(']')
            }
            character in "[*?" -> append("[$character]")
            else -> append(character)
        }
    }
    append('*')
}
