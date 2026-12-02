package com.example.jianji.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlin.coroutines.coroutineContext

internal enum class LedgerButtonStyle { Primary, Tonal, Outlined, Text, Danger }

@Composable
internal fun LedgerButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: LedgerButtonStyle = LedgerButtonStyle.Primary,
    enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
    shape: Shape = CircleShape,
    content: @Composable RowScope.() -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(if (pressed) .96f else 1f, tween(155), label = "button press")
    val buttonModifier = modifier.heightIn(min = 48.dp).graphicsLayer { scaleX = pressScale; scaleY = pressScale }
    when (style) {
        LedgerButtonStyle.Primary -> {
            val brush = Brush.verticalGradient(
                listOf(scheme.primary.copy(alpha = .88f), scheme.primary)
            )
            Button(
                onClick = onClick,
                modifier = if (enabled) buttonModifier.clip(shape).background(brush) else buttonModifier,
                enabled = enabled,
                shape = shape,
                colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
                contentPadding = contentPadding,
                interactionSource = interaction,
                content = content
            )
        }
        LedgerButtonStyle.Tonal, LedgerButtonStyle.Danger -> FilledTonalButton(
            onClick = onClick,
            modifier = buttonModifier,
            enabled = enabled,
            shape = shape,
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = if (style == LedgerButtonStyle.Danger) scheme.errorContainer else scheme.primaryContainer,
                contentColor = if (style == LedgerButtonStyle.Danger) scheme.onErrorContainer else scheme.onPrimaryContainer
            ),
            contentPadding = contentPadding,
            interactionSource = interaction,
            content = content
        )
        LedgerButtonStyle.Outlined -> OutlinedButton(
            onClick = onClick, modifier = buttonModifier, enabled = enabled, shape = shape,
            contentPadding = contentPadding, interactionSource = interaction, content = content
        )
        LedgerButtonStyle.Text -> TextButton(
            onClick = onClick, modifier = buttonModifier, enabled = enabled,
            contentPadding = contentPadding, interactionSource = interaction, content = content
        )
    }
}

@Composable
internal fun <T> LedgerSelection(
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = CircleShape,
    content: @Composable ColumnScope.(T, Boolean) -> Unit
) {
    BoxWithConstraints(
        modifier.clip(shape).background(MaterialTheme.colorScheme.surfaceContainer)
            .selectableGroup().padding(3.dp)
    ) {
        val width = maxWidth / options.size
        val selectedIndex = options.indexOf(selected).coerceAtLeast(0)
        val offset by animateDpAsState(width * selectedIndex, tween(260), label = "selection position")
        Surface(
            modifier = Modifier.matchParentSize().wrapContentWidth(Alignment.Start)
                .offset(x = offset).width(width),
            shape = shape,
            color = MaterialTheme.colorScheme.primaryContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shadowElevation = 1.dp,
            content = {}
        )
        Row(Modifier.fillMaxWidth()) {
            options.forEach { option ->
                val active = selected == option
                val interaction = remember { MutableInteractionSource() }
                val pressed by interaction.collectIsPressedAsState()
                val scale by animateFloatAsState(if (pressed) .94f else 1f, tween(160), label = "selection press")
                val lift by animateDpAsState(if (active) (-1).dp else 0.dp, tween(200), label = "selection lift")
                Column(
                    Modifier.weight(1f).heightIn(min = 48.dp).clip(shape).selectable(
                        selected = active,
                        enabled = enabled,
                        interactionSource = interaction,
                        indication = LocalIndication.current,
                        role = Role.Tab,
                        onClick = { onSelect(option) }
                    ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Column(
                        Modifier.offset(y = lift).graphicsLayer { scaleX = scale; scaleY = scale },
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CompositionLocalProvider(
                            LocalContentColor provides if (active) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        ) { content(option, active) }
                    }
                }
            }
        }
    }
}

@Composable
internal fun LedgerNavigationSurface(content: @Composable () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(scheme.background, scheme.surface)))
            .navigationBarsPadding().padding(horizontal = 8.dp, vertical = 6.dp)
    ) { content() }
}

@Composable
internal fun LedgerChoice(label: String, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val feedback = remember { MutableInteractionSource() }
    val pressed by feedback.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) .95f else 1f, tween(150), label = "chip press")
    FilterChip(
        selected = selected,
        enabled = enabled,
        onClick = onClick,
        interactionSource = feedback,
        shape = CircleShape,
        modifier = Modifier.heightIn(min = 48.dp).graphicsLayer { scaleX = scale; scaleY = scale },
        label = { Text(label) },
        colors = FilterChipDefaults.filterChipColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
        )
    )
}


@Composable
internal fun Modifier.ledgerRefresh(key: Any?): Modifier {
    val progress = remember { Animatable(1f) }
    LaunchedEffect(key) {
        if (coroutineContext[MotionDurationScale]?.scaleFactor == 0f) {
            progress.snapTo(1f)
        } else {
            progress.snapTo(.87f)
            progress.animateTo(1f, tween(190))
        }
    }
    return graphicsLayer {
        alpha = progress.value
        translationY = (1f - progress.value) * 18.dp.toPx()
    }
}
