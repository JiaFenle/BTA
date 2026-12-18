package com.jiafenle.bta.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.FFmpegSession
import com.arthenica.ffmpegkit.ReturnCode
import com.arthenica.ffmpegkit.Statistics
import com.jiafenle.bta.BtaApp
import com.jiafenle.bta.R
import com.jiafenle.bta.data.FsAccess
import com.jiafenle.bta.ffmpeg.EncodeMode
import com.jiafenle.bta.ffmpeg.FfmpegEngine
import com.jiafenle.bta.ffmpeg.JobRepository
import com.jiafenle.bta.ffmpeg.JobStatus
import com.jiafenle.bta.ffmpeg.TranscodeJob
import com.jiafenle.bta.util.Fmt
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.util.concurrent.ConcurrentHashMap

class TranscodeService : Service() {

    companion object {
        const val ACTION_START = "com.jiafenle.bta.action.START"
        const val ACTION_CANCEL = "com.jiafenle.bta.action.CANCEL"
        const val EXTRA_ID = "job_id"
        private const val CHANNEL_ID = "bta_transcode"
        private const val NOTIFICATION_ID = 4210

        fun start(context: Context, jobId: String) {
            val intent = Intent(context, TranscodeService::class.java)
                .setAction(ACTION_START)
                .putExtra(EXTRA_ID, jobId)
            ContextCompat.startForegroundService(context, intent)
        }

        fun cancel(context: Context, jobId: String) {
            val intent = Intent(context, TranscodeService::class.java)
                .setAction(ACTION_CANCEL)
                .putExtra(EXTRA_ID, jobId)
            context.startService(intent)
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val queue = Mutex()
    private val sessionIds = ConcurrentHashMap<String, Long>()
    private val sessionLogs = ConcurrentHashMap<String, StringBuilder>()
    private var currentJobId: String? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CANCEL -> {
                val id = intent.getStringExtra(EXTRA_ID)
                if (id != null) {
                    sessionIds[id]?.let { FFmpegKit.cancel(it) }
                    JobRepository.cancel(id)
                    notifyProgress()
                    stopIfIdle()
                }
                return START_NOT_STICKY
            }
            ACTION_START -> {
                val id = intent.getStringExtra(EXTRA_ID) ?: return START_NOT_STICKY
                startForeground(NOTIFICATION_ID, buildNotification("准备转码", "正在初始化任务…", 0f))
                scope.launch {
                    queue.withLock { process(id) }
                    stopIfIdle()
                }
            }
            else -> return START_NOT_STICKY
        }
        return START_NOT_STICKY
    }

    private suspend fun process(jobId: String) {
        val job = JobRepository.get(jobId) ?: return
        if (job.status == JobStatus.CANCELLED) return
        currentJobId = jobId
        JobRepository.update(jobId) {
            it.copy(status = JobStatus.PREPARING, message = "读取缓存文件", progress = 0.02f)
        }
        notifyProgress()

        val app = application as BtaApp
        val fs: FsAccess = app.fs
        val workDir = File(getExternalFilesDir(null), "work/$jobId")
        runCatching { workDir.deleteRecursively() }
        workDir.mkdirs()

        val video = copyInput(fs, job.videoFile, workDir)
        if (video == null) {
            runCatching { workDir.deleteRecursively() }
            finishJob(jobId, "无法读取缓存视频文件，请先在设置中启用提权并确认可访问 Android/data")
            return
        }
        if (JobRepository.get(jobId)?.status == JobStatus.CANCELLED) {
            runCatching { workDir.deleteRecursively() }
            persistLog(app, jobId, null)
            return
        }
        val audio = copyInput(fs, job.audioFile, workDir)
        val output = FfmpegEngine.outputFile(File(job.outputDir), job.title, job.mode) { it.exists() }
        val command = FfmpegEngine.buildCommand(video, audio, output.path, job.mode)
        sessionLogs[jobId] = StringBuilder("ffmpeg $command\n")

        JobRepository.update(jobId) {
            it.copy(
                status = JobStatus.RUNNING,
                message = "FFmpeg 处理中",
                progress = 0.05f,
                log = "ffmpeg $command\n",
            )
        }
        notifyProgress()

        val done = CompletableDeferred<Unit>()
        val session: FFmpegSession = FFmpegKit.executeAsync(
            command,
            { finished -> onComplete(jobId, finished, output, done) },
            { log -> appendLog(jobId, log.message ?: "") },
            { statistics -> onStatistics(jobId, statistics, job.durationMs) },
        )
        sessionIds[jobId] = session.sessionId
        if (JobRepository.get(jobId)?.status == JobStatus.CANCELLED) {
            FFmpegKit.cancel(session.sessionId)
        }
        // 串行执行：等待当前任务真正结束再释放队列锁
        done.await()
    }

    private fun copyInput(fs: FsAccess, path: String?, workDir: File): String? {
        if (path == null) return null
        if (!fs.canReadDirectly(path)) {
            val ok = runBlockingCopy(fs, path, workDir)
            if (!ok) return null
        } else {
            val target = File(workDir, File(path).name)
            val copied = runCatching { File(path).copyTo(target, overwrite = true) }.isSuccess
            if (!copied) {
                val ok = runBlockingCopy(fs, path, workDir)
                if (!ok) return null
            }
        }
        return File(workDir, File(path).name).path
    }

