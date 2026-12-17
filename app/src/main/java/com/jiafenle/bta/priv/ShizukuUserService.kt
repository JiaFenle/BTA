package com.jiafenle.bta.priv

import android.app.Service
import android.content.Intent
import android.os.IBinder

/**
 * 由 Shizuku 以 shell 身份启动的用户服务，用于执行 shell 命令。
 */
class ShizukuUserService : Service() {

    private val binder = object : IShizukuShell.Stub() {
        override fun exec(command: String): String {
            return try {
                val process = ProcessBuilder("sh", "-c", command)
                    .redirectErrorStream(true)
                    .start()
                val output = process.inputStream.bufferedReader().use { it.readText() }
                process.waitFor()
                "$output\n__BTA_EXIT:${process.exitValue()}"
            } catch (e: Exception) {
                "error: ${e.message}\n__BTA_EXIT:-1"
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder = binder
}
