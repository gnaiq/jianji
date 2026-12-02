package com.example.jianji.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.jianji.core.common.MoneyExpression

private val operators = listOf("÷", "×", "−", "+")
private val digits = listOf(
    listOf("7", "8", "9"), listOf("4", "5", "6"), listOf("1", "2", "3"), listOf("C", "0", ".")
)

internal fun applyEntryCalculatorKey(expression: String, key: String): String {
    val next = when {
        key == "⌫" -> expression.dropLast(1)
        key == "C" -> ""
        key in operators -> {
            if (expression.isNotEmpty() && expression.takeLast(1) !in operators) expression + key else expression
        }
        key == "." -> {
            val segment = expression.split('+', '−', '-', '×', '÷').last()
            when {
                segment.isEmpty() -> expression + "0."
                "." in segment -> expression
                else -> expression + "."
            }
        }
        key.length == 1 && key[0] in '0'..'9' -> expression + key
        else -> expression
    }
    return if (next.length <= 128) next else expression
}

@Composable
internal fun EntryCalculatorDialog(initialAmount: String, onDismiss: () -> Unit, onApply: (String) -> Unit) {
    var expression by rememberSaveable { mutableStateOf(initialAmount) }
    var attempted by rememberSaveable { mutableStateOf(false) }
    val value = remember(expression) { MoneyExpression.evaluate(expression)?.let(MoneyExpression::toCents) }

    fun enter(key: String) {
        expression = applyEntryCalculatorKey(expression, key)
        attempted = false
    }

    Dialog(onDismissRequest = onDismiss) {
        EntryCard(Modifier.widthIn(max = 420.dp).testTag("entry-calculator-panel")) {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("计算器", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    LedgerButton(onClick = onDismiss, style = LedgerButtonStyle.Text,
                        contentPadding = PaddingValues(horizontal = 6.dp)) { Text("关闭") }
                }

                val display = EntryTone.Neutral.palette()
                Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(11.dp), color = display.background) {
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalAlignment = Alignment.End
                    ) {
                        Text(
                            expression.ifEmpty { "0.00" },
                            style = MaterialTheme.typography.headlineSmall,
                            color = display.foreground,
                            textAlign = TextAlign.End
                        )
                        if (value != null && expression.any { it.toString() in operators }) {
                            Text("= ${MoneyExpression.formatCents(value)}", color = display.foreground)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    Column(Modifier.weight(3f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        digits.forEach { keys ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                keys.forEach { key -> CalculatorKey(key, Modifier.weight(1f), ::enter) }
                            }
                        }
                    }
                    VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Column(Modifier.weight(1.05f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        operators.forEach { key -> CalculatorKey(key, Modifier.fillMaxWidth(), ::enter) }
                    }
                }
                CalculatorKey("⌫", Modifier, ::enter)
                if (attempted && value == null) {
                    Text("请输入有效算式，金额须在 0.01 到 99,999,999.99 元之间。", color = MaterialTheme.colorScheme.error)
                }
                LedgerButton(
                    onClick = {
                        if (value == null) attempted = true else onApply(MoneyExpression.formatCents(value))
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) { Text("应用金额") }
            }
        }
    }
}

@Composable
private fun CalculatorKey(key: String, modifier: Modifier, onClick: (String) -> Unit) {
    val palette = when (key) {
        "C", "⌫" -> EntryTone.Warm
        in operators -> EntryTone.Mint
        else -> EntryTone.Neutral
    }.palette()
    val label = when (key) {
        "C" -> "清除"
        "⌫" -> "删除一位"
        else -> key
    }
    OutlinedButton(
        onClick = { onClick(key) },
        modifier = modifier.heightIn(min = 48.dp).testTag("entry-calc-$key"),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = palette.background, contentColor = palette.foreground)
    ) {
        if (key == "⌫") {
            EntryIcon(EntryGlyph.Erase, Modifier.size(17.dp))
            Spacer(Modifier.size(5.dp))
        }
        Text(
            label,
            fontWeight = FontWeight.SemiBold,
            style = if (key == "C" || key == "⌫") MaterialTheme.typography.labelMedium else MaterialTheme.typography.titleMedium
        )
    }
}
