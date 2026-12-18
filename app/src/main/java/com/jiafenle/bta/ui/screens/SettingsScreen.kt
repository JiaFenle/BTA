package com.jiafenle.bta.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.arthenica.ffmpegkit.FFmpegKitConfig
import com.jiafenle.bta.BuildConfig
import com.jiafenle.bta.data.AppSettings
import com.jiafenle.bta.ffmpeg.EncodeMode
import com.jiafenle.bta.priv.PrivilegeStatus
import com.jiafenle.bta.ui.LogStats
import com.jiafenle.bta.ui.components.GroupCard
import com.jiafenle.bta.ui.components.GroupDivider
import com.jiafenle.bta.ui.components.LargeTitleBlock
import com.jiafenle.bta.ui.components.SectionHeader
import com.jiafenle.bta.ui.components.SettingRow
import com.jiafenle.bta.ui.theme.AppBlue
import com.jiafenle.bta.ui.theme.AppGray
import com.jiafenle.bta.ui.theme.AppGreen
import com.jiafenle.bta.ui.theme.AppOrange
import com.jiafenle.bta.ui.theme.AppPurple
import com.jiafenle.bta.ui.theme.AppTeal
import com.jiafenle.bta.util.Fmt

@Composable
fun SettingsScreen(
    settings: AppSettings,
    privilege: PrivilegeStatus,
    jobCount: Int,
    onOpenPrivilege: () -> Unit,
    onSetCacheRoot: (String) -> Unit,
    onSetDefaultEncode: (String) -> Unit,
    onSetAutoScan: (Boolean) -> Unit,
    onClearJobs: () -> Unit,
    logStats: LogStats,
    onExportLogs: () -> Unit,
    onCleanupLogs: () -> Unit,
    onRefreshLogs: () -> Unit,
) {
    val context = LocalContext.current
    var showCacheDialog by remember { mutableStateOf(false) }
    var showCodecDialog by remember { mutableStateOf(false) }
    var allFilesGranted by remember {
        mutableStateOf(if (Build.VERSION.SDK_INT >= 30) Environment.isExternalStorageManager() else true)
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && Build.VERSION.SDK_INT >= 30) {
                allFilesGranted = Environment.isExternalStorageManager()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) { onRefreshLogs() }

    val encode = EncodeMode.fromKey(settings.defaultEncode)

    LazyColumn(
        contentPadding = PaddingValues(bottom = 118.dp),
    ) {
        item {
            LargeTitleBlock(title = "设置", subtitle = "BTA ${BuildConfig.VERSION_NAME}")
        }

        item { SectionHeader("访问权限") }
        item {
            GroupCard {
                SettingRow(
                    icon = Icons.Rounded.Security,
                    iconTint = AppOrange,
                    title = "提权中心",
                    subtitle = if (privilege.active) {
                        "已启用 ${privilege.mode.label} · ${privilege.identity}"
                    } else {
                        "Root / Shizuku / 无线 ADB / 有线 ADB"
                    },
                    value = if (privilege.active) "已启用" else "未启用",
                    showChevron = true,
                    onClick = onOpenPrivilege,
                )
                GroupDivider()
                SettingRow(
                    icon = Icons.Rounded.Lock,
                    iconTint = AppBlue,
                    title = "所有文件访问权限",
                    subtitle = "用于导出视频到公共目录（Android 11+）",
                    value = if (allFilesGranted) "已授权" else "去授权",
                    showChevron = true,
                    onClick = {
                        if (Build.VERSION.SDK_INT >= 30) {
                            runCatching {
                                context.startActivity(
                                    Intent(
                                        Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                                        Uri.parse("package:${context.packageName}"),
                                    ),
                                )
                            }
                        }
                    },
                )
            }
        }

        item { SectionHeader("存储") }
        item {
            GroupCard {
                SettingRow(
                    icon = Icons.Rounded.Folder,
                    iconTint = AppGreen,
                    title = "自定义缓存目录",
                    subtitle = settings.cacheRoot.ifBlank { "自动检测 tv.danmaku.bili / tv.danmaku.bilibilihd" },
                    showChevron = true,
                    onClick = { showCacheDialog = true },
                )
                GroupDivider()
                SettingRow(
                    icon = Icons.Rounded.Storage,
                    iconTint = AppTeal,
                    title = "导出目录",
                    subtitle = context.getExternalFilesDir("Exports")?.path ?: "应用私有目录",
                )
            }
        }

        item { SectionHeader("转码") }
        item {
            GroupCard {
                SettingRow(
                    icon = Icons.Rounded.Tune,
                    iconTint = AppPurple,
                    title = "默认编码模式",
                    subtitle = encode.detail,
                    value = encode.label,
                    showChevron = true,
                    onClick = { showCodecDialog = true },
                )
                GroupDivider()
                SettingRow(
                    icon = Icons.Rounded.Bolt,
                    iconTint = AppOrange,
                    title = "启动时自动扫描",
                    subtitle = "打开应用后自动刷新缓存列表",
                    trailing = {
                        Switch(
                            checked = settings.autoScan,
                            onCheckedChange = onSetAutoScan,
                            colors = SwitchDefaults.colors(checkedTrackColor = AppGreen),
                        )
                    },
                )
                GroupDivider()
                SettingRow(
                    icon = Icons.Rounded.CleaningServices,
                    iconTint = AppGray,
                    title = "清除任务记录",
                    subtitle = "$jobCount 条已结束的任务",
                    onClick = onClearJobs,
                )
            }
        }

        item { SectionHeader("日志") }
        item {
            GroupCard {
                SettingRow(
                    icon = Icons.Rounded.Description,
                    iconTint = AppTeal,
                    title = "导出日志",
                    subtitle = if (logStats.count > 0) {
                        "${logStats.count} 个转码日志 · ${Fmt.bytes(logStats.sizeBytes)}，合并导出后分享"
                    } else {
                        "暂无转码日志，完成一次任务后自动保存"
                    },
                    value = "导出",
                    showChevron = true,
                    onClick = onExportLogs,
                )
                GroupDivider()
                SettingRow(
                    icon = Icons.Rounded.DeleteSweep,
                    iconTint = AppGray,
                    title = "清理旧日志",
                    subtitle = "自动清理超过 7 天的日志，每 7 天定时执行一次",
                    value = "清理",
                    showChevron = true,
                    onClick = onCleanupLogs,
                )
            }
        }

        item { SectionHeader("关于") }
        item {
            GroupCard {
                SettingRow(
                    icon = Icons.Rounded.AutoAwesome,
                    iconTint = AppBlue,
                    title = "FFmpeg 引擎",
                    subtitle = "ffmpeg-kit 8.1 full-gpl · H.264 / H.265 / AV1 / AAC",
                    value = remember { runCatching { FFmpegKitConfig.getFFmpegVersion() }.getOrDefault("6.0") },
                )
                GroupDivider()
                SettingRow(
                    icon = Icons.Rounded.Info,
                    iconTint = AppGray,
                    title = "版本",
                    value = BuildConfig.VERSION_NAME,
                )
                GroupDivider()
                SettingRow(
                    icon = Icons.Rounded.OpenInNew,
                    iconTint = Color(0xFF24292F),
                    title = "GitHub 仓库",
                    subtitle = "JiaFenle/BTA",
                    showChevron = true,
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(
                                    Intent.ACTION_VIEW,
                                    Uri.parse("https://github.com/JiaFenle/BTA"),
                                ),
                            )
                        }
                    },
                )
            }
        }

        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
            ) {
                Column(Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Check, contentDescription = null, tint = AppGreen)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "为什么需要提权？",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Android 11 起，系统禁止普通应用直接读取其他应用的 Android/data 目录，而 B 站缓存正保存在其中。BTA 通过 Root、Shizuku 或 ADB 以更高权限读取缓存，不修改原始文件。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = AppGray,
                    )
                }
            }
        }
    }

    if (showCacheDialog) {
        var input by remember { mutableStateOf(settings.cacheRoot) }
        AlertDialog(
            onDismissRequest = { showCacheDialog = false },
            title = { Text("自定义缓存目录") },
            text = {
                Column {
                    Text(
                        text = "留空则自动检测哔哩哔哩默认缓存目录。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = AppGray,
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        singleLine = true,
                        placeholder = { Text("/storage/emulated/0/Android/data/tv.danmaku.bili/download") },
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onSetCacheRoot(input)
                    showCacheDialog = false
                }) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { showCacheDialog = false }) { Text("取消") }
            },
        )
    }

    if (showCodecDialog) {
        AlertDialog(
            onDismissRequest = { showCodecDialog = false },
            title = { Text("默认编码模式") },
            text = {
                Column {
                    EncodeMode.entries.forEach { mode ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSetDefaultEncode(mode.key)
                                    showCodecDialog = false
                                }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(mode.label, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    mode.detail,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AppGray,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (mode == encode) {
                                Icon(Icons.Rounded.Check, contentDescription = null, tint = AppBlue)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCodecDialog = false }) { Text("关闭") }
            },
        )
    }
}
