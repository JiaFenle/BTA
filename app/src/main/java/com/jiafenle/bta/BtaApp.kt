package com.jiafenle.bta

import android.app.Application
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.jiafenle.bta.data.FsAccess
import com.jiafenle.bta.data.LogCleanupWorker
import com.jiafenle.bta.data.LogStore
import com.jiafenle.bta.data.SettingsStore
import com.jiafenle.bta.ffmpeg.PlaybackSupport
import com.jiafenle.bta.priv.PrivilegeManager
import com.jiafenle.bta.priv.ShizukuBridge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

class BtaApp : Application() {

    lateinit var settings: SettingsStore
        private set
    lateinit var privilege: PrivilegeManager
        private set
    lateinit var fs: FsAccess
        private set
    lateinit var playback: PlaybackSupport
        private set
    lateinit var logs: LogStore
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        settings = SettingsStore(this)
        privilege = PrivilegeManager(this)
        fs = FsAccess { privilege.shell() }
        playback = PlaybackSupport(this, fs)
        logs = LogStore(this)
        ShizukuBridge.init()
        scheduleLogCleanup()
    }

    private fun scheduleLogCleanup() {
        runCatching {
            val request = PeriodicWorkRequestBuilder<LogCleanupWorker>(
                LogCleanupWorker.INTERVAL_DAYS,
                TimeUnit.DAYS,
            ).build()
            WorkManager.getInstance(this).enqueueUniquePeriodicWork(
                LogCleanupWorker.UNIQUE_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }
        CoroutineScope(Dispatchers.IO).launch {
            runCatching { logs.cleanupOlderThan(LogStore.RETENTION_DAYS) }
        }
    }

    companion object {
        lateinit var instance: BtaApp
            private set
    }
}
