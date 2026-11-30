package com.example.jianji.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

@Composable
fun SummaryCard(expense: Double, income: Double, title: String = "本月支出") {
    val balance = income - expense
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.labelLarge)
            Text(
                formatCurrency(expense),
                style = MaterialTheme.typography.headlineLarge.copy(fontFeatureSettings = AMOUNT_FONT_FEATURES)
            )
            HorizontalDivider()
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                if (maxWidth / LocalDensity.current.fontScale < 240.dp) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SummaryAmount("收入", income)
                        SummaryAmount("结余", balance)
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        SummaryAmount("收入", income, Modifier.weight(1f))
                        SummaryAmount("结余", balance, Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryAmount(label: String, amount: Double, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelMedium)
        Text(
            formatCurrency(amount),
            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = AMOUNT_FONT_FEATURES)
        )
    }
}
