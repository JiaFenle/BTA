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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.jiafenle.bta.data.model.CachedVideo
import com.jiafenle.bta.data.model.VideoCodec
import com.jiafenle.bta.ui.components.EmptyState
import com.jiafenle.bta.ui.components.LargeTitleBlock
import com.jiafenle.bta.ui.components.Pill
import com.jiafenle.bta.ui.components.SegmentedControl
import com.jiafenle.bta.ui.theme.AppBlue
import com.jiafenle.bta.ui.theme.AppGray
import com.jiafenle.bta.ui.theme.AppGreen
import com.jiafenle.bta.ui.theme.AppPurple
import com.jiafenle.bta.util.Fmt

@Composable
fun LibraryScreen(
    videos: List<CachedVideo>,
    loading: Boolean,
    error: String?,
    progress: String,
    onScan: () -> Unit,
    onOpenVideo: (CachedVideo) -> Unit,
    onOpenPrivilege: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(0) }
    val filters = listOf("全部", "H.264", "H.265", "AV1")

    val filtered = videos.filter { video ->
        val matchQuery = query.isBlank() ||
            video.title.contains(query, true) ||
            video.owner?.contains(query, true) == true ||
            video.pageTitle?.contains(query, true) == true
        val matchFilter = when (filter) {
            1 -> video.codec == VideoCodec.AVC
            2 -> video.codec == VideoCodec.HEVC
            3 -> video.codec == VideoCodec.AV1
            else -> true
        }
        matchQuery && matchFilter
    }

    LazyColumn(
        contentPadding = PaddingValues(bottom = 118.dp),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        item {
            LargeTitleBlock(
                title = "媒体库",
                subtitle = "${videos.size} 个缓存 · ${Fmt.bytes(videos.sumOf { it.sizeBytes })}",
                trailing = {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .size(38.dp)
                            .clickable(enabled = !loading) { onScan() },
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (loading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = AppBlue,
                                )
                            } else {
                                Icon(
                                    Icons.Rounded.Refresh,
                                    contentDescription = "刷新",
                                    tint = AppBlue,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                },
            )
        }

        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                placeholder = {
                    Text("搜索标题、UP 主", style = MaterialTheme.typography.bodyMedium, color = AppGray)
                },
                leadingIcon = {
                    Icon(Icons.Rounded.Search, contentDescription = null, tint = AppGray, modifier = Modifier.size(18.dp))
                },
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color.Transparent,
                    unfocusedBorderColor = Color.Transparent,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(top = 6.dp)
                    .height(50.dp),
            )
        }

        item {
            SegmentedControl(
                options = filters,
                selected = filter,
                onSelect = { filter = it },
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .padding(top = 10.dp),
            )
        }

        if (loading && videos.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 80.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CircularProgressIndicator(color = AppBlue, strokeWidth = 2.5.dp)
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = progress.ifBlank { "正在扫描缓存…" },
                        style = MaterialTheme.typography.bodyMedium,
                        color = AppGray,
                    )
                }
            }
        } else if (videos.isEmpty() && error != null) {
            item {
                EmptyState(
                    icon = Icons.Rounded.ErrorOutline,
                    title = "无法读取缓存",
                    message = error,
                    actionText = "去配置提权",
                    onAction = onOpenPrivilege,
                )
            }
        } else if (filtered.isEmpty()) {
            item {
                EmptyState(
                    icon = Icons.Rounded.VideoLibrary,
                    title = if (videos.isEmpty()) "没有缓存视频" else "没有匹配结果",
                    message = if (videos.isEmpty()) {
                        "在哔哩哔哩中缓存视频后，点击扫描即可导入。"
                    } else {
                        "换个关键词或筛选条件试试。"
                    },
                    actionText = if (videos.isEmpty()) "扫描缓存" else null,
                    onAction = onScan,
                )
            }
        } else {
            items(filtered, key = { it.id }) { video ->
                VideoRow(video) { onOpenVideo(video) }
            }
        }
    }
}

@Composable
fun VideoRow(video: CachedVideo, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 5.dp)
            .clickable { onClick() },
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
                    .width(104.dp)
                    .height(62.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0xFF2C2C2E), Color(0xFF48484A)),
                        ),
                    ),
            ) {
                if (video.coverUrl != null) {
                    AsyncImage(
                        model = video.coverUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().height(62.dp),
                    )
                }
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp),
                    shape = RoundedCornerShape(4.dp),
                    color = Color.Black.copy(alpha = 0.6f),
                ) {
                    Text(
                        text = if (video.durationMs > 0) Fmt.duration(video.durationMs) else video.quality.label,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                    )
                }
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
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Pill(video.quality.label, AppBlue)
                    Spacer(Modifier.width(5.dp))
                    Pill(
                        video.codec.label,
                        when (video.codec) {
                            VideoCodec.AV1 -> AppPurple
                            VideoCodec.HEVC -> AppGreen
                            VideoCodec.AVC -> AppBlue
                            VideoCodec.UNKNOWN -> AppGray
                        },
                    )
                    if (!video.completed) {
                        Spacer(Modifier.width(5.dp))
                        Pill("未完成", Color(0xFFFF9500))
                    }
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    text = listOfNotNull(
                        video.owner,
                        Fmt.bytes(video.sizeBytes),
                        Fmt.ago(video.saveTimeMs).takeIf { it.isNotBlank() },
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = AppGray,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = Color(0xFFC7C7CC),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
