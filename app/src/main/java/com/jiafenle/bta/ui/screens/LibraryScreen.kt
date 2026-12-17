package com.jiafenle.bta.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.jiafenle.bta.data.model.CachedVideo
import com.jiafenle.bta.data.model.VideoCodec
import com.jiafenle.bta.ffmpeg.EncodeMode
import com.jiafenle.bta.ui.components.EmptyState
import com.jiafenle.bta.ui.components.LargeTitleBlock
import com.jiafenle.bta.ui.components.Pill
import com.jiafenle.bta.ui.components.SegmentedControl
import com.jiafenle.bta.ui.theme.AppBlue
import com.jiafenle.bta.ui.theme.AppGray
import com.jiafenle.bta.ui.theme.AppGreen
import com.jiafenle.bta.ui.theme.AppPink
import com.jiafenle.bta.ui.theme.AppPurple
import com.jiafenle.bta.util.Fmt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    videos: List<CachedVideo>,
    loading: Boolean,
    error: String?,
    progress: String,
    batchMode: Boolean,
    selectedIds: Set<String>,
    onScan: () -> Unit,
    onOpenVideo: (CachedVideo) -> Unit,
    onOpenPrivilege: () -> Unit,
    onEnterBatch: (String?) -> Unit,
    onExitBatch: () -> Unit,
    onToggleSelect: (String) -> Unit,
    onSelectAll: (List<String>) -> Unit,
    onClearSelection: () -> Unit,
    onStartBatch: (List<CachedVideo>, EncodeMode) -> Unit,
    onDeleteBatch: (List<CachedVideo>) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(0) }
    var showModeSheet by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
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
    val selectedVideos = videos.filter { it.id in selectedIds }
    val allFilteredSelected = filtered.isNotEmpty() && filtered.all { it.id in selectedIds }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            contentPadding = PaddingValues(bottom = if (batchMode) 110.dp else 118.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            item {
                if (batchMode) {
                    LargeTitleBlock(
                        title = "批量管理",
                        subtitle = "已选 ${selectedVideos.size} 项 · ${Fmt.bytes(selectedVideos.sumOf { it.sizeBytes })}",
                        trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = if (allFilteredSelected) "取消全选" else "全选",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = AppBlue,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable(enabled = filtered.isNotEmpty()) {
                                            if (allFilteredSelected) onClearSelection()
                                            else onSelectAll(filtered.map { it.id })
                                        }
                                        .padding(horizontal = 6.dp, vertical = 6.dp),
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "完成",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = AppBlue,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { onExitBatch() }
                                        .padding(horizontal = 6.dp, vertical = 6.dp),
                                )
                            }
                        },
                    )
                } else {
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

            if (batchMode && filtered.isNotEmpty()) {
                item {
                    Text(
                        text = "点击视频勾选或取消，右上角「完成」退出批量管理",
                        style = MaterialTheme.typography.labelSmall,
                        color = AppGray,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                    )
                }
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
                    VideoRow(
                        video = video,
                        batchMode = batchMode,
                        selected = video.id in selectedIds,
                        onClick = {
                            if (batchMode) onToggleSelect(video.id) else onOpenVideo(video)
                        },
                        onLongClick = {
                            if (!batchMode) onEnterBatch(video.id)
                        },
                    )
                }
            }
        }

        if (batchMode) {
            BatchActionBar(
                selectedCount = selectedVideos.size,
                onPackage = { onStartBatch(selectedVideos, EncodeMode.COPY) },
                onTranscode = { if (selectedVideos.isNotEmpty()) showModeSheet = true },
                onAudio = { onStartBatch(selectedVideos, EncodeMode.AUDIO) },
                onDelete = { if (selectedVideos.isNotEmpty()) showDeleteConfirm = true },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }

    if (showModeSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showModeSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.background,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
            ) {
                Text(
                    text = "批量转码 · ${selectedVideos.size} 项",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "选择目标编码格式，任务会加入队列依次处理。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppGray,
                )
                Spacer(Modifier.height(14.dp))
                listOf(EncodeMode.H264, EncodeMode.HEVC, EncodeMode.AV1).forEach { mode ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 5.dp)
                            .clickable {
                                showModeSheet = false
                                onStartBatch(selectedVideos, mode)
                            },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = when (mode) {
                                    EncodeMode.H264 -> Icons.Rounded.HighQuality
                                    else -> Icons.Rounded.Movie
                                },
                                contentDescription = null,
                                tint = when (mode) {
                                    EncodeMode.H264 -> AppBlue
                                    EncodeMode.HEVC -> AppGreen
                                    else -> AppPurple
                                },
                                modifier = Modifier.size(22.dp),
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = mode.detail,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AppGray,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("删除 ${selectedVideos.size} 个缓存？") },
            text = {
                Text(
                    "将删除这些缓存的原始目录（视频、音频、弹幕与封面信息），" +
                        "共释放 ${Fmt.bytes(selectedVideos.sumOf { it.sizeBytes })}，操作无法恢复。",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    onDeleteBatch(selectedVideos)
                }) {
                    Text("删除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun BatchActionBar(
    selectedCount: Int,
    onPackage: () -> Unit,
    onTranscode: () -> Unit,
    onAudio: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .padding(bottom = bottomInset + 8.dp),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f),
        border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 14.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BatchAction(Icons.Rounded.Movie, "封装", AppBlue, selectedCount > 0, Modifier.weight(1f), onPackage)
            BatchAction(Icons.Rounded.HighQuality, "转码", AppPurple, selectedCount > 0, Modifier.weight(1f), onTranscode)
            BatchAction(Icons.Rounded.MusicNote, "音频", AppPink, selectedCount > 0, Modifier.weight(1f), onAudio)
            BatchAction(
                Icons.Rounded.DeleteOutline,
                "删除",
                Color(0xFFFF3B30),
                selectedCount > 0,
                Modifier.weight(1f),
                onDelete,
            )
        }
    }
}

@Composable
private fun BatchAction(
    icon: ImageVector,
    label: String,
    tint: Color,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = enabled) { onClick() }
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (enabled) tint else tint.copy(alpha = 0.35f),
            modifier = Modifier.size(23.dp),
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
            color = if (enabled) tint else tint.copy(alpha = 0.35f),
            textAlign = TextAlign.Center,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VideoRow(
    video: CachedVideo,
    modifier: Modifier = Modifier,
    batchMode: Boolean = false,
    selected: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 5.dp)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        shape = RoundedCornerShape(16.dp),
        color = if (selected) AppBlue.copy(alpha = 0.07f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (selected) 1.dp else 0.6.dp,
            color = if (selected) AppBlue.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outlineVariant,
        ),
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
            if (batchMode) {
                Icon(
                    imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                    contentDescription = if (selected) "已选择" else "未选择",
                    tint = if (selected) AppBlue else Color(0xFFC7C7CC),
                    modifier = Modifier.size(24.dp),
                )
            } else {
                Icon(
                    Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = Color(0xFFC7C7CC),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}
