package com.example.jianji.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.jianji.data.Tag

internal const val QUICK_ENTRY_TAG_LIMIT = 2

@Composable
internal fun EntryQuickTags(
    tags: List<Tag>,
    selectedTagIds: Set<Long>?,
    enabled: Boolean,
    onToggleTag: (Long) -> Unit,
    onAddTag: () -> Unit
) {
    var showAllTags by rememberSaveable { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current
    val quickTags = tags.take(QUICK_ENTRY_TAG_LIMIT)
    val otherTags = tags.drop(QUICK_ENTRY_TAG_LIMIT)
    val extraSelectedCount = otherTags.count { it.id in selectedTagIds.orEmpty() }
    BoxWithConstraints(Modifier.fillMaxWidth().testTag("entry-tags-row")) {
        val stacked = maxWidth < 244.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
        Column {
            if (stacked) EntryTagsLabel()
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!stacked) EntryTagsLabel()
                Row(
                    Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    for (tag in quickTags) {
                        EntryQuickTag(
                            tag = tag,
                            selected = selectedTagIds?.contains(tag.id) == true,
                            enabled = enabled && selectedTagIds != null,
                            modifier = Modifier.weight(1f, fill = false),
                            onClick = { onToggleTag(tag.id) }
                        )
                    }
                }
                if (otherTags.isEmpty()) {
                    LedgerButton(
                        onClick = { keyboard?.hide(); onAddTag() },
                        modifier = Modifier.testTag("entry-add-tag"),
                        style = LedgerButtonStyle.Text,
                        enabled = enabled,
                        contentPadding = PaddingValues(horizontal = 4.dp)
                    ) { Text("新建标签", style = MaterialTheme.typography.labelMedium) }
                } else {
                    LedgerButton(
                        onClick = { keyboard?.hide(); showAllTags = true },
                        modifier = Modifier.testTag("entry-more-tags"),
                        style = LedgerButtonStyle.Text,
                        enabled = enabled,
                        contentPadding = PaddingValues(horizontal = 4.dp)
                    ) {
                        Text(
                            if (extraSelectedCount == 0) "更多" else "更多 +$extraSelectedCount",
                            Modifier.padding(end = 2.dp),
                            style = MaterialTheme.typography.labelMedium
                        )
                        EntryIcon(EntryGlyph.Next, Modifier.size(13.dp))
                    }
                }
            }
        }
    }
    if (showAllTags) {
        EntryAllTagsDialog(
            tags = tags,
            selectedTagIds = selectedTagIds,
            enabled = enabled,
            onToggleTag = onToggleTag,
            onDismiss = { showAllTags = false },
            onAddTag = {
                showAllTags = false
                onAddTag()
            }
        )
    }
}

@Composable
private fun EntryTagsLabel() {
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
        EntryBadge(EntryGlyph.Tag, EntryTone.Violet, compact = true)
        Text("标签", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun EntryQuickTag(tag: Tag, selected: Boolean, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val palette = EntryTone.Violet.palette()
    Box(
        modifier.widthIn(min = 48.dp).heightIn(min = 48.dp)
            .toggleable(value = selected, enabled = enabled, role = Role.Checkbox, onValueChange = { onClick() })
            .testTag("entry-tag-${tag.id}"),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = CircleShape,
            color = if (selected) palette.background else scheme.surfaceContainerLow,
            contentColor = if (selected) palette.foreground else scheme.onSurfaceVariant,
            border = BorderStroke(1.dp, if (selected) palette.foreground else scheme.outlineVariant)
        ) {
            Row(
                Modifier.heightIn(min = 27.dp).padding(horizontal = 6.dp, vertical = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (selected) EntryIcon(EntryGlyph.Check, Modifier.size(11.dp))
                Text(
                    tag.name,
                    Modifier.weight(1f, fill = false),
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun EntryAllTagsDialog(
    tags: List<Tag>,
    selectedTagIds: Set<Long>?,
    enabled: Boolean,
    onToggleTag: (Long) -> Unit,
    onDismiss: () -> Unit,
    onAddTag: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val palette = EntryTone.Violet.palette()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("全部标签") },
        text = {
            LazyColumn(
                Modifier.fillMaxWidth().heightIn(max = 320.dp).testTag("entry-all-tags-list"),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(tags, key = { it.id }) { tag ->
                    val selected = tag.id in selectedTagIds.orEmpty()
                    val shape = RoundedCornerShape(10.dp)
                    Surface(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .toggleable(selected, enabled && selectedTagIds != null, Role.Checkbox) { onToggleTag(tag.id) }
                            .testTag("entry-picker-tag-${tag.id}"),
                        shape = shape,
                        color = if (selected) palette.background else scheme.surfaceContainerLow,
                        contentColor = if (selected) palette.foreground else scheme.onSurface
                    ) {
                        Row(
                            Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(listOf(tag.icon, tag.name).filter(String::isNotBlank).joinToString(" "), Modifier.weight(1f))
                            if (selected) EntryIcon(EntryGlyph.Check, Modifier.size(18.dp))
                        }
                    }
                }
            }
        },
        confirmButton = {
            LedgerButton(onClick = onDismiss, modifier = Modifier.testTag("entry-finish-tags")) { Text("完成") }
        },
        dismissButton = {
            LedgerButton(onClick = onAddTag, enabled = enabled, style = LedgerButtonStyle.Text) { Text("新建标签") }
        }
    )
}
