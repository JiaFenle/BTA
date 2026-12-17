package com.jiafenle.bta.ffmpeg

import android.content.Context
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.ReturnCode
import com.jiafenle.bta.data.FsAccess
import com.jiafenle.bta.data.model.CachedVideo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

/**
 * 播放准备：B 站缓存的视频/音频是分离的 m4s 分片，直接播放可能没有声音。
 * 这里用 FFmpeg 快速无损封装成单个 MP4 / M4A，缓存在应用外部目录 Playback 中。
 */
class PlaybackSupport(
    private val context: Context,
    private val fs: FsAccess,
) {

    private val playbackDir: File
        get() = File(context.getExternalFilesDir(null), "Playback").apply { mkdirs() }

    private val workRoot: File
        get() = File(context.getExternalFilesDir(null), "playwork").apply { mkdirs() }

    suspend fun prepare(video: CachedVideo, audioOnly: Boolean): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                pruneCache()
                val key = hashKey(video, audioOnly)
                val extension = if (audioOnly) "m4a" else "mp4"
                val output = File(playbackDir, "$key.$extension")
                if (output.exists() && output.length() > 0) {
                    output.setLastModified(System.currentTimeMillis())
                    return@withContext Result.success(output.path)
                }

                val workDir = File(workRoot, key).apply {
                    deleteRecursively()
                    mkdirs()
                }
                try {
                    val videoCopy = copyToWork(video.videoFile, workDir)
                    val audioCopy = copyToWork(video.audioFile, workDir)

                    val command = if (audioOnly) {
                        val source = audioCopy ?: videoCopy
                            ?: return@withContext Result.failure(IllegalStateException("缓存中没有可用的音频"))
                        "-hide_banner -y -i ${FfmpegEngine.quote(source)} -vn -c:a copy " +
                            "-movflags +faststart ${FfmpegEngine.quote(output.path)}"
                    } else {
                        val main = videoCopy ?: audioCopy
                            ?: return@withContext Result.failure(IllegalStateException("缓存中没有可用的媒体文件"))
                        if (audioCopy != null && videoCopy != null) {
                            "-hide_banner -y -i ${FfmpegEngine.quote(main)} -i ${FfmpegEngine.quote(audioCopy)} " +
                                "-map 0:v:0 -map 1:a:0 -c copy -movflags +faststart ${FfmpegEngine.quote(output.path)}"
                        } else {
                            "-hide_banner -y -i ${FfmpegEngine.quote(main)} " +
                                "-c copy -movflags +faststart ${FfmpegEngine.quote(output.path)}"
                        }
                    }

                    var session = FFmpegKit.execute(command)
                    var success = ReturnCode.isSuccess(session.returnCode) &&
                        output.exists() && output.length() > 0

                    // 某些音轨（如 ec-3）无法直接拷贝进 M4A，回退到 AAC 转码
                    if (!success && audioOnly) {
                        output.delete()
                        val source = audioCopy ?: videoCopy
                        if (source != null) {
                            val fallback = "-hide_banner -y -i ${FfmpegEngine.quote(source)} " +
                                "-vn -c:a aac -b:a 192k -movflags +faststart ${FfmpegEngine.quote(output.path)}"
                            session = FFmpegKit.execute(fallback)
                            success = ReturnCode.isSuccess(session.returnCode) &&
                                output.exists() && output.length() > 0
                        }
                    }

                    if (success) {
                        Result.success(output.path)
                    } else {
                        output.delete()
                        val tail = session.output?.trim()?.takeLast(300).orEmpty()
                        Result.failure(
                            IllegalStateException(tail.ifBlank { "FFmpeg 无法封装该缓存" }),
                        )
                    }
                } finally {
                    runCatching { workDir.deleteRecursively() }
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    private suspend fun copyToWork(path: String?, workDir: File): String? {
        if (path == null) return null
        val source = File(path)
        val target = File(workDir, source.name)
        val direct = runCatching {
            if (source.canRead()) {
                source.copyTo(target, overwrite = true)
                true
            } else false
        }.getOrDefault(false)
        if (direct) return target.path
        val copied = fs.copy(path, workDir.path)
        return if (copied && target.exists() && target.length() > 0) target.path else null
    }

    private fun hashKey(video: CachedVideo, audioOnly: Boolean): String {
        val raw = "${video.id}|${video.sizeBytes}|${video.saveTimeMs}|$audioOnly"
        val digest = MessageDigest.getInstance("MD5").digest(raw.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }.take(20)
    }

    private fun pruneCache() {
        val files = playbackDir.listFiles()?.filter { it.isFile } ?: return
        val limit = 1_500L * 1024 * 1024
        var total = files.sumOf { it.length() }
        if (total <= limit) return
        files.sortedBy { it.lastModified() }.forEach { file ->
            if (total > limit) {
                total -= file.length()
                runCatching { file.delete() }
            }
        }
    }
}
