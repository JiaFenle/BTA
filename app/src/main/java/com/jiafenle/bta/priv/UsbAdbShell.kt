package com.jiafenle.bta.priv

import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbManager
import android.content.Context
import com.tananaev.adblib.AdbCrypto
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * 有线 ADB：通过 Android USB Host 直接与 adbd 通信。
 * 实现了 ADB 传输层（CNXN / AUTH / OPEN / WRTE / OKAY / CLSE），
 * 首次连接需要在手机弹窗中勾选“一律允许”。
 */
class UsbAdbShell(
    context: Context,
    private val device: UsbDevice,
    keyDir: File,
) : ShellRunner {

    override val label = "USB ADB"

    private val usbManager = context.getSystemService(Context.USB_SERVICE) as UsbManager
    private val crypto: AdbCrypto = AdbKeys.load(keyDir)
    private var connection: UsbDeviceConnection? = null
    private var endpointIn: UsbEndpoint? = null
    private var endpointOut: UsbEndpoint? = null
    private var maxData = 4096
    private var localId = 0
    private val lock = Any()
    private var connected = false

    private data class Packet(val command: Int, val arg0: Int, val arg1: Int, val data: ByteArray)

    fun connect(timeoutMs: Int = 60_000): ShellResult {
        return synchronized(lock) {
        if (connected) return ShellResult(0, "connected", "")
        if (!usbManager.hasPermission(device)) {
            return failedResult("尚未授予 USB 访问权限")
        }
        val conn = usbManager.openDevice(device)
            ?: return failedResult("无法打开 USB 设备")
        val iface = device.getInterface(0)
        if (!conn.claimInterface(iface, true)) {
            conn.close()
            return failedResult("无法占用 USB 接口")
        }
        var inEp: UsbEndpoint? = null
        var outEp: UsbEndpoint? = null
        for (i in 0 until iface.endpointCount) {
            val ep = iface.getEndpoint(i)
            if (ep.type != UsbConstants.USB_ENDPOINT_XFER_BULK) continue
            if (ep.direction == UsbConstants.USB_DIR_IN) inEp = ep else outEp = ep
        }
        if (inEp == null || outEp == null) {
            conn.close()
            return failedResult("未找到可用的 USB 端点")
        }
        connection = conn
        endpointIn = inEp
        endpointOut = outEp
        maxData = 4096

        if (!sendPacket(A_CNXN, A_VERSION, maxData, "host::\u0000".toByteArray())) {
            close()
            return failedResult("USB 写入失败")
        }

        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val packet = readPacket(deadline) ?: break
            when (packet.command) {
                A_CNXN -> {
                    if (packet.arg1 > 0) maxData = packet.arg1.coerceIn(512, 16 * 1024)
                    connected = true
                    return ShellResult(0, "connected", "")
                }
                A_AUTH -> {
                    when (packet.arg0) {
                        AUTH_TOKEN -> {
                            val signature = runCatching {
                                crypto.signAdbTokenPayload(packet.data)
                            }.getOrNull() ?: continue
                            sendPacket(A_AUTH, AUTH_SIGNATURE, 0, signature)
                        }
                        AUTH_RSAPUBLICKEY -> {
                            val rawKey = runCatching { crypto.adbPublicKeyPayload }.getOrNull() ?: continue
                            val key = if (rawKey.isNotEmpty() && rawKey.last() == 0.toByte()) rawKey
                            else rawKey + byteArrayOf(0)
                            sendPacket(A_AUTH, AUTH_RSAPUBLICKEY, 0, key)
                        }
                    }
                }
            }
        }
        close()
        failedResult("USB ADB 握手超时，请在手机上确认调试授权")
        }
    }

    override suspend fun exec(command: String, timeoutMs: Long): ShellResult =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            execBlocking(command, timeoutMs)
        }

    private fun execBlocking(command: String, timeoutMs: Long): ShellResult {
        return synchronized(lock) {
        if (!connected) return failedResult("USB ADB 未连接")
        val id = ++localId
        val wrapped = "$command; printf '\\n__BTA_EXIT:%d\\n' \$?\u0000"
        if (!sendPacket(A_OPEN, id, 0, wrapped.toByteArray())) {
            return failedResult("USB 写入失败")
        }
        val deadline = System.currentTimeMillis() + timeoutMs
        val buffer = ByteArrayOutputStream()
        var remoteId = 0
        while (System.currentTimeMillis() < deadline) {
            val packet = readPacket(deadline) ?: break
            when (packet.command) {
                A_OKAY -> {
                    if (packet.arg1 == id) remoteId = packet.arg0
                }
                A_WRTE -> {
                    if (packet.arg1 == id) {
                        buffer.write(packet.data)
                        sendPacket(A_OKAY, id, remoteId, ByteArray(0))
                    }
                }
                A_CLSE -> {
                    if (packet.arg1 == id) break
                }
            }
        }
        runCatching { sendPacket(A_CLSE, id, remoteId, ByteArray(0)) }
        val raw = String(buffer.toByteArray(), Charsets.UTF_8)
        val marker = "__BTA_EXIT:"
        val idx = raw.lastIndexOf(marker)
        if (idx < 0) return ShellResult(0, raw, "")
        val code = raw.substring(idx + marker.length).trim().takeWhile { it.isDigit() || it == '-' }
            .toIntOrNull() ?: 0
        ShellResult(code, raw.substring(0, idx).trimEnd('\n', '\r'), "")
        }
    }

    private fun sendPacket(command: Int, arg0: Int, arg1: Int, data: ByteArray): Boolean {
        val conn = connection ?: return false
        val out = endpointOut ?: return false
        val header = ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN)
        header.putInt(command)
        header.putInt(arg0)
        header.putInt(arg1)
        header.putInt(data.size)
        header.putInt(checksum(data))
        header.putInt(command.inv())
        val packet = header.array() + data
        var offset = 0
        while (offset < packet.size) {
            val written = conn.bulkTransfer(out, packet, offset, packet.size - offset, 5_000)
            if (written <= 0) return false
            offset += written
        }
        return true
    }

    private fun readPacket(deadline: Long): Packet? {
        val header = readFully(24, deadline) ?: return null
        val b = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
        val command = b.int
        val arg0 = b.int
        val arg1 = b.int
        val length = b.int
        val data = if (length > 0) readFully(length, deadline) ?: ByteArray(0) else ByteArray(0)
        return Packet(command, arg0, arg1, data)
    }

    private fun readFully(size: Int, deadline: Long): ByteArray? {
        val conn = connection ?: return null
        val ep = endpointIn ?: return null
        val out = ByteArray(size)
        var offset = 0
        while (offset < size) {
            val remaining = (deadline - System.currentTimeMillis()).toInt()
            if (remaining <= 0) return null
            val read = conn.bulkTransfer(ep, out, offset, size - offset, remaining)
            if (read <= 0) {
                if (System.currentTimeMillis() >= deadline) return null
                continue
            }
            offset += read
        }
        return out
    }

    private fun checksum(data: ByteArray): Int {
        var sum = 0
        for (b in data) sum += b.toInt() and 0xFF
        return sum
    }

    override fun close() {
        synchronized(lock) {
            connected = false
            runCatching { connection?.releaseInterface(device.getInterface(0)) }
            runCatching { connection?.close() }
            connection = null
            endpointIn = null
            endpointOut = null
        }
    }

    companion object {
        const val A_CNXN = 0x4e584e43.toInt()
        const val A_AUTH = 0x48545541.toInt()
        const val A_OPEN = 0x4e45504f.toInt()
        const val A_OKAY = 0x59414b4f.toInt()
        const val A_CLSE = 0x45534c43.toInt()
        const val A_WRTE = 0x45545257.toInt()
        const val A_VERSION = 0x01000000
        const val AUTH_TOKEN = 1
        const val AUTH_SIGNATURE = 2
        const val AUTH_RSAPUBLICKEY = 3
    }
}
