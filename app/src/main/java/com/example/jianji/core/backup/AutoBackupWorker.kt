package com.example.jianji.core.backup

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException
import timber.log.Timber

class AutoBackupWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try {
        if (!inputData.getBoolean(BackupScheduler.IMMEDIATE_WORK, false) ||
            BackupScheduler.isImmediateBackupEnabled(applicationContext)
        ) {
            AutoBackup.run(applicationContext)
        }
        Result.success()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Timber.w(e, "自动备份失败")
        if (runAttemptCount < 2) Result.retry() else Result.failure()
    }
}
