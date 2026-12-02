package com.example.jianji

import android.app.Application
import android.os.Build
import com.example.jianji.core.backup.BackupScheduler
import com.example.jianji.data.CategoryRepository
import com.example.jianji.data.AccountRepository
import com.example.jianji.data.JianjiDatabase
import com.example.jianji.data.RecurringWork
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import androidx.room.withTransaction
import androidx.room.InvalidationTracker
import androidx.glance.appwidget.GlanceAppWidgetManager
import com.example.jianji.widget.JianjiWidget
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import timber.log.Timber
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter

class JianjiApplication : Application() {
    private val widgetChanges = Channel<Unit>(Channel.CONFLATED)
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    internal lateinit var databaseReady: Deferred<Unit>
        private set

    override fun onCreate() {
        super.onCreate()
        // Koin DI 初始化（必须在其他组件之前）
        startKoin {
            androidContext(this@JianjiApplication)
            modules(appModule)
        }
        // 结构化日志：Debug 环境输出到 logcat，Release 环境静默（不写文件，避免泄漏敏感数据）
        if (BuildConfig.DEBUG) {
            Timber.plant(Timber.DebugTree())
        }
        // 诊断优先：先装崩溃捕获器，确保任何后续启动异常都能落盘，便于无 adb 环境下定位根因
        installCrashHandler()
        BackupScheduler.ensureScheduled(this)
        // 首次安装时种植默认分类与账户（seedDefaults 自带判空守卫，已存在数据则跳过）
        val db = JianjiDatabase.getDatabase(this)
        initializeLedger()
        observeLedgerChanges(db)
        applicationScope.launch {
            try {
                databaseReady.await()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.w(e, "账本未就绪，稍后重新登记周期交易")
            }
            db.recurringTransactionDao().observeHasActive().distinctUntilChanged()
                .retryWhen { error, _ ->
                    if (error is CancellationException) throw error
                    Timber.w(error, "无法读取周期规则")
                    kotlinx.coroutines.delay(30_000)
                    true
                }
                .collect { active -> RecurringWork.schedule(this@JianjiApplication, active) }
        }
    }

    @Synchronized
    internal fun initializeLedger(): Deferred<Unit> {
        if (::databaseReady.isInitialized && databaseReady.isActive) return databaseReady
        val db = JianjiDatabase.getDatabase(this)
        return applicationScope.async {
            db.withTransaction {
                CategoryRepository(db.categoryDao()).seedDefaults()
                AccountRepository(db.accountDao()).seedDefaults()
            }
        }.also { databaseReady = it }
    }

    @OptIn(FlowPreview::class)
    private fun observeLedgerChanges(db: JianjiDatabase) {
        val changes = callbackFlow {
            val observer = object : InvalidationTracker.Observer(
                "transactions", "categories", "accounts", "budgets", "recurring_transactions",
                "quick_templates", "tags", "transaction_tags"
            ) {
                override fun onInvalidated(tables: Set<String>) {
                    trySend(tables)
                }
            }
            db.invalidationTracker.addObserver(observer)
            awaitClose { db.invalidationTracker.removeObserver(observer) }
        }
        applicationScope.launch {
            changes.collect { tables ->
                BackupScheduler.scheduleImmediate(this@JianjiApplication)
                if ("transactions" in tables) widgetChanges.trySend(Unit)
            }
        }
        applicationScope.launch {
            widgetChanges.receiveAsFlow().debounce(250).collect {
                try {
                    val context = this@JianjiApplication
                    val widget = JianjiWidget()
                    GlanceAppWidgetManager(context).getGlanceIds(JianjiWidget::class.java).forEach { id ->
                        widget.update(context, id)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Timber.w(e, "刷新桌面小组件失败")
                }
            }
        }
    }

    /** 诊断用：捕获未处理异常并写入 crash_log.txt，供下次启动弹窗展示 */
    private fun installCrashHandler() {
        val def = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val sw = StringWriter()
                throwable.printStackTrace(PrintWriter(sw))
                val dir = getExternalFilesDir(null) ?: filesDir
                File(dir, "crash_log.txt").writeText(
                    "time=${System.currentTimeMillis()} sdk=${Build.VERSION.SDK_INT}\n" +
                    "${throwable.javaClass.name}: ${throwable.message}\n${sw}\n"
                )
            }
            // 使用 Timber 记录崩溃（如果已初始化）
            Timber.e(throwable, "Uncaught exception in thread ${thread.name}")
            def?.uncaughtException(thread, throwable)
        }
    }
}