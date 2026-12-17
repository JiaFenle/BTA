package com.jiafenle.bta.priv

import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

enum class PrivilegeMode(val label: String, val summary: String) {
    NONE("标准模式", "仅可访问系统已开放的目录"),
    ROOT("Root", "通过 su 获得超级用户权限"),
    SHIZUKU("Shizuku", "借助 Shizuku 以 shell 身份运行"),
    ADB_WIRELESS("无线 ADB", "连接本机无线调试端口"),
    ADB_WIRED("有线 ADB", "通过 USB 直接与 adbd 通信"),
    ;

    companion object {
        fun fromName(name: String?): PrivilegeMode =
            entries.firstOrNull { it.name == name } ?: NONE
    }
}

data class PrivilegeStatus(
    val mode: PrivilegeMode = PrivilegeMode.NONE,
    val active: Boolean = false,
    val identity: String = "",
    val message: String = "",
)

/**
 * 提权中心：统一管理 Root / Shizuku / 无线 ADB / 有线 ADB 四种访问方式。
 */
class PrivilegeManager(private val context: Context) {

    private val _status = MutableStateFlow(PrivilegeStatus())
    val status: StateFlow<PrivilegeStatus> = _status.asStateFlow()

    private var runner: ShellRunner? = null
    private var adbTcp: AdbTcpShell? = null
    private var usbShell: UsbAdbShell? = null
    private var usbDevice: UsbDevice? = null

    private val keyDir: File = File(context.filesDir, "adb")
    private val usbManager: UsbManager
        get() = context.getSystemService(Context.USB_SERVICE) as UsbManager

    fun currentMode(): PrivilegeMode = _status.value.mode

    fun shell(): ShellRunner? = runner

    suspend fun exec(command: String, timeoutMs: Long = 25_000): ShellResult =
        runner?.exec(command, timeoutMs) ?: failedResult("尚未启用提权方式")

    suspend fun activate(mode: PrivilegeMode, host: String = "127.0.0.1", port: Int = 5555): ShellResult {
        deactivate()
        if (mode == PrivilegeMode.NONE) {
            _status.value = PrivilegeStatus(PrivilegeMode.NONE, true, "普通应用", "标准模式")
            return ShellResult(0, "ok", "")
        }
        val result = when (mode) {
            PrivilegeMode.ROOT -> activateRoot()
            PrivilegeMode.SHIZUKU -> activateShizuku()
            PrivilegeMode.ADB_WIRELESS -> activateWireless(host, port)
            PrivilegeMode.ADB_WIRED -> activateWired()
            PrivilegeMode.NONE -> ShellResult(0, "ok", "")
        }
        if (result.ok) {
            val uid = result.stdout.lines()
                .firstOrNull { it.contains("uid=") }
                ?.substringAfter("uid=")
                ?.takeWhile { it.isDigit() }
                ?: ""
            val identity = when (uid) {
                "0" -> "root"
                "2000" -> "shell"
                else -> if (uid.isBlank()) "shell" else "uid=$uid"
            }
            _status.value = PrivilegeStatus(mode, true, identity, result.output.take(120))
        } else {
            runner = null
            _status.value = PrivilegeStatus(mode, false, "", result.message.ifBlank { "启用失败" })
        }
        return result
    }

    private suspend fun activateRoot(): ShellResult {
        val shell = RootShell()
        val result = shell.exec("id", 10_000)
        if (!result.ok || !result.stdout.contains("uid=0")) {
            return failedResult("获取 Root 失败：${result.message.ifBlank { "su 不可用或已拒绝授权" }}")
        }
        runner = shell
        return result
    }

    private suspend fun activateShizuku(): ShellResult {
        ShizukuBridge.refresh()
        if (!ShizukuBridge.state.value.binderAlive) {
            return failedResult("Shizuku 服务未运行，请先启动 Shizuku")
        }
        if (!ShizukuBridge.state.value.permission) {
            return failedResult("尚未授予 Shizuku 权限")
        }
        val shell = ShizukuShell(context)
        val bound = shell.bind()
        if (!bound.ok) return failedResult(bound.message.ifBlank { "Shizuku 用户服务连接失败" })
        val result = shell.exec("id", 10_000)
        if (!result.ok) {
            shell.close()
            return failedResult("Shizuku 执行失败：${result.message}")
        }
        runner = shell
        return result
    }

    private suspend fun activateWireless(host: String, port: Int): ShellResult {
        val shell = AdbTcpShell(host.ifBlank { "127.0.0.1" }, port, keyDir)
        val connected = shell.connect()
        if (!connected.ok) return connected
        val result = shell.exec("id", 10_000)
        if (!result.ok) {
            shell.close()
            return failedResult("ADB 已连接但执行失败：${result.message}")
        }
        adbTcp = shell
        runner = shell
        return result
    }

    private suspend fun activateWired(): ShellResult {
        val device = usbDevice ?: findAdbDevice()
            ?: return failedResult("未发现 USB ADB 设备，请连接数据线并开启 USB 调试")
        if (!usbManager.hasPermission(device)) {
            return failedResult("请先授权 USB 设备访问")
        }
        val shell = UsbAdbShell(context, device, keyDir)
        val connected = shell.connect()
        if (!connected.ok) {
            shell.close()
            return connected
        }
        val result = shell.exec("id", 10_000)
        if (!result.ok) {
            shell.close()
            return failedResult("USB ADB 执行失败：${result.message}")
        }
        usbShell = shell
        runner = shell
        return result
    }

    fun findAdbDevice(): UsbDevice? {
        val found = usbManager.deviceList.values.firstOrNull { device ->
            (0 until device.interfaceCount).any { index ->
                val iface = device.getInterface(index)
                iface.interfaceClass == UsbConstants.USB_CLASS_VENDOR_SPEC &&
                    iface.interfaceSubclass == 0x42 && iface.interfaceProtocol == 0x01
            }
        }
        usbDevice = found
        return found
    }

    fun hasUsbPermission(device: UsbDevice): Boolean = usbManager.hasPermission(device)

    fun requestUsbPermission(activity: Activity, device: UsbDevice, onResult: (Boolean) -> Unit) {
        val action = "${context.packageName}.USB_PERMISSION"
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action != action) return
                val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                runCatching { ctx?.unregisterReceiver(this) }
                onResult(granted)
            }
        }
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.RECEIVER_NOT_EXPORTED
        } else 0
        ContextCompat.registerReceiver(context, receiver, IntentFilter(action), flags)
        val permissionIntent = PendingIntent.getBroadcast(
            context,
            0,
            Intent(action).setPackage(context.packageName),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        usbManager.requestPermission(device, permissionIntent)
    }

    fun deactivate() {
        runCatching { runner?.close() }
        runCatching { adbTcp?.close() }
        runCatching { usbShell?.close() }
        runner = null
        adbTcp = null
        usbShell = null
        _status.value = _status.value.copy(active = false, mode = PrivilegeMode.NONE)
    }
}
