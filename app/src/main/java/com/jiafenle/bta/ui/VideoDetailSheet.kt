package com.jiafenle.bta.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Hd
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.jiafenle.bta.data.model.CachedVideo
import com.jiafenle.bta.ffmpeg.EncodeMode
import com.jiafenle.bta.ui.components.Pill
import com.jiafenle.bta.ui.theme.AppBlue
import com.jiafenle.bta.ui.theme.AppGray
import com.jiafenle.bta.ui.theme.AppGreen
import com.jiafenle.bta.ui.theme.AppPurple
import com.jiafenle.bta.util.Fmt
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoDetailSheet(
    video: CachedVideo,
    onDismiss: () -> Unit,
    onPlayInApp: () -> Unit,
    onPlayExternal: () -> Unit,
    onStartJob: (EncodeMode) -> Unit,
    onDelete: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val dismissAfter: (() -> Unit) -> Unit = { action ->
        action()
        scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .width(132.dp)
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF1C1C1E)),
                ) {
                    if (video.coverUrl != null) {
                        AsyncImage(
                            model = video.coverUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = video.displayTitle,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = listOfNotNull(video.owner, Fmt.ago(video.saveTimeMs).takeIf { it.isNotBlank() })
                            .joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall,
                        color = AppGray,
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Pill(video.quality.label, AppBlue)
                Spacer(Modifier.width(6.dp))
                Pill(
                    video.codec.label,
                    when {
                        video.codec.label == "AV1" -> AppPurple
                        video.codec.label == "H.265" -> AppGreen
                        else -> AppBlue
                    },
                )
                Spacer(Modifier.width(6.dp))
                Pill(if (video.hasAudio) "音视频分离" else "单文件", AppGray)
                if (!video.completed) {
                    Spacer(Modifier.width(6.dp))
                    Pill("下载未完成", Color(0xFFFF9500))
                }
            }

            Spacer(Modifier.height(12.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
            ) {
                Column(Modifier.padding(12.dp)) {
                    MetaLine("时长", if (video.durationMs > 0) Fmt.duration(video.durationMs) else "未知")
                    MetaLine("大小", Fmt.bytes(video.sizeBytes))
                    MetaLine("分片", "${video.segments} 段 · 清晰度 ${video.quality.tag}")
                    MetaLine("来源", video.source.label)
                    MetaLine(
                        "路径",
                        video.mediaDir.removePrefix("/storage/emulated/0"),
                        maxLines = 2,
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PlayActionButton(
                    icon = Icons.Rounded.PlayArrow,
                    label = "应用内播放",
                    primary = true,
                    modifier = Modifier.weight(1f),
                    onClick = { dismissAfter(onPlayInApp) },
                )
                PlayActionButton(
                    icon = Icons.Rounded.OpenInNew,
                    label = "应用外播放",
                    primary = false,
                    modifier = Modifier.weight(1f),
                    onClick = { dismissAfter(onPlayExternal) },
                )
            }

            Spacer(Modifier.height(18.dp))
            Text(
                text = "导出与转码",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(10.dp))

            val actions = listOf(
                Triple(EncodeMode.COPY, Icons.Rounded.Movie, "原样封装"),
                Triple(EncodeMode.H264, Icons.Rounded.Hd, "H.264"),
                Triple(EncodeMode.HEVC, Icons.Rounded.HighQuality, "H.265"),
                Triple(EncodeMode.AV1, Icons.Rounded.GraphicEq, "AV1"),
                Triple(EncodeMode.AUDIO, Icons.Rounded.MusicNote, "仅音频"),
            )
            actions.chunked(3).forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    row.forEach { (mode, icon, label) ->
                        ActionTile(
                            icon = icon,
                            label = label,
                            subtitle = mode.extension.uppercase(),
                            enabled = mode != EncodeMode.AUDIO || video.hasAudio,
                            modifier = Modifier.weight(1f),
                        ) {
                            onStartJob(mode)
                            scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() }
                        }
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
                Spacer(Modifier.height(10.dp))
            }

            Spacer(Modifier.height(8.dp))
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { dismissAfter(onDelete) },
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.error.copy(alpha = 0.1f),
            ) {
                Row(
                    modifier = Modifier.padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "删除该缓存",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = "转码输出保存在应用外部目录 Exports 中，可在任务页分享到其他应用。",
                style = MaterialTheme.typography.labelSmall,
                color = AppGray,
            )
        }
    }
}

@Composable
private fun PlayActionButton(
    icon: ImageVector,
    label: String,
    primary: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        modifier = modifier.clickable { onClick() },
        shape = RoundedCornerShape(14.dp),
        color = if (primary) AppBlue else MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Row(
            modifier = Modifier.padding(vertical = 11.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (primary) Color.White else AppBlue,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (primary) Color.White else AppBlue,
            )
        }
    }
}

@Composable
private fun MetaLine(label: String, value: String, maxLines: Int = 1) {
    Row(modifier = Modifier.padding(vertical = 3.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = AppGray,
            modifier = Modifier.width(48.dp),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ActionTile(
    icon: ImageVector,
    label: String,
    subtitle: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        modifier = modifier.clickable(enabled = enabled) { onClick() },
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        if (enabled) {
                            Brush.linearGradient(listOf(AppBlue, Color(0xFF5AC8FA)))
                        } else {
                            Brush.linearGradient(listOf(Color(0xFFC7C7CC), Color(0xFFD1D1D6)))
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                color = if (enabled) MaterialTheme.colorScheme.onSurface else AppGray,
                maxLines = 1,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                color = AppGray,
            )
        }
    }
}
