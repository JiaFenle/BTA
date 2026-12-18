package com.jiafenle.bta.ffmpeg

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID

enum class JobStatus(val label: String) {
    QUEUED("排队中"),
    PREPARING("准备中"),
    RUNNING("转码中"),
    SUCCESS("已完成"),
    FAILED("失败"),
    CANCELLED("已取消"),
    ;

    val finished: Boolean get() = this == SUCCESS || this == FAILED || this == CANCELLED
}

data class TranscodeJob(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val mode: EncodeMode,
    val videoFile: String?,
    val audioFile: String?,
    val durationMs: Long,
    val sourceBytes: Long,
    val outputDir: String,
    val status: JobStatus = JobStatus.QUEUED,
    val progress: Float = 0f,
    val speed: String = "",
    val message: String = "",
    val log: String = "",
    /** 持久化到 Logs 目录的日志文件路径 */
    val logFile: String? = null,
    val outputPath: String? = null,
    val outputBytes: Long = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val finishedAt: Long = 0,
)

object JobRepository {
    private val _jobs = MutableStateFlow<List<TranscodeJob>>(emptyList())
    val jobs: StateFlow<List<TranscodeJob>> = _jobs.asStateFlow()

    fun add(job: TranscodeJob) {
        _jobs.update { listOf(job) + it }
    }

    fun get(id: String): TranscodeJob? = _jobs.value.firstOrNull { it.id == id }

    fun update(id: String, block: (TranscodeJob) -> TranscodeJob) {
        _jobs.update { list ->
            list.map { if (it.id == id) block(it) else it }
        }
    }

    fun cancel(id: String) {
        update(id) {
            if (it.status.finished) it else it.copy(
                status = JobStatus.CANCELLED,
                message = "已取消",
                finishedAt = System.currentTimeMillis(),
            )
        }
    }

    fun remove(id: String) {
        _jobs.update { list -> list.filterNot { it.id == id } }
    }

    fun clearFinished() {
        _jobs.update { list -> list.filterNot { it.status.finished } }
    }

    val activeCount: Int
        get() = _jobs.value.count { !it.status.finished }
}
