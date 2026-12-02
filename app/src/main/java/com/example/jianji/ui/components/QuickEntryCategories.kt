package com.example.jianji.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.jianji.data.Category

internal const val QUICK_CATEGORY_LIMIT = 6

internal fun quickEntryCategories(categories: List<Category>, pins: List<Long>, frequency: List<Long>): List<Category> {
    val ordered = categories.filterNot { it.isSystem }.sortedWith(compareBy(Category::sortOrder, Category::id))
    if (ordered.size <= QUICK_CATEGORY_LIMIT && pins.isEmpty()) return ordered
    val byId = ordered.associateBy { it.id }
    val preferred = (pins + frequency).mapNotNull(byId::get)
    return (preferred + ordered.filterNot { it.isMajor } + ordered).distinctBy { it.id }.take(QUICK_CATEGORY_LIMIT)
}

internal fun visibleEntryCategories(top: List<Category>, selected: Category?): List<Category> {
    if (selected == null || top.any { it.id == selected.id }) return top.take(QUICK_CATEGORY_LIMIT)
    return listOf(selected) + top.take(QUICK_CATEGORY_LIMIT - 1)
}

internal fun entryCategoryColumns(availableWidthDp: Float, fontScale: Float): Int {
    val tileWidth = 72f * fontScale.coerceIn(1f, 1.75f)
    return when {
        availableWidthDp >= tileWidth * 3 + 16 -> 3
        availableWidthDp >= tileWidth * 2 + 8 -> 2
        else -> 1
    }
}

@Composable
internal fun EntryCategoryGrid(
    categories: List<Category>,
    selectedId: Long?,
    enabled: Boolean,
    onSelect: (Category) -> Unit
) {
    BoxWithConstraints(Modifier.fillMaxWidth().selectableGroup().testTag("entry-category-grid")) {
        val columns = entryCategoryColumns(maxWidth.value, LocalDensity.current.fontScale)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            categories.chunked(columns).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { category ->
                        EntryCategoryTile(category, category.id == selectedId, enabled, Modifier.weight(1f)) {
                            onSelect(category)
                        }
                    }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun EntryCategoryTile(
    category: Category,
    selected: Boolean,
    enabled: Boolean,
    modifier: Modifier,
    onClick: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(12.dp)
    Surface(
        modifier.heightIn(min = 76.dp).clip(shape)
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .testTag("entry-category-${category.id}"),
        shape = shape,
        color = if (selected) scheme.primaryContainer else scheme.surfaceContainerLow,
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) scheme.primary else scheme.outlineVariant)
    ) {
        Box(Modifier.fillMaxWidth()) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
            ) {
                EntryCategoryBadge(category)
                Text(
                    category.name,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = if (selected) scheme.onPrimaryContainer else scheme.onSurface,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (selected) {
                Surface(
                    Modifier.align(Alignment.TopEnd).padding(5.dp).size(16.dp),
                    shape = CircleShape,
                    color = scheme.primary
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        EntryIcon(EntryGlyph.Check, Modifier.size(12.dp), color = scheme.onPrimary)
                    }
                }
            }
        }
    }
}
