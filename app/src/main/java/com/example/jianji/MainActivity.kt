package com.example.jianji

import android.os.Bundle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.example.jianji.data.RecurringTransactionProcessor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject
import java.io.File
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.example.jianji.ui.JianjiApp
import com.example.jianji.ui.theme.JianjiTheme
import com.example.jianji.core.common.AppPrefs
import com.example.jianji.core.update.UpdateManager
import timber.log.Timber

class MainActivity : ComponentActivity() {
    private val recurringProcessor: RecurringTransactionProcessor by inject()
    private var recurringJob: kotlinx.coroutines.Job? = null

    override fun onStart() {
        super.onStart()
        processRecurringWhenReady()
    }

    override fun onStop() {
        recurringJob?.cancel()
        recurringJob = null
        super.onStop()
    }

    private fun processRecurringWhenReady() {
        recurringJob?.cancel()
        recurringJob = lifecycleScope.launch {
            try {
                (application as JianjiApplication).databaseReady.await()
                while (true) {
                    recurringProcessor.processDue()
                    val now = java.time.ZonedDateTime.now()
                    val nextDay = now.toLocalDate().plusDays(1).atStartOfDay(now.zone)
                    kotlinx.coroutines.delay(java.time.Duration.between(now, nextDay).toMillis().coerceAtLeast(1))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "初始化账本或处理周期交易失败")
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 诊断：若上次启动已崩溃并记录，优先用系统弹窗展示异常栈，便于无 adb 反馈根因
        val crashFile = File(getExternalFilesDir(null) ?: filesDir, "crash_log.txt")
        if (crashFile.exists()) {
            val text = crashFile.readText().take(6000)
            android.app.AlertDialog.Builder(this)
                .setTitle("上次启动崩溃信息（请截图或点“复制”反馈）")
                .setMessage(text)
                .setPositiveButton("复制") { _, _ ->
                    val cm = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
                    cm.setPrimaryClip(android.content.ClipData.newPlainText("jianji_crash", text))
                }
                .setNegativeButton("关闭") { _, _ -> crashFile.delete() }
                .show()
        }
        lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            try {
                UpdateManager(this@MainActivity).clearInstalledUpdate()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.w(e, "启动时清理更新缓存失败")
            }
        }

        setContent {
            val ctx = this
            val app = application as JianjiApplication
            var initialization by remember { mutableStateOf(app.databaseReady) }
            val ledgerReady by produceState<Result<Unit>?>(null, initialization) {
                value = null
                value = try {
                    initialization.await()
                    Result.success(Unit)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Timber.e(e, "账本打开失败")
                    Result.failure(e)
                }
            }
            var darkMode by remember { mutableIntStateOf(AppPrefs.getDarkMode(ctx)) }
            JianjiTheme(darkTheme = darkMode == 2 || (darkMode == 0 && isSystemInDarkTheme())) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    when (ledgerReady?.isSuccess) {
                        // Compose UI 1.6 does not provide the Lifecycle 2.8 composition local.
                        true -> CompositionLocalProvider(LocalLifecycleOwner provides this@MainActivity) {
                            JianjiApp(
                                darkMode = darkMode,
                                onDarkModeChange = { mode ->
                                    darkMode = mode
                                    AppPrefs.setDarkMode(ctx, mode)
                                }
                            )
                        }
                        else -> Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            if (ledgerReady == null) {
                                CircularProgressIndicator()
                                Text("正在打开账本…")
                            } else {
                                Text("暂时无法打开账本，原有数据仍保留在设备上。")
                                Button(onClick = {
                                    initialization = app.initializeLedger()
                                    processRecurringWhenReady()
                                }) { Text("重试") }
                            }
                        }
                    }
                }
            }
        }
    }
}
