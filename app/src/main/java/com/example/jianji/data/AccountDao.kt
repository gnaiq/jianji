package com.example.jianji.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow
import com.example.jianji.data.*

@Dao
interface AccountDao {
    @Query("SELECT * FROM accounts ORDER BY isDefault DESC, id ASC")
    suspend fun getAll(): List<Account>

    @Query("SELECT * FROM accounts ORDER BY isDefault DESC, id ASC")
    fun observeAll(): Flow<List<Account>>

    @Query("SELECT * FROM accounts WHERE id = :id")
    suspend fun getById(id: Long): Account?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(account: Account): Long

    @Insert
    suspend fun insertAll(accounts: List<Account>): List<Long>

    @Update
    suspend fun update(account: Account)

    @Query("UPDATE accounts SET name = :name, icon = :icon WHERE id = :id")
    suspend fun updateDetails(id: Long, name: String, icon: String)

    @Delete
    suspend fun delete(account: Account)

    @Query("UPDATE accounts SET isDefault = 0")
    suspend fun clearDefaults()

    @Query("UPDATE accounts SET isDefault = 1 WHERE id = :id")
    suspend fun setDefault(id: Long)

    // 原子化设置默认账户：避免两步操作间的竞态条件导致无默认账户
    @androidx.room.Transaction
    suspend fun setDefaultAtomic(id: Long) {
        if (getById(id) == null) return
        clearDefaults()
        setDefault(id)
    }

    @Query("SELECT * FROM accounts WHERE isDefault = 1 LIMIT 1")
    suspend fun getDefault(): Account?

    @Query("DELETE FROM accounts")
    suspend fun deleteAll()

    @Query("""
        SELECT EXISTS(SELECT 1 FROM transactions WHERE accountId = :id OR toAccountId = :id)
            OR EXISTS(SELECT 1 FROM recurring_transactions WHERE accountId = :id)
            OR EXISTS(SELECT 1 FROM quick_templates WHERE accountId = :id)
    """)
    suspend fun hasReferences(id: Long): Boolean

    @androidx.room.Transaction
    suspend fun deleteUnused(id: Long) {
        val account = getById(id) ?: return
        require(!account.isDefault && getAll().size > 1) { "请保留至少一个账户，删除默认账户前请先切换默认账户" }
        require(!hasReferences(id)) { "该账户仍有关联流水、回收站记录、周期规则或模板，无法删除" }
        delete(account)
    }
}
