package com.jiafenle.bta.data

import com.jiafenle.bta.data.model.CacheSource
import com.jiafenle.bta.data.model.CachedVideo
import com.jiafenle.bta.data.model.Quality
import com.jiafenle.bta.data.model.VideoCodec
import org.json.JSONObject
import java.io.File

/**
 * B 站缓存解析：
 * download/<avid>/c_<cid>/<quality>/video.m4s + audio.m4s，entry.json 记录元信息，
 * index.json 记录编码（codecid: 7=H.264, 12=HEVC, 13=AV1）。
 */
object BiliCacheParser {

    fun defaultRoots(): List<Pair<String, CacheSource>> = listOf(
        "/storage/emulated/0/Android/data/tv.danmaku.bili/download" to CacheSource.BILI_PHONE,
        "/storage/emulated/0/Android/data/tv.danmaku.bilibilihd/download" to CacheSource.BILI_HD,
        "/sdcard/Android/data/tv.danmaku.bili/download" to CacheSource.BILI_PHONE,
        "/sdcard/Android/data/tv.danmaku.bilibilihd/download" to CacheSource.BILI_HD,
    )

    fun effectiveRoots(customRoot: String): List<Pair<String, CacheSource>> {
        val roots = LinkedHashMap<String, CacheSource>()
        if (customRoot.isNotBlank()) roots[customRoot] = CacheSource.CUSTOM
        defaultRoots().forEach { (path, source) ->
            val canonical = runCatching { File(path).canonicalPath }.getOrDefault(path)
            if (!roots.keys.any { it == path || it == canonical }) roots[path] = source
        }
        return roots.map { it.key to it.value }
    }

    suspend fun scanRoot(
        fs: FsAccess,
        root: String,
        source: CacheSource,
        snapshot: Map<String, Long>? = null,
        onProgress: (String) -> Unit = {},
    ): List<CachedVideo> {
        onProgress("读取 $root")
        val files = snapshot ?: fs.snapshot(root) ?: return emptyList()
        if (files.isEmpty()) return emptyList()

        val entryPaths = files.keys.filter { it == "entry.json" || it.endsWith("/entry.json") }
        val mediaCandidates = files.keys.filter { rel ->
            val name = rel.substringAfterLast('/')
            name == "video.m4s" || name == "video.mp4" ||
                (name.endsWith(".blv") && name.substringBefore('.').toIntOrNull() == 0)
        }
        if (mediaCandidates.isEmpty()) return emptyList()

        val entryByDir = entryPaths.associateBy { it.substringBeforeLast('/', "") }
        val entryContents = fs.readTexts(entryPaths.map { "$root/$it" })

        val indexPaths = LinkedHashSet<String>()
        mediaCandidates.forEach { media ->
            val dir = media.substringBeforeLast('/', "")
            val index = if (dir.isEmpty()) "index.json" else "$dir/index.json"
            if (files.containsKey(index)) indexPaths.add(index)
        }
        val indexContents = fs.readTexts(indexPaths.map { "$root/$it" })

        val result = LinkedHashMap<String, CachedVideo>()
        mediaCandidates.forEach { media ->
            val mediaDirRel = media.substringBeforeLast('/', "")
            val entryDirRel = findEntryDir(mediaDirRel, entryByDir) ?: return@forEach
            val entryPathRel = entryByDir[entryDirRel] ?: return@forEach
            val entryJson = runCatching {
                JSONObject(entryContents["$root/$entryPathRel"] ?: "")
            }.getOrNull()

            val mediaName = media.substringAfterLast('/')
            val videoRel = media
            val audioRel = listOf("audio.m4s", "audio.mp4")
                .map { if (mediaDirRel.isEmpty()) it else "$mediaDirRel/$it" }
                .firstOrNull { files.containsKey(it) }

            val qualityTag = mediaDirRel.substringAfterLast('/').toIntOrNull()
                ?: entryJson?.optInt("type_tag", 0) ?: 0
            val quality = Quality.of(qualityTag)

            val indexJson = runCatching {
                JSONObject(indexContents["$root/${if (mediaDirRel.isEmpty()) "index.json" else "$mediaDirRel/index.json"}"] ?: "")
            }.getOrNull()
            val codecId = indexJson?.optJSONArray("video")
                ?.optJSONObject(0)
                ?.optInt("codecid", 0) ?: 0
            val codec = when {
                codecId != 0 -> VideoCodec.fromCodecId(codecId)
                mediaName.endsWith(".blv") -> VideoCodec.UNKNOWN
                else -> VideoCodec.UNKNOWN
            }

            val danmakuRel = if (entryDirRel.isEmpty()) "danmaku.xml" else "$entryDirRel/danmaku.xml"
            val title = entryJson?.optString("title").orEmpty().ifBlank {
                entryDirRel.substringBefore('/').ifBlank { "未命名缓存" }
            }
            val page = entryJson?.optJSONObject("page_data")
            val part = page?.optString("part").orEmpty().ifBlank { null }
            val size = listOfNotNull(
                files[videoRel],
                audioRel?.let { files[it] },
                files[danmakuRel],
                files[if (mediaDirRel.isEmpty()) "index.json" else "$mediaDirRel/index.json"],
            ).sum()

            val segments = files.keys.count { rel ->
                (mediaDirRel.isEmpty() || rel.startsWith("$mediaDirRel/")) &&
                    rel.substringBeforeLast('/') == mediaDirRel &&
                    rel.substringAfterLast('/').matches(Regex("\\d+\\.m4s"))
            }

            val id = "$root/$mediaDirRel"
            result[id] = CachedVideo(
                id = id,
                title = title,
                pageTitle = part,
                owner = entryJson?.optString("owner_name").orEmpty().ifBlank { null },
                coverUrl = entryJson?.optString("cover").orEmpty().ifBlank { null },
                avid = entryDirRel.substringBefore('/').toLongOrNull(),
                cid = page?.optLong("cid", 0)?.takeIf { it > 0 },
                quality = quality,
                codec = codec,
                dir = normalize("$root/$entryDirRel"),
                mediaDir = normalize("$root/$mediaDirRel"),
                videoFile = "$root/$videoRel",
                audioFile = audioRel?.let { "$root/$it" },
                danmakuFile = files[danmakuRel]?.let { "$root/$danmakuRel" },
                segments = segments,
                sizeBytes = size,
                durationMs = entryJson?.optLong("total_time_milli", 0) ?: 0,
                saveTimeMs = entryJson?.optLong("save_time", 0) ?: 0,
                completed = entryJson?.optBoolean("is_completed", true) ?: true,
                source = source,
            )
            onProgress("解析 ${result[id]?.title ?: ""}")
        }
        return result.values.sortedWith(
            compareByDescending<CachedVideo> { it.saveTimeMs }.thenBy { it.title },
        )
    }

    private fun normalize(path: String): String = path.trimEnd('/').ifBlank { "/" }

    private fun findEntryDir(mediaDirRel: String, entryByDir: Map<String, String>): String? {
        var dir = mediaDirRel
        repeat(4) {
            if (entryByDir.containsKey(dir)) return dir
            if (!dir.contains('/')) {
                if (entryByDir.containsKey("")) return ""
                return null
            }
            dir = dir.substringBeforeLast('/')
        }
        return null
    }
}
