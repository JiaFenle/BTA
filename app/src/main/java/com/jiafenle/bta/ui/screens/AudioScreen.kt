package com.jiafenle.bta.ui.screens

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jiafenle.bta.data.model.CachedVideo
import com.jiafenle.bta.ffmpeg.EncodeMode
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
import com.jiafenle.bta.ui.theme.AppPink
import com.jiafenle.bta.util.Fmt
import java.io.File

@Composable
fun AudioScreen(
    videos: List<CachedVideo>,
    jobs: List<TranscodeJob>,
    loading: Boolean,
    preparingTitle: String?,
    onPlayCached: (CachedVideo) -> Unit,
    onPlayCachedExternal: (CachedVideo) -> Unit,
    onExtractAudio: (CachedVideo) -> Unit,
    onPlayFile: (String, String) -> Unit,
    onPlayFileExternal: (String, Boolean) -> Unit,
    onOpenLibrary: () -> Unit,
) {
    val audioTracks = videos.filter { it.hasAudio }
    val exported = jobs.filter { job ->
        job.mode == EncodeMode.AUDIO &&
            job.status == JobStatus.SUCCESS &&
            !job.outputPath.isNullOrBlank() &&
            File(job.outputPath).exists()
    }

    LazyColumn(
        contentPadding = PaddingValues(bottom = 118.dp),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        item {
            LargeTitleBlock(
                title = "音频",
                subtitle = "${audioTracks.size} 条缓存音轨",
            )
        }

        if (preparingTitle != null) {
            item {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = AppBlue.copy(alpha = 0.1f),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(15.dp),
                            strokeWidth = 2.dp,
                            color = AppBlue,
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "正在准备播放：$preparingTitle",
                            style = MaterialTheme.typography.labelMedium,
                            color = AppBlue,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        if (loading && videos.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 64.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CircularProgressIndicator(color = AppBlue, strokeWidth = 2.5.dp)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "正在扫描缓存…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = AppGray,
                    )
                }
            }
        } else if (audioTracks.isEmpty() && exported.isEmpty()) {
            item {
                EmptyState(
                    icon = Icons.Rounded.MusicNote,
                    title = "还没有音频",
                    message = "在哔哩哔哩缓存视频后，其中的音轨会单独列在这里，可应用内播放、应用外播放或提取为 M4A。",
                    actionText = "去媒体库",
                    onAction = onOpenLibrary,
                )
            }
        }

        if (audioTracks.isNotEmpty()) {
            item { SectionHeader("缓存音轨") }
            items(audioTracks, key = { "audio_${it.id}" }) { video ->
                AudioTrackRow(
                    video = video,
                    onPlay = { onPlayCached(video) },
                    onPlayExternal = { onPlayCachedExternal(video) },
                    onExtract = { onExtractAudio(video) },
                )
            }
        }

        if (exported.isNotEmpty()) {
            item { SectionHeader("已导出音频") }
            items(exported, key = { "export_${it.id}" }) { job ->
                val path = job.outputPath ?: return@items
                ExportedAudioRow(
                    job = job,
                    onPlay = { onPlayFile(path, job.title) },
                    onPlayExternal = { onPlayFileExternal(path, true) },
                )
            }
        }
    }
}

@Composable
private fun AudioTrackRow(
    video: CachedVideo,
    onPlay: () -> Unit,
    onPlayExternal: () -> Unit,
    onExtract: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 5.dp)
            .clickable { onPlay() },
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(Brush.linearGradient(listOf(AppPink, AppOrange))),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(26.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = video.displayTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Pill(video.quality.label, AppBlue)
                    Spacer(Modifier.width(5.dp))
                    Pill(video.codec.label, AppGray)
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    text = listOfNotNull(
                        video.owner,
                        if (video.durationMs > 0) Fmt.duration(video.durationMs) else null,
                        Fmt.bytes(video.sizeBytes),
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = AppGray,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Surface(
                    shape = CircleShape,
                    color = AppBlue,
                    modifier = Modifier
                        .size(36.dp)
                        .clickable { onPlay() },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Rounded.PlayArrow,
                            contentDescription = "应用内播放",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row {
                    SmallIconAction(Icons.Rounded.OpenInNew, "应用外播放", AppGray) { onPlayExternal() }
                    Spacer(Modifier.width(2.dp))
                    SmallIconAction(Icons.Rounded.FileDownload, "提取为 M4A", AppGray) { onExtract() }
                }
            }
        }
    }
}

@Composable
private fun ExportedAudioRow(
    job: TranscodeJob,
    onPlay: () -> Unit,
    onPlayExternal: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 5.dp)
            .clickable { onPlay() },
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(Brush.linearGradient(listOf(AppGreen, Color(0xFF30D158)))),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(26.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = job.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Pill("M4A", AppGreen)
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "${Fmt.bytes(job.outputBytes)} · ${Fmt.ago(job.finishedAt)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = AppGray,
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = CircleShape,
                    color = AppBlue,
                    modifier = Modifier
                        .size(36.dp)
                        .clickable { onPlay() },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Rounded.PlayArrow,
                            contentDescription = "应用内播放",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
                Spacer(Modifier.width(4.dp))
                SmallIconAction(Icons.Rounded.OpenInNew, "应用外播放", AppGray) { onPlayExternal() }
            }
        }
    }
}

@Composable
private fun SmallIconAction(
    icon: ImageVector,
    description: String,
    tint: Color,
    onClick: () -> Unit,
) {
    Icon(
        imageVector = icon,
        contentDescription = description,
        tint = tint,
        modifier = Modifier
            .size(30.dp)
            .clip(RoundedCornerShape(9.dp))
            .clickable { onClick() }
            .padding(6.dp),
    )
}
