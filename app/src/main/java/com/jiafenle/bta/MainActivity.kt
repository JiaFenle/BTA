package com.jiafenle.bta

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jiafenle.bta.data.model.CachedVideo
import com.jiafenle.bta.ffmpeg.EncodeMode
import com.jiafenle.bta.ui.MainViewModel
import com.jiafenle.bta.ui.PlayerOverlay
import com.jiafenle.bta.ui.VideoDetailSheet
import com.jiafenle.bta.ui.components.DockBar
import com.jiafenle.bta.ui.components.Tab
import com.jiafenle.bta.ui.screens.AudioScreen
import com.jiafenle.bta.ui.screens.LibraryScreen
import com.jiafenle.bta.ui.screens.PrivilegeScreen
import com.jiafenle.bta.ui.screens.SettingsScreen
import com.jiafenle.bta.ui.screens.TasksScreen
import com.jiafenle.bta.ui.screens.TodayScreen
import com.jiafenle.bta.ui.theme.BtaTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            BtaTheme {
                val vm: MainViewModel = viewModel()
                BtaRoot(vm)
            }
        }
    }
}

@Composable
private fun BtaRoot(vm: MainViewModel) {
    val context = LocalContext.current
    val library by vm.library.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val privilege by vm.privilegeStatus.collectAsStateWithLifecycle()
    val shizuku by vm.shizukuState.collectAsStateWithLifecycle()
    val jobs by vm.jobs.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val toast by vm.toast.collectAsStateWithLifecycle()
    val batchMode by vm.batchMode.collectAsStateWithLifecycle()
    val selection by vm.selection.collectAsStateWithLifecycle()
    val preparing by vm.preparing.collectAsStateWithLifecycle()
    val playerRequest by vm.playerRequest.collectAsStateWithLifecycle()
    val logStats by vm.logStats.collectAsStateWithLifecycle()

    var tab by rememberSaveable { mutableStateOf(Tab.TODAY) }
    var showPrivilege by rememberSaveable { mutableStateOf(false) }
    var detail by remember { mutableStateOf<CachedVideo?>(null) }

    val notifier = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notifier.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(toast) {
        toast?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            vm.consumeToast()
        }
    }

    val closeSelectionOrSheet = {
        when {
            playerRequest != null -> vm.closePlayer()
            detail != null -> detail = null
            tab == Tab.LIBRARY && batchMode -> vm.exitBatch()
            showPrivilege -> showPrivilege = false
        }
    }
    BackHandler(enabled = playerRequest != null || detail != null || (tab == Tab.LIBRARY && batchMode) || showPrivilege) {
        closeSelectionOrSheet()
    }

    val scan = {
        tab = Tab.LIBRARY
        vm.scan()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
            when {
                showPrivilege -> PrivilegeScreen(
                    status = privilege,
                    shizuku = shizuku,
                    settings = settings,
                    busy = busy,
                    onBack = { showPrivilege = false },
                    onActivate = { mode, host, port -> vm.activatePrivilege(mode, host, port) },
                    onDeactivate = { vm.deactivatePrivilege() },
                    onRequestShizuku = { vm.requestShizukuPermission() },
                    onRefreshShizuku = { vm.refreshShizuku() },
                )

                tab == Tab.TODAY -> TodayScreen(
                    videos = library.videos,
                    scanning = library.loading,
                    lastScanAt = library.lastScanAt,
                    privilegeActive = privilege.active,
                    privilegeLabel = privilege.mode.label,
                    onScan = scan,
                    onOpenTab = { tab = it },
                    onOpenPrivilege = { showPrivilege = true },
                    onOpenVideo = { detail = it },
                )

                tab == Tab.LIBRARY -> LibraryScreen(
                    videos = library.videos,
                    loading = library.loading,
                    error = library.error,
                    progress = library.progress,
                    batchMode = batchMode,
                    selectedIds = selection,
                    onScan = scan,
                    onOpenVideo = { detail = it },
                    onOpenPrivilege = { showPrivilege = true },
                    onEnterBatch = { vm.enterBatch(it) },
                    onExitBatch = { vm.exitBatch() },
                    onToggleSelect = { vm.toggleSelect(it) },
                    onSelectAll = { vm.selectAll(it) },
                    onClearSelection = { vm.clearSelection() },
                    onStartBatch = { videos, mode ->
                        vm.startBatchJobs(videos, mode)
                        tab = Tab.TASKS
                    },
                    onDeleteBatch = { vm.deleteBatch(it) },
                )

                tab == Tab.AUDIO -> AudioScreen(
                    videos = library.videos,
                    jobs = jobs,
                    loading = library.loading,
                    preparingTitle = preparing,
                    onPlayCached = { vm.play(it, audioOnly = true) },
                    onPlayCachedExternal = { vm.playExternal(it, audioOnly = true) },
                    onExtractAudio = { vm.startJob(it, EncodeMode.AUDIO) },
                    onPlayFile = { path, title -> vm.playLocalFile(path, title, audioOnly = true) },
                    onPlayFileExternal = { path, audioOnly -> vm.playLocalFileExternal(path, audioOnly) },
                    onOpenLibrary = { tab = Tab.LIBRARY },
                )

                tab == Tab.TASKS -> TasksScreen(
                    jobs = jobs,
                    onCancel = vm::cancelJob,
                    onRemove = vm::removeJob,
                    onClearFinished = vm::clearFinishedJobs,
                    onOpenLibrary = { tab = Tab.LIBRARY },
                    onExportLog = vm::exportJobLog,
                )

                else -> SettingsScreen(
                    settings = settings,
                    privilege = privilege,
                    jobCount = jobs.count { it.status.finished },
                    onOpenPrivilege = { showPrivilege = true },
                    onSetCacheRoot = vm::setCacheRoot,
                    onSetDefaultEncode = vm::setDefaultEncode,
                    onSetAutoScan = vm::setAutoScan,
                    onClearJobs = vm::clearFinishedJobs,
                    logStats = logStats,
                    onExportLogs = vm::exportAllLogs,
                    onCleanupLogs = vm::cleanupLogs,
                    onRefreshLogs = vm::refreshLogStats,
                )
            }
        }

        if (!showPrivilege && !(tab == Tab.LIBRARY && batchMode)) {
            Box(modifier = Modifier.align(Alignment.BottomCenter)) {
                DockBar(
                    selected = tab,
                    onSelect = { tab = it },
                )
            }
        }

        if (preparing != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.28f))
                    .clickable(
                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                        indication = null,
                    ) {},
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 12.dp,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.4.dp,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "正在准备播放",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = preparing.orEmpty(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth(0.8f),
                            )
                        }
                    }
                }
            }
        }
    }

    detail?.let { video ->
        VideoDetailSheet(
            video = video,
            onDismiss = { detail = null },
            onPlayInApp = { vm.play(video, audioOnly = false) },
            onPlayExternal = { vm.playExternal(video, audioOnly = false) },
            onStartJob = { mode ->
                vm.startJob(video, mode)
                tab = Tab.TASKS
            },
            onDelete = { vm.deleteCache(video) },
        )
    }

    playerRequest?.let { request ->
        PlayerOverlay(
            request = request,
            onClose = { vm.closePlayer() },
        )
    }
}
