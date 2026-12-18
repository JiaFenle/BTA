package com.jiafenle.bta.data

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.jiafenle.bta.ffmpeg.TranscodeJob
import com.jiafenle.bta.util.Fmt
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 转码日志持久化：日志保存在应用外部目录 Logs 中，可导出分享，并每 7 天清理一次。
 */
class LogStore(private val context: Context) {

    companion object {
        const val RETENTION_DAYS = 7L
        private const val EXPORT_PREFIX = "bta-logs-"
    }

    private val dir: File
        get() = File(context.getExternalFilesDir(null), "Logs").apply { mkdirs() }

    fun writeJobLog(job: TranscodeJob, fullLog: String?): File? = runCatching {
        dir.mkdirs()
        val time = job.finishedAt.takeIf { it > 0 } ?: System.currentTimeMillis()
        val file = File(dir, logFileName(job, time))
        val content = buildString {
            appendLine("BTA 转码日志")
            appendLine("生成时间: ${Fmt.date(System.currentTimeMillis())}")
            appendLine("任务 ID: ${job.id}")
            appendLine("标题: ${job.title}")
            appendLine("模式: ${job.mode.label} (${job.mode.key})")
            appendLine("状态: ${job.status.label}")
            appendLine("消息: ${job.message}")
            appendLine("源视频: ${job.videoFile ?: "-"}")
            appendLine("源音频: ${job.audioFile ?: "-"}")
            appendLine("输出文件: ${job.outputPath ?: "-"}")
            appendLine("源大小: ${Fmt.bytes(job.sourceBytes)}")
            appendLine("输出大小: ${Fmt.bytes(job.outputBytes)}")
            appendLine("创建时间: ${Fmt.date(job.createdAt)}")
            appendLine("结束时间: ${if (job.finishedAt > 0) Fmt.date(job.finishedAt) else "-"}")
            appendLine()
            appendLine("========== FFmpeg 输出 ==========")
            appendLine(fullLog?.trimEnd().orEmpty().ifBlank { job.log.trimEnd().ifBlank { "(无输出)" } })
        }
        file.writeText(content)
        file
    }.getOrNull()

    private fun logFileName(job: TranscodeJob, timeMs: Long): String {
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date(timeMs))
        val safeTitle = job.title
            .replace(Regex("[\\\\/:*?\"<>|\\r\\n\\t]"), "_")
            .trim()
            .take(40)
            .ifBlank { "job" }
        return "${stamp}_${job.mode.key}_$safeTitle.log"
    }

    fun listLogs(): List<File> =
        dir.listFiles()
            ?.filter { it.isFile && it.extension == "log" && !it.name.startsWith(EXPORT_PREFIX) }
            ?.sortedByDescending { it.lastModified() }
            ?: emptyList()

    fun stats(): Pair<Int, Long> {
        val files = listLogs()
        return files.size to files.sumOf { it.length() }
    }

    /** 删除超过 retentionDays 天的日志文件，返回删除数量 */
    fun cleanupOlderThan(retentionDays: Long = RETENTION_DAYS): Int {
        val cutoff = System.currentTimeMillis() - retentionDays * 24L * 60L * 60L * 1000L
        val files = dir.listFiles()?.filter { it.isFile } ?: return 0
        var removed = 0
        files.forEach { file ->
            if (file.lastModified() < cutoff && runCatching { file.delete() }.getOrDefault(false)) {
                removed++
            }
        }
        return removed
    }

    /** 合并所有日志为一个文本文件用于导出 */
    fun exportAll(): File? {
        val files = listLogs()
        if (files.isEmpty()) return null
        return runCatching {
            val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
            val out = File(dir, "$EXPORT_PREFIX$stamp.txt")
            out.writeText(
                files.joinToString("\n\n\n") { file ->
                    "===== ${file.name} =====\n${runCatching { file.readText() }.getOrDefault("")}"
                },
            )
            out
        }.getOrNull()
    }

    fun share(file: File) {
        runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, file.name)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(intent, "导出日志").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        }
    }
}
