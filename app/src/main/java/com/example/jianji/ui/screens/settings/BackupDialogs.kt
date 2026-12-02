package com.example.jianji.ui.screens.settings

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.jianji.data.*
import com.example.jianji.core.backup.AutoBackup
import com.example.jianji.core.backup.BackupCrypto
import com.example.jianji.core.backup.BackupFileEntry
import com.example.jianji.core.backup.BackupStorage
import com.example.jianji.core.backup.DataImportManager
import kotlinx.coroutines.launch

/**
 * 备份恢复 / 备份管理弹窗。
 * 从 SettingsScreen.kt 纯搬移，逻辑与状态提升方式未改动。
 */

private data class RestoreInput(val name: String, val content: String)

@Composable
fun ImportDialog(
    ensureStoragePermission: (() -> Unit) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val importer = remember { DataImportManager() }
    var input by remember { mutableStateOf(RestoreInput("粘贴的 JSON", "")) }
    var backups by remember { mutableStateOf<List<BackupFileEntry>>(emptyList()) }
    var pending by remember { mutableStateOf<RestoreInput?>(null) }
    var backupVersion by remember { mutableStateOf<Int?>(null) }
    var locked by remember { mutableStateOf<RestoreInput?>(null) }
    var passphrase by remember { mutableStateOf("") }
    var working by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun runOperation(defaultError: String, action: suspend () -> Unit) {
        if (working) return
        working = true
        error = null
        scope.launch {
            try {
                action()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e.message?.takeIf { e is IllegalArgumentException || e is java.io.IOException } ?: defaultError
            } finally {
                working = false
            }
        }
    }

    fun select(uri: android.net.Uri, name: String? = null) {
        runOperation("无法读取备份文件") {
            val selected = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                val label = name ?: context.contentResolver.query(
                    uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null
                )?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null } ?: "所选备份文件"
                RestoreInput(label, BackupStorage.read(context, uri))
            }
            if (BackupCrypto.isEncrypted(selected.content)) {
                passphrase = ""
                locked = selected
            } else {
                input = selected
            }
        }
    }

    LaunchedEffect(Unit) {
        try {
            backups = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                BackupStorage.list(context).filter { it.name.endsWith(".json", ignoreCase = true) }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            error = "无法列出备份，仍可手动选择文件"
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) select(uri)
    }

    AlertDialog(
        onDismissRequest = { if (!working) onDismiss() },
        title = { Text("恢复备份") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (backups.isNotEmpty()) {
                    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 144.dp)) {
                        items(backups) { entry ->
                            TextButton(enabled = !working, onClick = { select(entry.uri, entry.name) }) {
                                Text(entry.name)
                            }
                        }
                    }
                }
                OutlinedButton(enabled = !working, onClick = { picker.launch("application/json") }) {
                    Text("选择备份文件")
                }
                if (input.content.isNotBlank()) Text("来源：${input.name}")
                OutlinedTextField(
                    value = if (input.content.length > 4000) input.content.take(4000) + "\n…（预览已截断）"
                        else input.content,
                    onValueChange = { input = RestoreInput("粘贴的 JSON", it) },
                    readOnly = input.content.length > 4000,
                    enabled = !working,
                    label = { Text("JSON 数据") },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 5
                )
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            Button(
                enabled = input.content.isNotBlank() && !working,
                onClick = {
                    val selected = input
                    if (BackupCrypto.isEncrypted(selected.content)) {
                        passphrase = ""
                        locked = selected
                    } else runOperation("无法验证备份文件") {
                        backupVersion = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                            importer.validateBackupStructure(selected.content)
                        }
                        pending = selected
                    }
                }
            ) { Text(if (working) "处理中…" else "检查并恢复") }
        },
        dismissButton = { TextButton(enabled = !working, onClick = onDismiss) { Text("取消") } }
    )

    locked?.let { selected ->
        AlertDialog(
            onDismissRequest = { if (!working) locked = null },
            title = { Text("解密 ${selected.name}") },
            text = {
                Column {
                    OutlinedTextField(
                        value = passphrase,
                        onValueChange = { passphrase = it },
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        singleLine = true,
                        label = { Text("备份口令") }
                    )
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                Button(enabled = passphrase.isNotBlank() && !working, onClick = {
                    runOperation("解密失败，请检查口令和文件") {
                        val plain = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                            BackupCrypto.decrypt(selected.content, passphrase)
                        }
                        input = selected.copy(content = plain)
                        passphrase = ""
                        locked = null
                    }
                }) { Text("解密") }
            },
            dismissButton = { TextButton(enabled = !working, onClick = { locked = null }) { Text("取消") } }
        )
    }

    pending?.let { selected ->
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text("确认恢复备份") },
            text = {
                val scopeText = if ((backupVersion ?: 1) >= 2) "替换当前全部账本数据" else "替换当前交易和分类"
                Text("将从「${selected.name}」$scopeText。恢复前会先保存操作前备份。")
            },
            confirmButton = {
                Button(onClick = {
                    pending = null
                    ensureStoragePermission {
                        runOperation("恢复失败，原数据已保留") {
                            val result = importer.importFromJson(
                                selected.content, JianjiDatabase.getDatabase(context.applicationContext), context
                            ) {
                                AutoBackup.snapshotBeforeDestructive(context, "恢复备份前")
                            }
                            if (!result.isFullRestore && result.transactionCount == 0 && result.categoryCount == 0) {
                                error = "备份没有可恢复的数据"
                            } else {
                                val skipped = result.skippedReasons.entries.joinToString("、") { "${it.key} ${it.value} 条" }
                                val note = if (skipped.isEmpty()) "" else "，跳过：$skipped"
                                Toast.makeText(context, "已恢复 ${result.transactionCount} 笔交易和 ${result.categoryCount} 个分类$note", Toast.LENGTH_LONG).show()
                                onDismiss()
                            }
                        }
                    }
                }) { Text("确定恢复") }
            },
            dismissButton = { TextButton(onClick = { pending = null }) { Text("取消") } }
        )
    }
}

