package com.example.jianji.core.backup

import android.content.Context
import com.example.jianji.core.common.AppPrefs
import com.example.jianji.data.JianjiDatabase
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * 统一的数据库自动备份逻辑：读取全部表（含回收站）生成 JSON 并写入自动备份文件。
 * 可被 ViewModel（数据变更时）与定时 Receiver 复用，避免逻辑分散。
 */
object AutoBackup {
    private val backupLock = Mutex()

    private fun encryptIfNeeded(context: Context, plainJson: String): String {
        val pass = AppPrefs.getBackupPassphrase(context)
        return if (pass.isBlank()) plainJson else BackupCrypto.encrypt(plainJson, pass)
    }

    suspend fun run(context: Context) = withContext(Dispatchers.IO) {
        backupLock.withLock {
            val db = JianjiDatabase.getDatabase(context.applicationContext)
            val json = DataImportManager().generateExportJson(db, skipEmpty = true) ?: return@withLock
            val content = encryptIfNeeded(context.applicationContext, json)
            BackupStorage.saveAutoBackup(context.applicationContext, content)
            BackupScheduler.setLastBackupAt(context.applicationContext, System.currentTimeMillis())
        }
    }

    /**
     * 破坏性操作（清除数据 / 恢复备份）前的「操作前快照」：
     * 落一份带时间戳的备份文件，命名前缀「简记备份_操作前_」不参与自动备份轮转
     * （saveAutoBackup 只轮转 AUTO_PREFIX=「简记备份_自动_」开头文件），
     * 快照失败时由调用方提示，避免清空或覆盖后没有恢复点。
     */
    suspend fun snapshotBeforeDestructive(context: Context, label: String): Unit = withContext(Dispatchers.IO) {
        val db = JianjiDatabase.getDatabase(context.applicationContext)
        val json = DataImportManager().generateExportJson(db)
        val content = encryptIfNeeded(context.applicationContext, json)
        val ts = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss_SSS"))
        try {
            BackupStorage.save(context.applicationContext, "简记备份_操作前_${label}_$ts.json", "application/json", content)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw java.io.IOException("无法保存操作前备份，请检查存储空间和权限；原数据已保留", e)
        }
    }

}
