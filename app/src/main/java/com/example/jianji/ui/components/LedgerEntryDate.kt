package com.example.jianji.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle

internal val entryTimeFormat = DateTimeFormatter.ofPattern("HH:mm")
private val strictTimeFormat = DateTimeFormatter.ofPattern("HH:mm").withResolverStyle(ResolverStyle.STRICT)

internal fun parseEntryDateTime(date: String, time: String, original: LocalDateTime): LocalDateTime? = runCatching {
    val day = LocalDate.parse(date)
    val clock = if (time == original.format(entryTimeFormat)) original.toLocalTime()
    else LocalTime.parse(time, strictTimeFormat)
    day.atTime(clock)
}.getOrNull()

@Composable
internal fun LedgerEntryDateDialog(
    initial: LocalDateTime,
    onApply: (LocalDateTime) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val today = LocalDate.now()
    var day by rememberSaveable { mutableStateOf(initial.toLocalDate().toString()) }
    var time by rememberSaveable { mutableStateOf(initial.format(entryTimeFormat)) }
    var attempted by rememberSaveable { mutableStateOf(false) }
    fun clearInputFocus() {
        keyboard?.hide()
        focusManager.clearFocus()
    }
    fun dismiss() {
        clearInputFocus()
        onDismiss()
    }
    fun apply(date: String) {
        val value = parseEntryDateTime(date, time, initial)
        if (value == null) {
            attempted = true
        } else {
            clearInputFocus()
            onApply(value)
        }
    }

    AlertDialog(
        onDismissRequest = ::dismiss,
        modifier = Modifier.ledgerRefresh(Unit),
        title = { Text("选择记账日期和时间") },
        shape = MaterialTheme.shapes.large,
        containerColor = MaterialTheme.colorScheme.surface,
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    LedgerButton(onClick = { apply(today.toString()) }, style = LedgerButtonStyle.Tonal) { Text("今天") }
                    LedgerButton(onClick = { apply(today.minusDays(1).toString()) }, style = LedgerButtonStyle.Outlined) { Text("昨天") }
                }
                OutlinedTextField(
                    value = day,
                    onValueChange = { if (it.length <= 10) day = it },
                    label = { Text("指定日期") },
                    modifier = Modifier.testTag("entry-day-input"),
                    placeholder = { Text("YYYY-MM-DD") },
                    singleLine = true,
                    isError = attempted && runCatching { LocalDate.parse(day) }.isFailure,
                    trailingIcon = {
                        IconButton(onClick = {
                            val selected = runCatching { LocalDate.parse(day) }.getOrDefault(initial.toLocalDate())
                            android.app.DatePickerDialog(
                                context,
                                { _, year, month, value ->
                                    day = LocalDate.of(year, month + 1, value).toString()
                                },
                                selected.year, selected.monthValue - 1, selected.dayOfMonth
                            ).show()
                        }) { Icon(Icons.Default.DateRange, "打开日期选择器") }
                    }
                )
                OutlinedTextField(
                    value = time,
                    onValueChange = { if (it.length <= 5) time = it },
                    label = { Text("记账时间") },
                    modifier = Modifier.testTag("entry-time-input"),
                    placeholder = { Text("HH:mm") },
                    singleLine = true,
                    isError = attempted && runCatching { LocalTime.parse(time, strictTimeFormat) }.isFailure
                )
                if (attempted && parseEntryDateTime(day, time, initial) == null) {
                    Text("请检查日期及 24 小时时间格式", color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = { LedgerButton(onClick = { apply(day) }) { Text("应用日期和时间") } },
        dismissButton = { LedgerButton(onClick = ::dismiss, style = LedgerButtonStyle.Text) { Text("取消") } }
    )
}
