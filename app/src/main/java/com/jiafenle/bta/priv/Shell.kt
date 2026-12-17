package com.jiafenle.bta.priv

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Shell 执行结果 */
data class ShellResult(
    val code: Int,
    val stdout: String,
    val stderr: String,
) {
    val ok: Boolean get() = code == 0
    val output: String get() = stdout.trim()
    val message: String get() = (stderr.ifBlank { stdout }).trim()
}

fun failedResult(message: String): ShellResult = ShellResult(-1, "", message)

/** Shell 执行器：Root / Shizuku / ADB 共享同一接口 */
interface ShellRunner {
    val label: String
    suspend fun exec(command: String, timeoutMs: Long = 20_000): ShellResult
    fun close() {}
}

/** 单引号包裹，供 sh 使用 */
fun shQuote(value: String): String = "'" + value.replace("'", "'\\''") + "'"

internal suspend fun collectProcess(
    process: Process,
    timeoutMs: Long,
): ShellResult = withContext(Dispatchers.IO) {
    try {
        coroutineScope {
            val out = async { process.inputStream.bufferedReader().use { it.readText() } }
            val err = async { process.errorStream.bufferedReader().use { it.readText() } }
            val finished = process.waitFor(timeoutMs, TimeUnit.MILLISECONDS)
            if (!finished) {
                process.destroy()
                return@coroutineScope ShellResult(-1, out.await(), "命令超时（${timeoutMs / 1000}s）")
            }
            ShellResult(process.exitValue(), out.await(), err.await())
        }
    } catch (e: IOException) {
        ShellResult(-1, "", e.message ?: "无法执行命令")
    } catch (e: Exception) {
        ShellResult(-1, "", e.message ?: "执行失败")
    }
}

class RootShell : ShellRunner {
    override val label = "Root"

    override suspend fun exec(command: String, timeoutMs: Long): ShellResult =
        withContext(Dispatchers.IO) {
            try {
                val process = ProcessBuilder("su", "-c", command)
                    .redirectErrorStream(false)
                    .start()
                collectProcess(process, timeoutMs)
            } catch (e: Exception) {
                failedResult("未检测到 su（Root 不可用）")
            }
        }
}
