package com.jiafenle.bta.data.model

/** B 站清晰度标识 */
enum class Quality(val tag: Int, val label: String) {
    Q8K(127, "8K"),
    Q4K(120, "4K"),
    Q1080P60(116, "1080P60"),
    Q1080P_PLUS(112, "1080P+"),
    Q1080P(80, "1080P"),
    Q720P60(74, "720P60"),
    Q720P(64, "720P"),
    Q480P(32, "480P"),
    Q360P(16, "360P"),
    UNKNOWN(0, "未知");

    companion object {
        fun of(tag: Int): Quality = entries.firstOrNull { it.tag == tag } ?: UNKNOWN
        fun ofLabel(text: String?): Quality =
            entries.firstOrNull { it.name == text || it.label == text } ?: UNKNOWN
    }
}

/** 视频编码格式 */
enum class VideoCodec(val label: String) {
    AVC("H.264"),
    HEVC("H.265"),
    AV1("AV1"),
    UNKNOWN("未知");

    companion object {
        fun fromCodecId(id: Int): VideoCodec = when (id) {
            7 -> AVC
            12 -> HEVC
            13 -> AV1
            else -> UNKNOWN
        }

        fun fromFileName(name: String): VideoCodec = when {
            name.contains("av1", true) -> AV1
            name.contains("hevc", true) || name.contains("h265", true) -> HEVC
            name.contains("h264", true) || name.contains("avc", true) -> AVC
            else -> UNKNOWN
        }
    }
}

/**
 * 一条 B 站缓存视频（某清晰度下的一份音视频资源）。
 */
data class CachedVideo(
    val id: String,
    val title: String,
    val pageTitle: String?,
    val owner: String?,
    val coverUrl: String?,
    val avid: Long?,
    val cid: Long?,
    val quality: Quality,
    val codec: VideoCodec,
    /** 缓存条目根目录（包含 entry.json 的目录） */
    val dir: String,
    /** 音视频文件所在的清晰度目录 */
    val mediaDir: String,
    val videoFile: String?,
    val audioFile: String?,
    val danmakuFile: String?,
    val segments: Int,
    val sizeBytes: Long,
    val durationMs: Long,
    val saveTimeMs: Long,
    val completed: Boolean,
    val source: CacheSource,
) {
    val displayTitle: String
        get() = if (!pageTitle.isNullOrBlank() && pageTitle != title) "$title · $pageTitle" else title

    val hasAudio: Boolean get() = audioFile != null
}

enum class CacheSource(val label: String) {
    BILI_PHONE("哔哩哔哩"),
    BILI_HD("哔哩哔哩 HD"),
    CUSTOM("自定义目录"),
}
