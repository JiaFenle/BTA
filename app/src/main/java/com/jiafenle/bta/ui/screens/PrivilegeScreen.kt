package com.jiafenle.bta.ui.screens

import android.app.Activity
import android.hardware.usb.UsbDevice
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jiafenle.bta.BtaApp
import com.jiafenle.bta.data.AppSettings
import com.jiafenle.bta.priv.PrivilegeMode
import com.jiafenle.bta.priv.PrivilegeStatus
import com.jiafenle.bta.priv.ShizukuState
import com.jiafenle.bta.ui.components.Pill
import com.jiafenle.bta.ui.theme.AppBlue
import com.jiafenle.bta.ui.theme.AppGray
import com.jiafenle.bta.ui.theme.AppGreen
import com.jiafenle.bta.ui.theme.AppOrange
import com.jiafenle.bta.ui.theme.AppPurple
import com.jiafenle.bta.ui.theme.AppTeal

@Composable
fun PrivilegeScreen(
    status: PrivilegeStatus,
    shizuku: ShizukuState,
    settings: AppSettings,
    busy: Boolean,
    onBack: () -> Unit,
    onActivate: (PrivilegeMode, String, Int) -> Unit,
    onDeactivate: () -> Unit,
    onRequestShizuku: () -> Unit,
    onRefreshShizuku: () -> Unit,
) {
    val context = LocalContext.current
    var host by remember(settings.adbHost) { mutableStateOf(settings.adbHost) }
    var port by remember(settings.adbPort) { mutableStateOf(settings.adbPort.toString()) }
    var usbMessage by remember { mutableStateOf("") }
    var usbDevice by remember { mutableStateOf<UsbDevice?>(null) }
    val privilegeManager = BtaApp.instance.privilege

    LazyColumn(contentPadding = PaddingValues(bottom = 40.dp)) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .size(38.dp)
                        .clickable { onBack() },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.ArrowBack, contentDescription = "返回", tint = MaterialTheme.colorScheme.onSurface)
                    }
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    text = "提权中心",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
        }

        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
            ) {
                Row(Modifier.padding(14.dp)) {
                    Icon(Icons.Rounded.Info, contentDescription = null, tint = AppBlue, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "B 站缓存位于 /storage/emulated/0/Android/data/tv.danmaku.bili/download。Android 11+ 禁止普通应用读取，请选择任意一种提权方式以获得访问能力。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        item {
            StatusBanner(status, shizuku)
        }

        item {
            ModeCard(
                icon = Icons.Rounded.Terminal,
                tint = Color(0xFF1C1C1E),
                title = "Root",
                description = "通过 su 获取超级用户权限，可读写任意目录，最稳定。",
                status = status,
                mode = PrivilegeMode.ROOT,
                busy = busy,
                onActivate = { onActivate(PrivilegeMode.ROOT, host, port.toIntOrNull() ?: 5555) },
            )
        }

        item {
            ModeCard(
                icon = Icons.Rounded.Bolt,
                tint = AppGreen,
                title = "Shizuku",
                description = "无需 Root，借助 Shizuku 以 shell 身份运行。需要安装 Shizuku 并启动服务。",
                status = status,
                mode = PrivilegeMode.SHIZUKU,
                busy = busy,
                extra = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Pill(
                            text = when {
                                shizuku.ready -> "Shizuku 已就绪"
                                shizuku.binderAlive -> "已连接，未授权"
                                else -> "服务未运行"
                            },
                            color = if (shizuku.ready) AppGreen else AppOrange,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (shizuku.ready) "v${shizuku.version}" else "点击刷新",
                            style = MaterialTheme.typography.labelSmall,
                            color = AppBlue,
                            modifier = Modifier.clickable { onRefreshShizuku() },
                        )
                    }
                },
                onActivate = {
                    if (shizuku.ready) {
                        onActivate(PrivilegeMode.SHIZUKU, host, port.toIntOrNull() ?: 5555)
                    } else if (shizuku.binderAlive) {
                        onRequestShizuku()
                    } else {
                        onRefreshShizuku()
                    }
                },
                actionLabel = when {
                    status.mode == PrivilegeMode.SHIZUKU && status.active -> "已启用"
                    shizuku.ready -> "启用"
                    shizuku.binderAlive -> "请求授权"
                    else -> "刷新状态"
                },
            )
        }

        item {
            ModeCard(
                icon = Icons.Rounded.Wifi,
                tint = AppBlue,
                title = "无线 ADB",
                description = "连接本机 adbd 调试端口。Android 11+ 需先在开发者选项开启无线调试（或电脑执行 adb tcpip 5555）。",
                status = status,
                mode = PrivilegeMode.ADB_WIRELESS,
                busy = busy,
                extra = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = host,
                            onValueChange = { host = it },
                            singleLine = true,
                            label = { Text("地址") },
                            modifier = Modifier.weight(1.4f),
                            shape = RoundedCornerShape(10.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        OutlinedTextField(
                            value = port,
                            onValueChange = { port = it.filter { ch -> ch.isDigit() } },
                            singleLine = true,
                            label = { Text("端口") },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                        )
                    }
                },
                onActivate = { onActivate(PrivilegeMode.ADB_WIRELESS, host.ifBlank { "127.0.0.1" }, port.toIntOrNull() ?: 5555) },
            )
        }

        item {
            ModeCard(
                icon = Icons.Rounded.Usb,
                tint = AppPurple,
                title = "有线 ADB",
                description = "通过 USB 直接连接本机 adbd（USB 调试）。首次连接需要在系统弹窗中允许调试授权。",
                status = status,
                mode = PrivilegeMode.ADB_WIRED,
                busy = busy,
                extra = {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.clickable {
                                    val device = privilegeManager.findAdbDevice()
                                    usbDevice = device
                                    if (device == null) {
                                        usbMessage = "未发现 USB ADB 设备，请连接数据线并开启 USB 调试"
                                    } else if (privilegeManager.hasUsbPermission(device)) {
                                        usbMessage = "已授权：${device.productName ?: device.deviceName}"
                                    } else {
                                        usbMessage = "发现设备，正在请求授权…"
                                        val activity = context as? Activity
                                        if (activity != null) {
                                            privilegeManager.requestUsbPermission(activity, device) { granted ->
                                                usbMessage = if (granted) "USB 授权成功，可以连接" else "USB 授权被拒绝"
                                            }
                                        }
                                    }
                                },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, tint = AppBlue, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text("扫描 USB 设备", style = MaterialTheme.typography.labelMedium, color = AppBlue)
                                }
                            }
                            if (usbMessage.isNotBlank()) {
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = usbMessage,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AppGray,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                },
                onActivate = {
                    if (usbDevice == null) {
                        val device = privilegeManager.findAdbDevice()
                        usbDevice = device
                        if (device == null) {
                            usbMessage = "未发现 USB ADB 设备"
                        } else {
                            val activity = context as? Activity
                            if (activity != null && !privilegeManager.hasUsbPermission(device)) {
                                privilegeManager.requestUsbPermission(activity, device) { granted ->
                                    usbMessage = if (granted) "已授权，正在连接…" else "USB 授权被拒绝"
                                    if (granted) onActivate(PrivilegeMode.ADB_WIRED, host, port.toIntOrNull() ?: 5555)
                                }
                            } else {
                                onActivate(PrivilegeMode.ADB_WIRED, host, port.toIntOrNull() ?: 5555)
                            }
                        }
                    } else {
                        onActivate(PrivilegeMode.ADB_WIRED, host, port.toIntOrNull() ?: 5555)
                    }
                },
            )
        }

        if (status.active) {
            item {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 10.dp)
                        .clickable { onDeactivate() },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.08f),
                ) {
                    Text(
                        text = "停用提权，恢复标准模式",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(vertical = 12.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusBanner(status: PrivilegeStatus, shizuku: ShizukuState) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        shape = RoundedCornerShape(16.dp),
        color = if (status.active) AppGreen.copy(alpha = 0.12f) else AppOrange.copy(alpha = 0.12f),
        border = BorderStroke(
            0.8.dp,
            if (status.active) AppGreen.copy(alpha = 0.35f) else AppOrange.copy(alpha = 0.35f),
        ),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (status.active) Icons.Rounded.CheckCircle else Icons.Rounded.Info,
                contentDescription = null,
                tint = if (status.active) AppGreen else AppOrange,
                modifier = Modifier.size(22.dp),
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = if (status.active) "提权已生效 · ${status.mode.label}" else "当前未启用提权",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = if (status.active) {
                        "身份：${status.identity} · 可访问 Android/data"
                    } else {
                        "BTA 目前只能浏览系统开放目录；Shizuku ${if (shizuku.binderAlive) "已连接" else "未运行"}"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = AppGray,
                )
            }
        }
    }
}

