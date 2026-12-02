package com.example.jianji.widget

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.*
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.example.jianji.data.JianjiDatabase
import com.example.jianji.data.TransactionType
import java.text.NumberFormat
import java.time.LocalDate
import java.util.Locale

class JianjiWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val db = JianjiDatabase.getDatabase(context)
        val day = LocalDate.now()
        val start = day.withDayOfMonth(1).atStartOfDay()
        val todayStart = day.atStartOfDay()
        val tomorrowStart = day.plusDays(1).atStartOfDay()

        val monthExpense = db.transactionDao().getSumByType(TransactionType.EXPENSE, start, tomorrowStart) ?: 0.0
        val monthIncome = db.transactionDao().getSumByType(TransactionType.INCOME, start, tomorrowStart) ?: 0.0
        val todayExpense = db.transactionDao().getSumByType(TransactionType.EXPENSE, todayStart, tomorrowStart) ?: 0.0

        val nf = NumberFormat.getNumberInstance(Locale.getDefault()).apply {
            minimumFractionDigits = 2
            maximumFractionDigits = 2
        }

        provideContent {
            Column {
                Text(
                    text = "简记",
                    style = TextStyle(color = ColorProvider(Color(0xff6200ee)))
                )
                Row {
                    Column {
                        Text("月支出", style = TextStyle(color = ColorProvider(Color(0xff999999))))
                        Text("¥${nf.format(monthExpense)}",
                            style = TextStyle(color = ColorProvider(Color(0xffff0000))))
                    }
                    Column {
                        Text("月收入", style = TextStyle(color = ColorProvider(Color(0xff999999))))
                        Text("¥${nf.format(monthIncome)}",
                            style = TextStyle(color = ColorProvider(Color(0xff4caf50))))
                    }
                    Column {
                        Text("今日支出", style = TextStyle(color = ColorProvider(Color(0xff999999))))
                        Text("¥${nf.format(todayExpense)}",
                            style = TextStyle(color = ColorProvider(Color(0xffff0000))))
                    }
                }
            }
        }
    }
}
