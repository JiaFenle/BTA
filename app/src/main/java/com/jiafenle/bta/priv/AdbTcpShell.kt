package com.jiafenle.bta.priv

import android.util.Base64
import com.tananaev.adblib.AdbBase64
import com.tananaev.adblib.AdbConnection
import com.tananaev.adblib.AdbCrypto
import com.tananaev.adblib.AdbStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.TimeUnit

object AdbKeys {
    private val base64 = object : AdbBase64 {
        override fun encodeToString(data: ByteArray): String =
            Base64.encodeToString(data, Base64.NO_WRAP)
    }

    fun load(keyDir: File): AdbCrypto {
        keyDir.mkdirs()
        val priv = File(keyDir, "adbkey")
        val pub = File(keyDir, "adbkey.pub")
        return if (priv.exists() && pub.exists()) {
            runCatching { AdbCrypto.loadAdbKeyPair(base64, priv, pub) }
                .getOrElse { generate(priv, pub) }
        } else {
            generate(priv, pub)
        }
    }

    private fun generate(priv: File, pub: File): AdbCrypto =
        AdbCrypto.generateAdbKeyPair(base64).also { it.saveAdbKeyPair(priv, pub) }
}

/** 通过 TCP 连接 adbd（无线调试 / adb tcpip 5555） */
class AdbTcpShell(
    private val host: String,
    private val port: Int,
    private val keyDir: File,
) : ShellRunner {

    override val label = "ADB $host:$port"

    private var socket: Socket? = null
    private var connection: AdbConnection? = null
    private val mutex = Mutex()

    @Volatile
    private var connected = false

    suspend fun connect(timeoutMs: Long = 30_000): ShellResult = withContext(Dispatchers.IO) {
        mutex.withLock {
            closeInternal()
            try {
                val s = Socket()
                s.tcpNoDelay = true
                s.connect(InetSocketAddress(host, port), 8_000)
                val conn = AdbConnection.create(s, AdbKeys.load(keyDir))
                val ok = conn.connect(timeoutMs, TimeUnit.MILLISECONDS, true)
                if (!ok) {
                    runCatching { conn.close() }
                    runCatching { s.close() }
                    return@withLock failedResult("ADB 认证失败，请在手机上允许 USB 调试授权")
                }
                socket = s
                connection = conn
                connected = true
                ShellResult(0, "connected", "")
            } catch (e: Exception) {
                closeInternal()
                failedResult("连接失败：${e.message ?: e.javaClass.simpleName}（请确认无线调试已开启且端口正确）")
            }
        }
    }

    fun isConnected(): Boolean = connected

    override suspend fun exec(command: String, timeoutMs: Long): ShellResult = withContext(Dispatchers.IO) {
        mutex.withLock {
            val conn = connection
            if (conn == null || !connected) return@withLock failedResult("ADB 未连接")
            var stream: AdbStream? = null
            try {
                val wrapped = "$command; printf '\\n__BTA_EXIT:%d\\n' \$?"
                stream = conn.open("shell:$wrapped")
                val buffer = ByteArrayOutputStream()
                val reader = Thread {
                    try {
                        while (true) {
                            val chunk = stream?.read() ?: break
                            if (chunk.isEmpty()) break
                            buffer.write(chunk)
                            if (buffer.size() > 16 * 1024 * 1024) break
                        }
                    } catch (_: Exception) {
                    }
                }
                reader.isDaemon = true
                reader.start()
                reader.join(timeoutMs)
                if (reader.isAlive) {
                    runCatching { stream?.close() }
                    reader.join(1_500)
                    return@withLock failedResult("命令超时（${timeoutMs / 1000}s）")
                }
                val raw = String(buffer.toByteArray(), Charsets.UTF_8)
                val parsed = parse(raw)
                parsed
            } catch (e: Exception) {
                failedResult(e.message ?: "ADB 执行失败")
            } finally {
                runCatching { stream?.close() }
            }
        }
    }

    private fun parse(raw: String): ShellResult {
        val marker = "__BTA_EXIT:"
        val idx = raw.lastIndexOf(marker)
        if (idx < 0) return ShellResult(0, raw, "")
        val codeText = raw.substring(idx + marker.length).trim().takeWhile { it.isDigit() || it == '-' }
        val code = codeText.toIntOrNull() ?: 0
        val body = raw.substring(0, idx).trimEnd('\n', '\r')
        return ShellResult(code, body, if (code == 0) "" else body)
    }

    private fun closeInternal() {
        runCatching { connection?.close() }
        runCatching { socket?.close() }
        connection = null
        socket = null
        connected = false
    }

    override fun close() = closeInternal()
}
