package com.example.jianji.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow
import com.example.jianji.data.*

@Dao
interface BudgetDao {
    @Query("SELECT * FROM budgets WHERE year = :year AND month = :month")
    suspend fun getForMonth(year: Int, month: Int): List<Budget>

    @Query("SELECT * FROM budgets WHERE year = :year AND period = 'YEARLY'")
    suspend fun getForYear(year: Int): List<Budget>

    @Query("SELECT * FROM budgets WHERE categoryId = :categoryId AND year = :year AND month = :month ORDER BY id DESC LIMIT 1")
    suspend fun getCategoryBudget(categoryId: Long, year: Int, month: Int): Budget?

    @Query("SELECT * FROM budgets WHERE categoryId IS NULL AND year = :year AND month = :month AND period = 'MONTHLY' ORDER BY id DESC LIMIT 1")
    suspend fun getTotalBudget(year: Int, month: Int): Budget?

    @Query("SELECT * FROM budgets WHERE categoryId IS NULL AND year = :year AND month = :month AND period = 'MONTHLY' ORDER BY id DESC LIMIT 1")
    fun observeTotalBudget(year: Int, month: Int): Flow<Budget?>

    @Query("SELECT * FROM budgets")
    suspend fun getAll(): List<Budget>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(budget: Budget): Long

    @Insert
    suspend fun insertAll(budgets: List<Budget>): List<Long>

    @Update
    suspend fun update(budget: Budget)

    @Delete
    suspend fun delete(budget: Budget)

    @Query("DELETE FROM budgets WHERE categoryId IS :categoryId AND year = :year AND month = :month AND period = :period")
    suspend fun deleteScope(categoryId: Long?, year: Int, month: Int, period: BudgetPeriod)

    @Query("DELETE FROM budgets")
    suspend fun deleteAll()

    @Query("""
        SELECT * FROM budgets WHERE categoryId IS :categoryId AND year = :year
        AND month = :month AND period = :period ORDER BY id DESC LIMIT 1
    """)
    suspend fun getLatestBudget(categoryId: Long?, year: Int, month: Int, period: BudgetPeriod): Budget?

    // 原子化 upsert：避免 TOCTOU 竞态（检查与插入之间的并发冲突）
    @androidx.room.Transaction
    suspend fun upsertBudget(budget: Budget) {
        val existing = getLatestBudget(budget.categoryId, budget.year, budget.month, budget.period)
        if (existing != null) {
            update(budget.copy(id = existing.id))
        } else {
            insert(budget)
        }
    }
}
