package com.jiafenle.bta.ffmpeg

import java.io.File

/** 转码/封装模式 */
enum class EncodeMode(
    val key: String,
    val label: String,
    val detail: String,
    val videoCodec: String?,
    val extension: String,
) {
    COPY("COPY", "原样封装", "不重新编码，音视频直通合并为 MP4，速度最快", null, "mp4"),
    H264("H264", "H.264", "libx264 软件编码，兼容性最好", "libx264", "mp4"),
    HEVC("HEVC", "H.265 / HEVC", "libx265 编码，同等画质体积更小", "libx265", "mp4"),
    AV1("AV1", "AV1", "libaom-av1 编码，压缩率最高、软件编码较慢", "libaom-av1", "mp4"),
    AUDIO("AUDIO", "仅音频", "提取音轨并转码为 AAC", "none", "m4a"),
    ;

    companion object {
        fun fromKey(key: String?): EncodeMode = entries.firstOrNull { it.key == key } ?: COPY
    }
}

object FfmpegEngine {

    fun buildCommand(
        videoPath: String?,
        audioPath: String?,
        outputPath: String,
        mode: EncodeMode,
    ): String {
        val inputs = buildString {
            videoPath?.let { append(" -i ").append(quote(it)) }
            if (mode != EncodeMode.AUDIO || videoPath == null) {
                audioPath?.let { append(" -i ").append(quote(it)) }
            }
        }
        val out = quote(outputPath)
        val base = "-hide_banner -y$inputs -sn"

        return when (mode) {
            EncodeMode.COPY -> {
                if (videoPath != null && audioPath != null) {
                    "$base -map 0:v:0 -map 1:a:0 -c copy -movflags +faststart $out"
                } else {
                    "$base -c copy -movflags +faststart $out"
                }
            }

            EncodeMode.H264 -> {
                val maps = if (videoPath != null && audioPath != null) "-map 0:v:0 -map 1:a:0 " else ""
                "$base ${maps}-c:v libx264 -preset veryfast -crf 23 -pix_fmt yuv420p " +
                    "-c:a aac -b:a 192k -movflags +faststart $out"
            }

            EncodeMode.HEVC -> {
                val maps = if (videoPath != null && audioPath != null) "-map 0:v:0 -map 1:a:0 " else ""
                "$base ${maps}-c:v libx265 -preset fast -crf 26 -tag:v hvc1 -pix_fmt yuv420p " +
                    "-c:a aac -b:a 192k -movflags +faststart $out"
            }

            EncodeMode.AV1 -> {
                val maps = if (videoPath != null && audioPath != null) "-map 0:v:0 -map 1:a:0 " else ""
                "$base ${maps}-c:v libaom-av1 -crf 32 -b:v 0 -cpu-used 8 -row-mt 1 -pix_fmt yuv420p " +
                    "-c:a aac -b:a 192k -movflags +faststart $out"
            }

            EncodeMode.AUDIO -> {
                val source = audioPath ?: videoPath
                val input = if (source != null) " -i ${quote(source)}" else ""
                "-hide_banner -y$input -vn -c:a aac -b:a 192k $out"
            }
        }
    }

    fun quote(path: String): String = "'" + path.replace("'", "'\\''") + "'"

    fun outputFile(
        outputDir: File,
        title: String,
        mode: EncodeMode,
        existing: (File) -> Boolean = { it.exists() },
    ): File {
        outputDir.mkdirs()
        val safe = title
            .replace(Regex("[\\\\/:*?\"<>|\\n\\r\\t]"), "_")
            .trim()
            .take(60)
            .ifBlank { "BTA_输出" }
        val suffix = when (mode) {
            EncodeMode.COPY -> "合并"
            EncodeMode.H264 -> "H264"
            EncodeMode.HEVC -> "HEVC"
            EncodeMode.AV1 -> "AV1"
            EncodeMode.AUDIO -> "音频"
        }
        var candidate = File(outputDir, "${safe}_$suffix.${mode.extension}")
        var index = 2
        while (existing(candidate)) {
            candidate = File(outputDir, "${safe}_${suffix}_$index.${mode.extension}")
            index++
        }
        return candidate
    }
}
