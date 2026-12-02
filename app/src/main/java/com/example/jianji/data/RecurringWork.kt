package com.example.jianji.data

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.jianji.JianjiApplication
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import timber.log.Timber

internal object RecurringWork {
    private const val PERIODIC = "ledger_recurring_periodic"
    private const val IMMEDIATE = "ledger_recurring_immediate"

    fun schedule(context: Context, active: Boolean) {
        val manager = WorkManager.getInstance(context)
        if (active) {
            val request = PeriodicWorkRequestBuilder<RecurringWorker>(15, TimeUnit.MINUTES).build()
            manager.enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, request)
        } else {
            manager.cancelUniqueWork(PERIODIC)
        }
    }

    fun runSoon(context: Context) {
        WorkManager.getInstance(context).enqueueUniqueWork(
            IMMEDIATE, ExistingWorkPolicy.KEEP, OneTimeWorkRequestBuilder<RecurringWorker>().build()
        )
    }
}

class RecurringWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        return try {
            (applicationContext as JianjiApplication).databaseReady.await()
            RecurringTransactionProcessor(JianjiDatabase.getDatabase(applicationContext)).processDue()
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.w(e, "周期入账暂时不可用")
            Result.retry()
        }
    }
}
