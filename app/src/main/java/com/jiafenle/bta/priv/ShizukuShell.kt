package com.jiafenle.bta.priv

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku

/** Shizuku 运行状态 */
data class ShizukuState(
    val binderAlive: Boolean = false,
    val permission: Boolean = false,
    val version: String = "",
    val uid: Int = -1,
) {
    val ready: Boolean get() = binderAlive && permission
}

object ShizukuBridge {
    private const val REQUEST_CODE = 4210

    private val _state = MutableStateFlow(ShizukuState())
    val state: StateFlow<ShizukuState> = _state.asStateFlow()

    private var initialized = false

    private val binderReceived = Shizuku.OnBinderReceivedListener { refresh() }
    private val binderDead = Shizuku.OnBinderDeadListener { refresh() }
    private val permissionResult =
        Shizuku.OnRequestPermissionResultListener { _, grantResult ->
            _state.value = _state.value.copy(
                permission = grantResult == PackageManager.PERMISSION_GRANTED,
            )
            refresh()
        }

    fun init() {
        if (initialized) return
        initialized = true
        runCatching {
            Shizuku.addBinderReceivedListenerSticky(binderReceived)
            Shizuku.addBinderDeadListener(binderDead)
            Shizuku.addRequestPermissionResultListener(permissionResult)
        }
        refresh()
    }

    fun refresh() {
        val binder = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        val granted = if (binder) {
            runCatching {
                Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
            }.getOrDefault(false)
        } else false
        val version = if (binder) {
            runCatching { Shizuku.getVersion().toString() }.getOrDefault("")
        } else ""
        val uid = if (binder && granted) {
            runCatching { Shizuku.getUid() }.getOrDefault(-1)
        } else -1
        _state.value = ShizukuState(binder, granted, version, uid)
    }

    /** 从 Activity 调用以弹出授权 */
    fun requestPermission() {
        runCatching {
            if (Shizuku.pingBinder() && !Shizuku.isPreV11() &&
                Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED
            ) {
                Shizuku.requestPermission(REQUEST_CODE)
            }
        }
    }

    fun canRequestPermission(): Boolean = runCatching {
        Shizuku.pingBinder() && Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)
}

/**
 * 通过 Shizuku 用户服务以 shell 身份执行命令。
 */
class ShizukuShell(private val context: Context) : ShellRunner {

    override val label = "Shizuku"

    @Volatile
    private var service: IShizukuShell? = null
    private var args: Shizuku.UserServiceArgs? = null
    private var connection: ServiceConnection? = null

    suspend fun bind(timeoutMs: Long = 20_000): ShellResult = withContext(Dispatchers.IO) {
        if (service != null) return@withContext ShellResult(0, "bound", "")
        if (!ShizukuBridge.state.value.ready) {
            return@withContext failedResult("Shizuku 未运行或未授权")
        }
        val deferred = CompletableDeferred<IShizukuShell?>()
        val conn = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                val shell = IShizukuShell.Stub.asInterface(binder)
                service = shell
                if (!deferred.isCompleted) deferred.complete(shell)
            }

            override fun onServiceDisconnected(name: ComponentName?) {
                service = null
                if (!deferred.isCompleted) deferred.complete(null)
            }
        }
        val userArgs = Shizuku.UserServiceArgs(
            ComponentName(context, ShizukuUserService::class.java),
        ).daemon(false)
            .processNameSuffix("bta_shell")
            .tag("bta_shell")
            .version(1)
        args = userArgs
        connection = conn
        try {
            Shizuku.bindUserService(userArgs, conn)
        } catch (e: Throwable) {
            return@withContext failedResult("绑定 Shizuku 用户服务失败：${e.message}")
        }
        val bound = withTimeoutOrNull(timeoutMs) { deferred.await() }
        if (bound == null) failedResult("Shizuku 用户服务连接超时") else ShellResult(0, "bound", "")
    }

    override suspend fun exec(command: String, timeoutMs: Long): ShellResult =
        withContext(Dispatchers.IO) {
            val shell = service ?: return@withContext failedResult("Shizuku 用户服务未连接")
            val wrapped = "$command; printf '\\n__BTA_EXIT:%d\\n' \$?"
            try {
                parse(shell.exec(wrapped))
            } catch (e: Throwable) {
                failedResult(e.message ?: "Shizuku 执行失败")
            }
        }

    private fun parse(raw: String): ShellResult {
        val marker = "__BTA_EXIT:"
        val idx = raw.lastIndexOf(marker)
        if (idx < 0) return ShellResult(0, raw, "")
        val code = raw.substring(idx + marker.length).trim()
            .takeWhile { it.isDigit() || it == '-' }
            .toIntOrNull() ?: 0
        return ShellResult(code, raw.substring(0, idx).trimEnd('\n', '\r'), "")
    }

    override fun close() {
        val userArgs = args
        val conn = connection
        service = null
        if (userArgs != null && conn != null) {
            runCatching { Shizuku.unbindUserService(userArgs, conn, true) }
        }
        args = null
        connection = null
    }
}