@Composable
fun BackupManagementDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    var backups by remember { mutableStateOf<List<BackupFileEntry>>(emptyList()) }
    var toDelete by remember { mutableStateOf<BackupFileEntry?>(null) }
    var showDeleteAll1 by remember { mutableStateOf(false) }
    var showDeleteAll2 by remember { mutableStateOf(false) }
    var verifyText by remember { mutableStateOf("") }

    fun refresh() { backups = BackupStorage.list(context) }
    LaunchedEffect(Unit) { refresh() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("管理备份") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("下载目录中的备份文件，可删除不再需要的旧备份", style = MaterialTheme.typography.bodyMedium)
                if (backups.isEmpty()) {
                    Text("暂无备份文件", style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
                } else {
                    LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 300.dp).padding(4.dp)) {
                        items(backups) { entry ->
                            val sizeKb = (entry.size / 1024.0).let { if (it < 1) "<1" else "%.1f".format(it) }
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(entry.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                Text("${sizeKb}KB", style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
                                IconButton(onClick = { toDelete = entry }) {
                                    Icon(Icons.Default.Delete, contentDescription = "删除", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(modifier = Modifier.padding(end = 8.dp)) {
                if (backups.isNotEmpty()) {
                    TextButton(
                        onClick = { showDeleteAll1 = true; verifyText = "" },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                    ) { Text("删除全部") }
                }
                TextButton(onClick = onDismiss) { Text("关闭") }
            }
        }
    )

    if (toDelete != null) {
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("确认删除") },
            text = { Text("确定删除备份「${toDelete!!.name}」？删除后不可恢复。") },
            confirmButton = {
                Button(onClick = {
                    val entry = toDelete!!
                    try {
                        BackupStorage.delete(context, entry.uri)
                        Toast.makeText(context, "已删除: ${entry.name}", Toast.LENGTH_SHORT).show()
                    } catch (e: Exception) {
                        Toast.makeText(context, "删除失败: ${e.message}", Toast.LENGTH_SHORT).show()
                    }
                    toDelete = null
                    refresh()
                }, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) { Text("删除") }
            },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("取消") } }
        )
    }

    if (showDeleteAll1) {
        AlertDialog(
            onDismissRequest = { showDeleteAll1 = false },
            title = { Text("删除全部备份") },
            text = { Text("确定要删除全部 ${backups.size} 个备份文件吗？此操作不可恢复。") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteAll1 = false
                        showDeleteAll2 = true
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("继续") }
            },
            dismissButton = { TextButton(onClick = { showDeleteAll1 = false }) { Text("取消") } }
        )
    }

    if (showDeleteAll2) {
        AlertDialog(
            onDismissRequest = { showDeleteAll2 = false },
            title = { Text("二次确认") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("请输入「删除」以确认删除全部备份：")
                    OutlinedTextField(
                        value = verifyText,
                        onValueChange = { verifyText = it },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        BackupStorage.deleteAll(context)
                        Toast.makeText(context, "已删除全部 ${backups.size} 个备份", Toast.LENGTH_SHORT).show()
                        verifyText = ""
                        showDeleteAll2 = false
                        refresh()
                    },
                    enabled = verifyText == "删除",
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("确认删除") }
            },
            dismissButton = { TextButton(onClick = { showDeleteAll2 = false }) { Text("取消") } }
        )
    }
}
