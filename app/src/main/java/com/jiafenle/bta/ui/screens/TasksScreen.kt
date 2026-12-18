package com.jiafenle.bta.ui.screens

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.jiafenle.bta.ffmpeg.JobStatus
import com.jiafenle.bta.ffmpeg.TranscodeJob
import com.jiafenle.bta.ui.components.EmptyState
import com.jiafenle.bta.ui.components.LargeTitleBlock
import com.jiafenle.bta.ui.components.Pill
import com.jiafenle.bta.ui.components.SectionHeader
import com.jiafenle.bta.ui.theme.AppBlue
import com.jiafenle.bta.ui.theme.AppGray
import com.jiafenle.bta.ui.theme.AppGreen
import com.jiafenle.bta.ui.theme.AppOrange
import com.jiafenle.bta.util.Fmt
import java.io.File

@Composable
fun TasksScreen(
    jobs: List<TranscodeJob>,
    onCancel: (String) -> Unit,
    onRemove: (String) -> Unit,
    onClearFinished: () -> Unit,
    onOpenLibrary: () -> Unit,
    onExportLog: (TranscodeJob) -> Unit,
) {
    val active = jobs.filter { !it.status.finished }
    val finished = jobs.filter { it.status.finished }

    LazyColumn(
        contentPadding = PaddingValues(bottom = 118.dp),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        item {
            LargeTitleBlock(
                title = "任务",
                subtitle = "FFmpeg 转码队列",
            )
        }

        if (jobs.isEmpty()) {
            item {
                EmptyState(
                    icon = Icons.Rounded.Sync,
                    title = "暂无转码任务",
                    message = "在媒体库中选择缓存视频，即可合并或转码为 H.264 / H.265 / AV1。",
                    actionText = "去媒体库",
                    onAction = onOpenLibrary,
                )
            }
        }

        if (active.isNotEmpty()) {
            item { SectionHeader("进行中") }
            items(active, key = { it.id }) { job ->
                JobCard(
                    job = job,
                    onCancel = { onCancel(job.id) },
                    onRemove = { onRemove(job.id) },
                    onExportLog = { onExportLog(job) },
                )
            }
        }

        if (finished.isNotEmpty()) {
            item {
                SectionHeader("已完成", action = "清除记录", onAction = onClearFinished)
            }
            items(finished, key = { it.id }) { job ->
                JobCard(
                    job = job,
                    onCancel = { onCancel(job.id) },
                    onRemove = { onRemove(job.id) },
                    onExportLog = { onExportLog(job) },
                )
            }
        }
    }
}

@Composable
private fun JobCard(
    job: TranscodeJob,
    onCancel: () -> Unit,
    onRemove: () -> Unit,
    onExportLog: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val context = LocalContext.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 5.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(statusColor(job.status).copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (job.status == JobStatus.SUCCESS) Icons.Rounded.CheckCircle else Icons.Rounded.Sync,
                        contentDescription = null,
                        tint = statusColor(job.status),
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = job.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Pill(job.mode.label, AppBlue)
                        Spacer(Modifier.width(5.dp))
                        Pill(job.status.label, statusColor(job.status))
                        if (job.speed.isNotBlank() && job.status == JobStatus.RUNNING) {
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = job.speed,
                                style = MaterialTheme.typography.labelSmall,
                                color = AppGray,
                            )
                        }
                    }
                }
                if (job.status.finished) {
                    if (job.outputPath != null && job.status == JobStatus.SUCCESS) {
                        IconAction(Icons.Rounded.Share) {
                            shareFile(context, job.outputPath)
                        }
                    }
                    IconAction(Icons.Rounded.Close) { onRemove() }
                } else {
                    IconAction(Icons.Rounded.Cancel, tint = Color(0xFFFF3B30)) { onCancel() }
                }
            }

            if (!job.status.finished) {
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { job.progress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = AppBlue,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                Row {
                    Text(
                        text = job.message,
                        style = MaterialTheme.typography.labelSmall,
                        color = AppGray,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "${(job.progress * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = AppBlue,
                    )
                }
            } else {
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = buildString {
                            append(job.message)
                            if (job.outputBytes > 0) append(" · ${Fmt.bytes(job.outputBytes)}")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (job.status == JobStatus.FAILED) Color(0xFFFF3B30) else AppGray,
                        modifier = Modifier.weight(1f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (expanded) "收起" else "日志",
                        style = MaterialTheme.typography.labelSmall,
                        color = AppBlue,
                        modifier = Modifier
                            .clickable { expanded = !expanded }
                            .padding(4.dp),
                    )
                    Spacer(Modifier.width(2.dp))
                    Text(
                        text = "导出日志",
                        style = MaterialTheme.typography.labelSmall,
                        color = AppBlue,
                        modifier = Modifier
                            .clickable { onExportLog() }
                            .padding(4.dp),
                    )
                }
            }

            AnimatedVisibility(visible = expanded) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                ) {
                    Text(
                        text = job.log.takeLast(1800).ifBlank { "暂无日志" },
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            lineHeight = 14.sp,
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(10.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun IconAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color = AppGray,
    onClick: () -> Unit,
) {
    Icon(
        imageVector = icon,
        contentDescription = null,
        tint = tint,
        modifier = Modifier
            .size(34.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .padding(7.dp),
    )
}

private fun statusColor(status: JobStatus): Color = when (status) {
    JobStatus.SUCCESS -> AppGreen
    JobStatus.FAILED -> Color(0xFFFF3B30)
    JobStatus.CANCELLED -> AppGray
    JobStatus.RUNNING -> AppBlue
    JobStatus.PREPARING -> AppOrange
    JobStatus.QUEUED -> AppGray
}

private fun shareFile(context: android.content.Context, path: String) {
    runCatching {
        val file = File(path)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = if (path.endsWith(".m4a")) "audio/mp4" else "video/mp4"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "分享视频"))
    }
}
