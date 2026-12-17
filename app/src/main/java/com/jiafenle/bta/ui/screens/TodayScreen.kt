package com.jiafenle.bta.ui.screens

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.VideoLibrary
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.jiafenle.bta.data.model.CachedVideo
import com.jiafenle.bta.ui.components.Tab
import com.jiafenle.bta.ui.theme.AppBlue
import com.jiafenle.bta.ui.theme.AppGray
import com.jiafenle.bta.ui.theme.AppGreen
import com.jiafenle.bta.ui.theme.AppOrange
import com.jiafenle.bta.ui.theme.AppPurple
import com.jiafenle.bta.util.Fmt
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun TodayScreen(
    videos: List<CachedVideo>,
    scanning: Boolean,
    lastScanAt: Long,
    privilegeActive: Boolean,
    privilegeLabel: String,
    onScan: () -> Unit,
    onOpenTab: (Tab) -> Unit,
    onOpenPrivilege: () -> Unit,
    onOpenVideo: (CachedVideo) -> Unit,
) {
    val totalBytes = videos.sumOf { it.sizeBytes }
    val codecs = videos.map { it.codec }.distinct()
    val today = SimpleDateFormat("M月d日 EEEE", Locale.CHINA).format(Date())

    LazyColumn(
        contentPadding = PaddingValues(top = 8.dp, bottom = 118.dp),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        item {
            Text(
                text = today,
                style = MaterialTheme.typography.labelSmall,
                color = AppGray,
                modifier = Modifier.padding(start = 22.dp, top = 10.dp),
            )
            Text(
                text = "今天",
                style = MaterialTheme.typography.displayLarge.copy(fontSize = 38.sp),
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(start = 20.dp, bottom = 4.dp),
            )
        }

        item {
            Spacer(Modifier.height(10.dp))
            HeroCard(
                loading = scanning,
                count = videos.size,
                totalBytes = totalBytes,
                codecs = codecs.joinToString(" / ") { it.label }.ifBlank { "H.264 / H.265 / AV1" },
                onScan = onScan,
            )
        }

        if (!privilegeActive) {
            item {
                Spacer(Modifier.height(16.dp))
                PrivilegeBanner(privilegeLabel, onOpenPrivilege)
            }
        }

        item {
            Spacer(Modifier.height(8.dp))
            Text(
                text = "快捷入口",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(start = 20.dp, top = 22.dp, bottom = 10.dp),
            )
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                QuickAction(
                    icon = Icons.Rounded.VideoLibrary,
                    title = "媒体库",
                    subtitle = "${videos.size} 个缓存",
                    gradient = listOf(AppBlue, Color(0xFF5AC8FA)),
                    modifier = Modifier.weight(1f),
                ) { onOpenTab(Tab.LIBRARY) }
                QuickAction(
                    icon = Icons.Rounded.Sync,
                    title = "转码任务",
                    subtitle = "FFmpeg",
                    gradient = listOf(Color(0xFF34C759), Color(0xFF30D158)),
                    modifier = Modifier.weight(1f),
                ) { onOpenTab(Tab.TASKS) }
                QuickAction(
                    icon = Icons.Rounded.Security,
                    title = "提权中心",
                    subtitle = if (privilegeActive) "已启用" else "未启用",
                    gradient = listOf(AppOrange, Color(0xFFFF6B22)),
                    modifier = Modifier.weight(1f),
                ) { onOpenPrivilege() }
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(top = 26.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "最近缓存",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "查看全部",
                    style = MaterialTheme.typography.labelLarge,
                    color = AppBlue,
                    modifier = Modifier.clickable { onOpenTab(Tab.LIBRARY) },
                )
            }
        }

        if (videos.isEmpty()) {
            item {
                EmptyRecent(scanning)
            }
        } else {
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(videos.take(8), key = { it.id }) { video ->
                        RecentCard(video) { onOpenVideo(video) }
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(24.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = AppGray, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (lastScanAt > 0) "上次扫描 ${Fmt.ago(lastScanAt)}" else "尚未扫描",
                    style = MaterialTheme.typography.labelSmall,
                    color = AppGray,
                )
            }
        }
    }
}

@Composable
private fun HeroCard(
    loading: Boolean,
    count: Int,
    totalBytes: Long,
    codecs: String,
    onScan: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(224.dp)
            .clip(RoundedCornerShape(26.dp))
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF0A84FF), Color(0xFF5856D6), Color(0xFFBF5AF2)),
                ),
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(22.dp),
        ) {
            Text(
                text = "BTA · 缓存管家",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.78f),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "把 B 站缓存\n变成可用的视频",
                style = MaterialTheme.typography.displayLarge.copy(
                    fontSize = 30.sp,
                    lineHeight = 35.sp,
                ),
                color = Color.White,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "FFmpeg 编解码 · H.264 / H.265 / AV1",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.85f),
            )
            Spacer(Modifier.weight(1f))
            Row(verticalAlignment = Alignment.CenterVertically) {
                HeroStat("$count", "个缓存")
                Spacer(Modifier.width(18.dp))
                HeroStat(Fmt.bytes(totalBytes), "占用空间")
                Spacer(Modifier.weight(1f))
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color.White,
                    modifier = Modifier.clickable(enabled = !loading) { onScan() },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (loading) "扫描中…" else "立即扫描",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color(0xFF0A6CFF),
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            Icons.Rounded.ArrowForward,
                            contentDescription = null,
                            tint = Color(0xFF0A6CFF),
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroStat(value: String, label: String) {
    Column {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            color = Color.White,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.75f),
        )
    }
}

@Composable
private fun PrivilegeBanner(label: String, onClick: () -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clickable { onClick() },
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFFFFF4E0),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(Color(0xFFFF9500)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Lock, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = "无法读取 Android/data？",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color(0xFF4A3200),
                )
                Text(
                    text = "当前：$label · 点击配置 Root / Shizuku / ADB 提权",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFF8A6D3B),
                )
            }
            Icon(
                Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = Color(0xFFC79A3B),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun QuickAction(
    icon: ImageVector,
    title: String,
    subtitle: String,
    gradient: List<Color>,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        modifier = modifier.clickable { onClick() },
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(Brush.linearGradient(gradient)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(19.dp))
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = AppGray,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun RecentCard(video: CachedVideo, onClick: () -> Unit) {
    Column(modifier = Modifier.width(160.dp).clickable { onClick() }) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(96.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF1C1C1E)),
        ) {
            if (video.coverUrl != null) {
                AsyncImage(
                    model = video.coverUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().height(96.dp),
                )
            }
            Surface(
                modifier = Modifier.align(Alignment.BottomStart).padding(6.dp),
                shape = RoundedCornerShape(5.dp),
                color = Color.Black.copy(alpha = 0.55f),
            ) {
                Text(
                    text = if (video.durationMs > 0) Fmt.duration(video.durationMs) else video.quality.label,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                )
            }
        }
        Spacer(Modifier.height(7.dp))
        Text(
            text = video.displayTitle,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = "${video.quality.label} · ${video.codec.label}",
            style = MaterialTheme.typography.labelSmall,
            color = AppGray,
        )
    }
}

@Composable
private fun EmptyRecent(scanning: Boolean) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(Modifier.padding(20.dp)) {
            Text(
                text = if (scanning) "正在扫描缓存…" else "还没有发现缓存视频",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "在哔哩哔哩中缓存视频后，点击底部扫描按钮即可导入管理。",
                style = MaterialTheme.typography.bodyMedium,
                color = AppGray,
            )
        }
    }
}
