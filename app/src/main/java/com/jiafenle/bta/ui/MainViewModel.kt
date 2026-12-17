package com.jiafenle.bta.ui

import android.app.Application
import android.hardware.usb.UsbDevice
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.jiafenle.bta.BtaApp
import com.jiafenle.bta.data.AppSettings
import com.jiafenle.bta.data.BiliCacheParser
import com.jiafenle.bta.data.SettingsStore
import com.jiafenle.bta.data.model.CachedVideo
import com.jiafenle.bta.ffmpeg.EncodeMode
import com.jiafenle.bta.ffmpeg.JobRepository
import com.jiafenle.bta.ffmpeg.TranscodeJob
import com.jiafenle.bta.priv.PrivilegeMode
import com.jiafenle.bta.priv.ShizukuBridge
import com.jiafenle.bta.service.TranscodeService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class LibraryState(
    val loading: Boolean = false,
    val videos: List<CachedVideo> = emptyList(),
    val error: String? = null,
    val lastScanAt: Long = 0,
    val progress: String = "",
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as BtaApp
    private val graph = app

    val settings: StateFlow<AppSettings> = graph.settings.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    private val _library = MutableStateFlow(LibraryState())
    val library: StateFlow<LibraryState> = _library.asStateFlow()

    val jobs = JobRepository.jobs
    val privilegeStatus = graph.privilege.status
    val shizukuState = ShizukuBridge.state

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _toast = MutableStateFlow<String?>(null)
    val toast: StateFlow<String?> = _toast.asStateFlow()

    private var initialized = false

    init {
        viewModelScope.launch {
            val current = graph.settings.settings.first()
            if (!initialized) {
                initialized = true
                if (current.privilegeMode != PrivilegeMode.NONE &&
                    current.privilegeMode != PrivilegeMode.ADB_WIRED
                ) {
                    graph.privilege.activate(current.privilegeMode, current.adbHost, current.adbPort)
                }
                if (current.autoScan) scan()
            }
        }
    }

    fun consumeToast() {
        _toast.value = null
    }

    fun scan() {
        if (_library.value.loading) return
        viewModelScope.launch {
            _library.update { it.copy(loading = true, error = null, progress = "正在扫描缓存目录…") }
            val current = graph.settings.settings.first()
            val roots = BiliCacheParser.effectiveRoots(current.cacheRoot)
            val collected = LinkedHashMap<String, CachedVideo>()
            var readableRoots = 0
            var attempted = 0
            withContext(Dispatchers.IO) {
                roots.forEach { (root, source) ->
                    attempted++
                    _library.update { it.copy(progress = "扫描 $root") }
                    val snapshot = graph.fs.snapshot(root) ?: return@forEach
                    readableRoots++
                    if (snapshot.isEmpty()) return@forEach
                    val list = BiliCacheParser.scanRoot(
                        fs = graph.fs,
                        root = root,
                        source = source,
                        snapshot = snapshot,
                    ) { message -> _library.update { it.copy(progress = message) } }
                    list.forEach { collected[it.id] = it }
                }
            }
            val videos = collected.values.sortedWith(
                compareByDescending<CachedVideo> { it.saveTimeMs }.thenBy { it.title },
            )
            val error = when {
                videos.isNotEmpty() -> null
                readableRoots == 0 -> "无法读取缓存目录。Android 11+ 限制了 Android/data 访问，请到「设置 → 提权中心」启用 Root、Shizuku 或 ADB。"
                attempted > 0 -> "未发现 B 站缓存。请确认已在哔哩哔哩中缓存视频。"
                else -> null
            }
            val now = System.currentTimeMillis()
            graph.settings.setLastScan(now)
            _library.value = LibraryState(
                loading = false,
                videos = videos,
                error = error,
                lastScanAt = now,
                progress = "",
            )
        }
    }

    fun activatePrivilege(mode: PrivilegeMode, host: String = "127.0.0.1", port: Int = 5555) {
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            val result = graph.privilege.activate(mode, host, port)
            _busy.value = false
            if (result.ok) {
                graph.settings.setPrivilegeMode(mode)
                if (mode == PrivilegeMode.ADB_WIRELESS) {
                    graph.settings.setAdb(host, port)
                }
                _toast.value = "已启用 ${mode.label}"
                if (_library.value.videos.isEmpty()) scan()
            } else {
                _toast.value = result.message.ifBlank { "启用失败" }
            }
        }
    }

    fun deactivatePrivilege() {
        viewModelScope.launch {
            graph.privilege.deactivate()
            graph.settings.setPrivilegeMode(PrivilegeMode.NONE)
            _toast.value = "已切换为标准模式"
        }
    }

    fun requestShizukuPermission() {
        ShizukuBridge.refresh()
        ShizukuBridge.requestPermission()
    }

    fun refreshShizuku() {
        ShizukuBridge.refresh()
    }

    fun findUsbDevice(): UsbDevice? = graph.privilege.findAdbDevice()

    fun usbPermissionGranted(device: UsbDevice): Boolean = graph.privilege.hasUsbPermission(device)

    fun activateWired() {
        activatePrivilege(PrivilegeMode.ADB_WIRED)
    }

    fun startJob(video: CachedVideo, mode: EncodeMode) {
        val outputDir = File(app.getExternalFilesDir(null), "Exports").apply { mkdirs() }
        val job = TranscodeJob(
            title = video.displayTitle,
            mode = mode,
            videoFile = video.videoFile,
            audioFile = video.audioFile,
            durationMs = video.durationMs,
            sourceBytes = video.sizeBytes,
            outputDir = outputDir.path,
        )
        JobRepository.add(job)
        TranscodeService.start(app, job.id)
        _toast.value = "已开始${mode.label}任务"
    }

    fun cancelJob(id: String) {
        TranscodeService.cancel(app, id)
        JobRepository.cancel(id)
    }

    fun removeJob(id: String) = JobRepository.remove(id)

    fun clearFinishedJobs() = JobRepository.clearFinished()

    fun deleteCache(video: CachedVideo) {
        val target = video.dir.trimEnd('/')
        val roots = BiliCacheParser.effectiveRoots(settings.value.cacheRoot)
            .map { it.first.trimEnd('/') }
        val unsafe = roots.any { root ->
            target == root || target.length <= root.length + 1 || !target.startsWith("$root/")
        }
        if (unsafe) {
            _toast.value = "路径异常，已阻止删除操作"
            return
        }
        viewModelScope.launch {
            val deleted = withContext(Dispatchers.IO) { graph.fs.delete(target) }
            if (deleted) {
                _library.update { state -> state.copy(videos = state.videos.filterNot { it.id == video.id }) }
                _toast.value = "已删除缓存：${video.title}"
            } else {
                _toast.value = "删除失败，请检查提权状态"
            }
        }
    }

    fun setDefaultEncode(key: String) {
        viewModelScope.launch { graph.settings.setDefaultEncode(key) }
    }

    fun setDeleteSource(value: Boolean) {
        viewModelScope.launch { graph.settings.setDeleteSource(value) }
    }

    fun setCacheRoot(path: String) {
        viewModelScope.launch { graph.settings.setCacheRoot(path.trim()) }
    }

    fun setAutoScan(value: Boolean) {
        viewModelScope.launch { graph.settings.setAutoScan(value) }
    }

    fun settingsStore(): SettingsStore = graph.settings
}
