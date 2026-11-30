package com.example.jianji.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "budgets",
    indices = [Index(value = ["categoryId", "year", "month", "period"])],
    foreignKeys = [ForeignKey(
        entity = Category::class,
        parentColumns = ["id"],
        childColumns = ["categoryId"],
        onDelete = ForeignKey.NO_ACTION
    )]
)
data class Budget(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val categoryId: Long? = null, // null = 总预算
    val amountCents: Long, // 金额，单位：分。避免浮点误差
    val period: BudgetPeriod, // MONTHLY / YEARLY
    val year: Int, // 生效年份
    val month: Int = 0 // period=YEARLY 时忽略
)

enum class BudgetPeriod {
    MONTHLY, YEARLY
}