@Composable
private fun ModeCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    title: String,
    description: String,
    status: PrivilegeStatus,
    mode: PrivilegeMode,
    busy: Boolean,
    extra: (@Composable () -> Unit)? = null,
    actionLabel: String? = null,
    onActivate: () -> Unit,
) {
    val active = status.active && status.mode == mode
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 5.dp),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (active) 1.2.dp else 0.6.dp,
            color = if (active) AppGreen else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Brush.linearGradient(listOf(tint.copy(alpha = 0.9f), tint.copy(alpha = 0.65f)))),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(21.dp))
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = description,
                        style = MaterialTheme.typography.labelSmall,
                        color = AppGray,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (active) {
                    Pill("已启用", AppGreen, filled = true)
                }
            }

            extra?.let {
                Spacer(Modifier.height(12.dp))
                it()
            }

            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (active) AppGreen.copy(alpha = 0.14f) else AppBlue,
                    modifier = Modifier.clickable(enabled = !busy) { onActivate() },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (busy && !active) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(13.dp),
                                strokeWidth = 1.6.dp,
                                color = Color.White,
                            )
                            Spacer(Modifier.width(6.dp))
                        }
                        Text(
                            text = when {
                                active -> "重新连接"
                                actionLabel != null -> actionLabel
                                else -> "启用"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = if (active) AppGreen else Color.White,
                        )
                    }
                }
            }
        }
    }
}
