package com.jiafenle.bta.data

import com.jiafenle.bta.priv.ShellRunner
import com.jiafenle.bta.priv.shQuote
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 文件访问层：优先直接访问，失败时回退到已启用的提权 Shell。
 */
class FsAccess(private val shellProvider: () -> ShellRunner?) {

    fun canReadDirectly(path: String): Boolean {
        val file = File(path)
        return file.exists() && file.canRead()
    }

    suspend fun exists(path: String): Boolean = withContext(Dispatchers.IO) {
        val file = File(path)
        if (file.exists()) return@withContext true
        val shell = shellProvider() ?: return@withContext false
        shell.exec("test -e ${shQuote(path)}", 15_000).ok
    }

    /** 返回 root 下所有文件的相对路径 → 字节大小 */
    suspend fun snapshot(root: String): Map<String, Long>? = withContext(Dispatchers.IO) {
        val dir = File(root)
        if (dir.isDirectory && dir.canRead()) {
            val direct = runCatching {
                val map = HashMap<String, Long>()
                dir.walkTopDown().maxDepth(6).forEach { file ->
                    if (file.isFile) {
                        val rel = file.relativeTo(dir).path
                        map[rel] = file.length()
                    }
                }
                map
            }.getOrNull()
            if (direct != null && direct.isNotEmpty()) return@withContext direct
        }
        val shell = shellProvider() ?: return@withContext null
        val result = shell.exec(
            "cd ${shQuote(root)} 2>/dev/null && du -ak . 2>/dev/null",
            90_000,
        )
        if (!result.ok || result.stdout.isBlank()) return@withContext null
        val map = HashMap<String, Long>()
        result.stdout.lineSequence().forEach { line ->
            val tab = line.indexOf('\t')
            if (tab <= 0) return@forEach
            val kb = line.substring(0, tab).toLongOrNull() ?: return@forEach
            var path = line.substring(tab + 1)
            if (path.startsWith("./")) path = path.substring(2)
            if (path.isBlank() || path == "." || path == "..") return@forEach
            map[path] = kb * 1024
        }
        map
    }

    suspend fun readText(path: String): String? = withContext(Dispatchers.IO) {
        val file = File(path)
        if (file.canRead()) {
            return@withContext runCatching { file.readText() }.getOrNull()
        }
        val shell = shellProvider() ?: return@withContext null
        val result = shell.exec("cat ${shQuote(path)}", 30_000)
        if (result.ok) result.stdout else null
    }

    /** 批量读取文本，一次 shell 调用完成，避免大量进程开销 */
    suspend fun readTexts(paths: List<String>): Map<String, String> = withContext(Dispatchers.IO) {
        val map = HashMap<String, String>()
        val missing = ArrayList<String>()
        paths.forEach { path ->
            val file = File(path)
            if (file.canRead()) {
                runCatching { file.readText() }.onSuccess { map[path] = it }
                    .onFailure { missing.add(path) }
            } else {
                missing.add(path)
            }
        }
        val shell = shellProvider()
        if (shell != null && missing.isNotEmpty()) {
            missing.chunked(60).forEach { chunk ->
                val command = buildString {
                    append("for f in ")
                    chunk.forEach { append(shQuote(it)).append(' ') }
                    append("; do printf '\\n@@BTA_FILE@@%s@@\\n' \"\$f\"; cat \"\$f\" 2>/dev/null; done")
                }
                val result = shell.exec(command, 90_000)
                if (result.ok && result.stdout.isNotBlank()) {
                    parseSections(result.stdout).forEach { (p, text) -> map[p] = text }
                }
            }
        }
        map
    }

    private fun parseSections(raw: String): Map<String, String> {
        val map = HashMap<String, String>()
        val marker = "@@BTA_FILE@@"
        var current: String? = null
        val buffer = StringBuilder()
        raw.lineSequence().forEach { line ->
            if (line.startsWith(marker) && line.endsWith("@@") && line.length > marker.length + 2) {
                current?.let { map[it] = buffer.toString() }
                buffer.clear()
                current = line.substring(marker.length, line.length - 2)
            } else {
                if (buffer.isNotEmpty()) buffer.append('\n')
                buffer.append(line)
            }
        }
        current?.let { map[it] = buffer.toString() }
        return map
    }

    suspend fun copy(src: String, dstDir: String): Boolean = withContext(Dispatchers.IO) {
        val source = File(src)
        val target = File(dstDir, source.name)
        runCatching { File(dstDir).mkdirs() }
        if (source.canRead()) {
            return@withContext runCatching {
                source.copyTo(target, overwrite = true)
                true
            }.getOrDefault(false)
        }
        val shell = shellProvider() ?: return@withContext false
        val result = shell.exec(
            "mkdir -p ${shQuote(dstDir)} && cp -f ${shQuote(src)} ${shQuote(target.path)} " +
                "&& chmod 0644 ${shQuote(target.path)}",
            600_000,
        )
        result.ok && File(target.path).exists()
    }

    suspend fun delete(path: String): Boolean = withContext(Dispatchers.IO) {
        val file = File(path)
        if (file.exists() && runCatching { file.deleteRecursively() }.getOrDefault(false)) {
            return@withContext true
        }
        val shell = shellProvider() ?: return@withContext false
        shell.exec("rm -rf ${shQuote(path)}", 60_000).ok
    }

    fun size(path: String): Long = runCatching { File(path).length() }.getOrDefault(0L)
}
