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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jiafenle.bta.data.model.CachedVideo
import com.jiafenle.bta.ui.MainViewModel
import com.jiafenle.bta.ui.VideoDetailSheet
import com.jiafenle.bta.ui.components.DockBar
import com.jiafenle.bta.ui.components.Tab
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

    BackHandler(enabled = detail != null || showPrivilege) {
        if (detail != null) detail = null else showPrivilege = false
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
                    onScan = scan,
                    onOpenVideo = { detail = it },
                    onOpenPrivilege = { showPrivilege = true },
                )

                tab == Tab.TASKS -> TasksScreen(
                    jobs = jobs,
                    onCancel = vm::cancelJob,
                    onRemove = vm::removeJob,
                    onClearFinished = vm::clearFinishedJobs,
                    onOpenLibrary = { tab = Tab.LIBRARY },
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
                )
            }
        }

        if (!showPrivilege) {
            Box(modifier = Modifier.align(Alignment.BottomCenter)) {
                DockBar(
                    selected = tab,
                    onSelect = { tab = it },
                    onScan = scan,
                )
            }
        }
    }

    detail?.let { video ->
        VideoDetailSheet(
            video = video,
            onDismiss = { detail = null },
            onStartJob = { mode ->
                vm.startJob(video, mode)
                tab = Tab.TASKS
            },
            onDelete = { vm.deleteCache(video) },
        )
    }
}
