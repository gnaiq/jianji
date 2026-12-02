package com.example.jianji.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp

@Composable
internal fun BentoCard(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.surface,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    contentPadding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val top = lerp(color, MaterialTheme.colorScheme.surface, .48f)
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        color = color,
        contentColor = contentColor,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 1.dp
    ) {
        Column(
            Modifier.fillMaxWidth()
                .then(if (top != color) Modifier.background(Brush.verticalGradient(listOf(top, color))) else Modifier)
                .padding(contentPadding),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content
        )
    }
}

@Composable
internal fun BentoAmount(cents: Long, modifier: Modifier = Modifier, size: TextUnit = TextUnit.Unspecified) {
    Text(
        formatCurrencyCents(cents),
        modifier,
        style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = AMOUNT_FONT_FEATURES),
        fontSize = size,
        fontWeight = FontWeight.Bold
    )
}

@Composable
internal fun <T> BentoSegments(
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    label: (T) -> String
) {
    LedgerSelection(options, selected, onSelect, Modifier.width((60 * options.size + 6).dp)) { value, active ->
        Text(label(value), style = MaterialTheme.typography.labelLarge,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal)
    }
}

@Composable
internal fun BentoSummary(
    expense: Long,
    income: Long,
    title: String,
    modifier: Modifier = Modifier,
    comparison: (@Composable () -> Unit)? = null
) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val primary: @Composable (Modifier) -> Unit = { tile ->
            BentoCard(tile, MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                BentoAmount(expense, size = MaterialTheme.typography.headlineLarge.fontSize)
                comparison?.invoke()
            }
        }
        val incoming: @Composable (Modifier) -> Unit = { tile ->
            BentoCard(tile) {
                Text("收入", style = MaterialTheme.typography.labelLarge)
                BentoAmount(income)
            }
        }
        val balance: @Composable (Modifier) -> Unit = { tile ->
            BentoCard(tile, MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer) {
                Text("净收支", style = MaterialTheme.typography.labelLarge)
                BentoAmount(income - expense)
            }
        }
        if (maxWidth >= 640.dp) {
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                primary(Modifier.weight(3f).fillMaxHeight())
                incoming(Modifier.weight(1f).fillMaxHeight())
                balance(Modifier.weight(1f).fillMaxHeight())
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                primary(Modifier.fillMaxWidth())
                Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    incoming(Modifier.weight(1f).fillMaxHeight())
                    balance(Modifier.weight(1f).fillMaxHeight())
                }
            }
        }
    }
}
