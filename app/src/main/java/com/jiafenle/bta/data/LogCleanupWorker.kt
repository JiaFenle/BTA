package com.jiafenle.bta.data

import android.content.Context
import androidx.work.Worker
import androidx.work.WorkerParameters

/** 每 7 天清理一次过期日志的定时任务 */
class LogCleanupWorker(
    appContext: Context,
    params: WorkerParameters,
) : Worker(appContext, params) {

    override fun doWork(): Result {
        runCatching { LogStore(applicationContext).cleanupOlderThan(LogStore.RETENTION_DAYS) }
        return Result.success()
    }

    companion object {
        const val UNIQUE_NAME = "bta_log_cleanup"
        const val INTERVAL_DAYS = 7L
    }
}
