package com.example.jianji.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow
import com.example.jianji.data.*

@Dao
interface RecurringTransactionDao {
    @Query("SELECT EXISTS(SELECT 1 FROM recurring_transactions WHERE isActive = 1)")
    fun observeHasActive(): Flow<Boolean>

    @Query("SELECT * FROM recurring_transactions WHERE isActive = 1 ORDER BY nextRunDate ASC")
    suspend fun getActive(): List<RecurringTransaction>

    @Query("SELECT * FROM recurring_transactions ORDER BY nextRunDate ASC")
    fun observeAll(): Flow<List<RecurringTransaction>>

    @Query("SELECT * FROM recurring_transactions ORDER BY nextRunDate ASC")
    suspend fun getAll(): List<RecurringTransaction>

    @Query("SELECT * FROM recurring_transactions WHERE id = :id")
    suspend fun getById(id: Long): RecurringTransaction?

    @Query("SELECT * FROM recurring_transactions WHERE nextRunDate <= :now AND isActive = 1")
    suspend fun getDue(now: java.time.LocalDateTime): List<RecurringTransaction>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(tx: RecurringTransaction): Long

    @Insert
    suspend fun insertAll(transactions: List<RecurringTransaction>): List<Long>

    @Update
    suspend fun update(tx: RecurringTransaction)

    @Delete
    suspend fun delete(tx: RecurringTransaction)

    @Query("DELETE FROM recurring_transactions")
    suspend fun deleteAll()
}