    private fun runBlockingCopy(fs: FsAccess, path: String, workDir: File): Boolean {
        var result = false
        kotlinx.coroutines.runBlocking { result = fs.copy(path, workDir.path) }
        return result
    }

    private fun onStatistics(jobId: String, statistics: Statistics, durationMs: Long) {
        val job = JobRepository.get(jobId) ?: return
        if (job.status != JobStatus.RUNNING) return
        val time = statistics.time.toLong()
        val progress = if (durationMs > 0) {
            (time.toFloat() / durationMs.toFloat()).coerceIn(0.05f, 0.99f)
        } else 0.5f
        val speed = if (statistics.speed > 0) {
            String.format(java.util.Locale.US, "%.2fx", statistics.speed)
        } else ""
        JobRepository.update(jobId) {
            it.copy(progress = progress, speed = speed, message = "${Fmt.duration(time)} / ${Fmt.duration(durationMs)}")
        }
        notifyProgress()
    }

    private fun appendLog(jobId: String, line: String) {
        if (line.isBlank()) return
        val buffer = sessionLogs.getOrPut(jobId) { StringBuilder() }
        synchronized(buffer) {
            buffer.append(line).append('\n')
            // 完整日志最多保留 2MB，超出时丢弃最早内容
            if (buffer.length > 2_000_000) {
                buffer.delete(0, buffer.length - 1_000_000)
            }
        }
        JobRepository.update(jobId) { job ->
            val merged = (job.log + line + "\n")
            job.copy(log = if (merged.length > 6000) merged.takeLast(6000) else merged)
        }
    }

    /** 把任务日志写入 Logs 目录，并记录文件路径 */
    private fun persistLog(app: BtaApp, jobId: String, fullLog: String?) {
        val job = JobRepository.get(jobId) ?: return
        val file = app.logs.writeJobLog(job, fullLog)
        if (file != null) {
            JobRepository.update(jobId) { it.copy(logFile = file.path) }
        }
    }

    private fun onComplete(
        jobId: String,
        session: FFmpegSession,
        output: File,
        done: CompletableDeferred<Unit>,
    ) {
        try {
            val job = JobRepository.get(jobId) ?: return
            val success = ReturnCode.isSuccess(session.returnCode) && output.exists() && output.length() > 0
            val tail = session.output?.takeLast(2500).orEmpty()
            when {
                job.status == JobStatus.CANCELLED -> {
                    output.delete()
                    JobRepository.update(jobId) {
                        it.copy(status = JobStatus.CANCELLED, message = "已取消", finishedAt = System.currentTimeMillis())
                    }
                }
                success -> JobRepository.update(jobId) {
                    it.copy(
                        status = JobStatus.SUCCESS,
                        progress = 1f,
                        message = "输出 ${Fmt.bytes(output.length())}",
                        outputPath = output.path,
                        outputBytes = output.length(),
                        log = (it.log + "\n" + tail).takeLast(6000),
                        finishedAt = System.currentTimeMillis(),
                    )
                }
                else -> JobRepository.update(jobId) {
                    it.copy(
                        status = JobStatus.FAILED,
                        message = "FFmpeg 返回 ${session.returnCode?.value ?: -1}",
                        log = (it.log + "\n" + tail).takeLast(6000),
                        finishedAt = System.currentTimeMillis(),
                    )
                }
            }
            sessionIds.remove(jobId)
            currentJobId = null
            val fullLog = sessionLogs[jobId]?.toString()
            persistLog(application as BtaApp, jobId, fullLog)
            runCatching { File(getExternalFilesDir(null), "work/$jobId").deleteRecursively() }
            notifyProgress()
            stopIfIdle()
        } finally {
            sessionLogs.remove(jobId)
            done.complete(Unit)
        }
    }

    private fun finishJob(jobId: String, message: String) {
        JobRepository.update(jobId) {
            it.copy(
                status = JobStatus.FAILED,
                message = message,
                progress = 0f,
                finishedAt = System.currentTimeMillis(),
            )
        }
        persistLog(application as BtaApp, jobId, null)
        notifyProgress()
    }

    private fun stopIfIdle() {
        if (JobRepository.activeCount == 0) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun notifyProgress() {
        val job = currentJobId?.let { JobRepository.get(it) }
            ?: JobRepository.jobs.value.firstOrNull { !it.status.finished }
            ?: return
        val notification = buildNotification(
            title = if (job.status == JobStatus.RUNNING) "正在处理 · ${job.mode.label}" else "BTA 转码",
            text = "${job.title} · ${job.status.label} ${(job.progress * 100).toInt()}%",
            progress = job.progress,
        )
        runCatching {
            NotificationManagerCompat.from(this).notify(NOTIFICATION_ID, notification)
        }
    }

    private fun buildNotification(title: String, text: String, progress: Float) =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_bta)
            .setContentTitle(title)
            .setContentText(text)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setProgress(100, (progress * 100).toInt(), progress <= 0f)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                "转码任务",
                NotificationManager.IMPORTANCE_LOW,
            ).apply { description = "BTA 的 FFmpeg 转码进度" }
            manager.createNotificationChannel(channel)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
