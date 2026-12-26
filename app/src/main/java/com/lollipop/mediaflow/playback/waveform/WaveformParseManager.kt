package com.lollipop.mediaflow.playback.waveform

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshotFlow
import com.lollipop.mediaflow.R
import com.lollipop.mediaflow.data.local.LocalMediaLoader
import com.lollipop.mediaflow.data.local.MediaVisibility
import com.lollipop.mediaflow.data.local.WaveformRecord
import com.lollipop.mediaflow.data.local.WaveformRecordState
import com.lollipop.mediaflow.page.waveform.WaveformParseService
import com.lollipop.mediaflow.tools.PrivacyLock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/** 前台正在抓取中的本地视频 key 集合：后台队列遇到这些视频时跳过，避免重复解码。 */
object WaveformActiveKeys {
    private val keys = ConcurrentHashMap<String, Unit>()

    fun add(key: String) {
        keys[key] = Unit
    }

    fun remove(key: String) {
        keys.remove(key)
    }

    fun contains(key: String): Boolean {
        return keys.containsKey(key)
    }
}

/**
 * 本地视频音量曲线后台解析管理器（进程内单例）。
 *
 * 解析页、前台服务与播放页共享本类的 [state]；队列顺序按视频时长从短到长（未知时长排最后），
 * 解析结果写入本地视频记录表；解析页关闭重开后直接从 [state] 同步实时状态。
 */
object WaveformParseManager {

    enum class Status {
        IDLE,
        RUNNING,
        PAUSED,
        COMPLETED,
        INTERRUPTED
    }

    enum class ItemState {
        PENDING,
        RUNNING,
        FAILED
    }

    data class Item(
        val docId: String,
        val name: String,
        val uri: String,
        val size: Long,
        val lastModified: Long,
        val key: String,
        val durationMs: Long,
        val visibility: MediaVisibility,
        val state: ItemState = ItemState.PENDING,
        val error: String? = null,
        val progress: Int = 0
    )

    data class UiState(
        val status: Status = Status.IDLE,
        val total: Int = 0,
        val completed: Int = 0,
        val items: List<Item> = emptyList(),
        val activeDocId: String? = null,
        val error: String? = null,
        val sessionId: Int = 0,
        val lastRunSuccess: Int = 0,
        val lastRunFailed: Int = 0
    )

    private lateinit var appContext: Context
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = mutableStateOf(UiState())
    val state: State<UiState> = _state

    private var loopJob: Job? = null
    private var lastNotifyAt = 0L

    @Volatile
    private var activeKey: String? = null

    private val repository: WaveformRepository by lazy {
        WaveformRepository(
            context = appContext,
            extractor = LocalAudioWaveformExtractor(appContext)
        )
    }

    fun init(context: Context) {
        appContext = context.applicationContext
        // 隐私模式锁定状态变化时：锁定则暂停运行中的解析，并立即按可见性刷新列表
        scope.launch {
            snapshotFlow { PrivacyLock.isLocked }
                .distinctUntilChanged()
                .drop(1)
                .collect { locked -> onPrivacyLockChanged(locked) }
        }
    }

    /** 当前允许扫描的可见性分区：隐私模式锁定时仅公开分区。 */
    private fun allowedVisibilities(): List<MediaVisibility> {
        return if (PrivacyLock.privateVisibility) {
            listOf(MediaVisibility.Public, MediaVisibility.Private)
        } else {
            listOf(MediaVisibility.Public)
        }
    }

    private fun onPrivacyLockChanged(locked: Boolean) {
        if (!isInitialized()) {
            return
        }
        if (locked && _state.value.status == Status.RUNNING) {
            pause()
        }
        refresh()
    }

    fun isInitialized(): Boolean = ::appContext.isInitialized

    /** 当前是否正在解析指定 key 的视频。 */
    fun isParsingKey(key: String): Boolean = activeKey == key

    fun isRunning(): Boolean = _state.value.status == Status.RUNNING

    /** 重新扫描本地视频与记录，刷新进度与待处理列表（运行中不打断）。 */
    fun refresh() {
        if (!isInitialized() || _state.value.status == Status.RUNNING) {
            return
        }
        scope.launch {
            val inv = scanInventory()
            val cur = _state.value
            if (cur.status == Status.RUNNING) {
                return@launch
            }
            _state.value = cur.copy(
                total = inv.total,
                completed = inv.completed,
                items = inv.items
            )
        }
    }

    /** 开始（或继续）后台解析：按视频时长从短到长排序处理。 */
    fun start() {
        if (!isInitialized() || _state.value.status == Status.RUNNING) {
            return
        }
        scope.launch {
            val inv = scanInventory()
            val session = _state.value.sessionId + 1
            if (inv.items.isEmpty()) {
                _state.value = _state.value.copy(
                    status = Status.IDLE,
                    total = inv.total,
                    completed = inv.completed,
                    items = emptyList(),
                    activeDocId = null,
                    error = appContext.getString(R.string.waveform_parse_empty_pending),
                    sessionId = session
                )
                return@launch
            }
            _state.value = _state.value.copy(
                status = Status.RUNNING,
                total = inv.total,
                completed = inv.completed,
                items = inv.items,
                activeDocId = null,
                error = null,
                sessionId = session
            )
            if (!startService()) {
                onServiceStartFailed()
                return@launch
            }
            updateOngoingNotification(force = true)
            loopJob?.cancel()
            loopJob = scope.launch { runQueue(session) }
        }
    }

    /** 暂停解析：立即取消当前任务（释放解码器），当前视频保持待解析。 */
    fun pause() {
        if (!isInitialized() || _state.value.status != Status.RUNNING) {
            return
        }
        loopJob?.cancel()
        loopJob = null
        activeKey = null
        val cur = _state.value
        _state.value = cur.copy(
            status = Status.PAUSED,
            activeDocId = null,
            items = cur.items.map {
                if (it.state == ItemState.RUNNING) {
                    it.copy(state = ItemState.PENDING, progress = 0)
                } else {
                    it
                }
            }
        )
        stopService()
        WaveformParseNotifier.cancelOngoing(appContext)
    }

    /** 服务启动或前台化失败（系统限制、权限缺失等）。 */
    fun onServiceStartFailed() {
        if (!isInitialized()) {
            return
        }
        loopJob?.cancel()
        loopJob = null
        activeKey = null
        val cur = _state.value
        _state.value = cur.copy(
            status = Status.PAUSED,
            activeDocId = null,
            error = appContext.getString(R.string.waveform_parse_error_fgs_start),
            items = cur.items.map {
                if (it.state == ItemState.RUNNING) {
                    it.copy(state = ItemState.PENDING, progress = 0)
                } else {
                    it
                }
            }
        )
        WaveformParseNotifier.cancelOngoing(appContext)
    }

    /** 系统后台时长配额耗尽（API 35+ `Service.onTimeout`）。 */
    fun onSystemTimeout() {
        if (!isInitialized()) {
            return
        }
        loopJob?.cancel()
        loopJob = null
        activeKey = null
        val cur = _state.value
        _state.value = cur.copy(
            status = Status.INTERRUPTED,
            activeDocId = null,
            error = appContext.getString(R.string.waveform_parse_error_timeout),
            items = cur.items.map {
                if (it.state == ItemState.RUNNING) {
                    it.copy(state = ItemState.PENDING, progress = 0)
                } else {
                    it
                }
            }
        )
        stopService()
        WaveformParseNotifier.cancelOngoing(appContext)
        WaveformParseNotifier.postTimeout(appContext)
    }

    /** 服务被系统销毁时调用：若仍在运行则回到暂停态。 */
    fun onServiceDestroyed() {
        if (isInitialized() && _state.value.status == Status.RUNNING) {
            loopJob?.cancel()
            loopJob = null
            activeKey = null
            val cur = _state.value
            _state.value = cur.copy(
                status = Status.PAUSED,
                activeDocId = null,
                items = cur.items.map {
                    if (it.state == ItemState.RUNNING) {
                        it.copy(state = ItemState.PENDING, progress = 0)
                    } else {
                        it
                    }
                }
            )
        }
    }

    private suspend fun runQueue(session: Int) {
        var success = 0
        var failed = 0
        val failedThisRun = HashSet<String>()
        val skipped = HashSet<String>()
        try {
            while (currentCoroutineContext().isActive) {
                val current = _state.value
                if (current.sessionId != session || current.status != Status.RUNNING) {
                    return
                }
                val next = current.items.firstOrNull { item ->
                    (item.state == ItemState.PENDING || item.state == ItemState.FAILED) &&
                        item.docId !in failedThisRun &&
                        item.key !in skipped &&
                        (item.visibility == MediaVisibility.Public || PrivacyLock.privateVisibility)
                } ?: break

                if (WaveformActiveKeys.contains(next.key)) {
                    skipped.add(next.key)
                    continue
                }
                if (isAlreadyDone(next)) {
                    success++
                    markItemDoneInState(next.docId)
                    continue
                }

                activeKey = next.key
                updateItem(next.docId) { it.copy(state = ItemState.RUNNING, progress = 0, error = null) }
                _state.value = _state.value.copy(activeDocId = next.docId)
                updateOngoingNotification(force = true)

                val result = repository.captureLocalNow(next.key, next.uri, next.durationMs) { progress ->
                    val pct = (progress.recordedCount * 100 / VolumeWaveformData.BUCKET_COUNT)
                        .coerceIn(0, 100)
                    scope.launch {
                        if (_state.value.status == Status.RUNNING) {
                            updateItem(next.docId) { if (it.state == ItemState.RUNNING) it.copy(progress = pct) else it }
                            updateOngoingNotification(force = false)
                        }
                    }
                }
                activeKey = null

                if (!currentCoroutineContext().isActive) {
                    break
                }
                if (result != null) {
                    success++
                    withContext(Dispatchers.IO) {
                        saveRecord(next, WaveformRecordState.DONE, null, result.durationMs)
                    }
                    markItemDoneInState(next.docId)
                } else {
                    failed++
                    failedThisRun.add(next.docId)
                    val error = appContext.getString(R.string.waveform_parse_failed_unknown)
                    withContext(Dispatchers.IO) {
                        saveRecord(next, WaveformRecordState.FAILED, error)
                    }
                    updateItem(next.docId) {
                        it.copy(state = ItemState.FAILED, error = error, progress = 0)
                    }
                    _state.value = _state.value.copy(activeDocId = null)
                }
                updateOngoingNotification(force = true)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } finally {
            activeKey = null
        }
        if (currentCoroutineContext().isActive && _state.value.sessionId == session &&
            _state.value.status == Status.RUNNING
        ) {
            finishRun(success, failed)
        }
    }

    private suspend fun isAlreadyDone(item: Item): Boolean {
        val records = withContext(Dispatchers.IO) {
            LocalMediaLoader.getMediaDatabase(appContext)
                .loadWaveformRecords(listOf(item.visibility))
        }
        val rec = records.firstOrNull { it.docId == item.docId }
        return rec != null &&
            rec.waveformKey == item.key &&
            rec.state == WaveformRecordState.DONE &&
            WaveformLocalFiles.exists(appContext, item.key)
    }

    private fun markItemDoneInState(docId: String) {
        val cur = _state.value
        _state.value = cur.copy(
            completed = (cur.completed + 1).coerceAtMost(cur.total),
            items = cur.items.filterNot { it.docId == docId },
            activeDocId = if (cur.activeDocId == docId) null else cur.activeDocId
        )
        updateOngoingNotification(force = true)
    }

    private fun updateItem(docId: String, transform: (Item) -> Item) {
        val cur = _state.value
        _state.value = cur.copy(
            items = cur.items.map { if (it.docId == docId) transform(it) else it }
        )
    }

    private suspend fun saveRecord(
        item: Item,
        state: WaveformRecordState,
        error: String?,
        durationMs: Long = item.durationMs
    ) {
        val record = WaveformRecord(
            docId = item.docId,
            uri = item.uri,
            waveformKey = item.key,
            durationMs = durationMs,
            visibility = item.visibility,
            state = state,
            error = error,
            updatedAt = System.currentTimeMillis()
        )
        LocalMediaLoader.getMediaDatabase(appContext).upsertWaveformRecord(record)
    }

    private fun finishRun(success: Int, failed: Int) {
        scope.launch {
            val inv = scanInventory()
            val cur = _state.value
            if (cur.status != Status.RUNNING) {
                return@launch
            }
            _state.value = cur.copy(
                status = Status.COMPLETED,
                total = inv.total,
                completed = inv.completed,
                items = inv.items,
                activeDocId = null,
                error = null,
                lastRunSuccess = success,
                lastRunFailed = failed
            )
            stopService()
            WaveformParseNotifier.cancelOngoing(appContext)
            WaveformParseNotifier.postComplete(appContext, success, failed)
        }
    }

    private data class Inventory(
        val total: Int,
        val completed: Int,
        val items: List<Item>
    )

    private suspend fun scanInventory(): Inventory {
        val visibilities = allowedVisibilities()
        return withContext(Dispatchers.IO) {
        val db = LocalMediaLoader.getMediaDatabase(appContext)
        val videos = db.loadLocalVideoRecords(visibilities)
        val records = db.loadWaveformRecords(visibilities).associateBy { it.docId }
        val staleDocIds = ArrayList<String>()
        val items = ArrayList<Item>()
        val seen = HashSet<String>()
        var completed = 0
        for (video in videos) {
            if (!seen.add(video.docId)) {
                continue
            }
            val key = WaveformKey.local(video.uri, video.size, video.lastModified)
            val record = records[video.docId]
            val keyMatches = record != null && record.waveformKey == key
            val doneWithFile = record != null && keyMatches &&
                record.state == WaveformRecordState.DONE &&
                WaveformLocalFiles.exists(appContext, key)
            if (doneWithFile) {
                completed++
                continue
            }
            if (record == null) {
                // 前台播放时已解析完成但记录缺失：直接认领磁盘上的 FULL 文件并补写记录
                val file = WaveformLocalFiles.file(appContext, key)
                if (file.isFile) {
                    val data = try {
                        WaveformCodec.decode(file.readBytes())
                    } catch (_: Throwable) {
                        null
                    }
                    if (data != null && data.isComplete && data.key == key) {
                        db.upsertWaveformRecord(
                            WaveformRecord(
                                docId = video.docId,
                                uri = video.uri,
                                waveformKey = key,
                                durationMs = if (data.durationMs > 0L) data.durationMs else video.durationMs,
                                visibility = video.visibility,
                                state = WaveformRecordState.DONE,
                                error = null,
                                updatedAt = System.currentTimeMillis()
                            )
                        )
                        completed++
                        continue
                    }
                }
            }
            if (record != null && (!keyMatches || record.state == WaveformRecordState.DONE)) {
                staleDocIds.add(video.docId)
            }
            val failed = record != null && keyMatches && record.state == WaveformRecordState.FAILED
            val failedError = if (record != null && failed) record.error else null
            items.add(
                Item(
                    docId = video.docId,
                    name = video.displayName,
                    uri = video.uri,
                    size = video.size,
                    lastModified = video.lastModified,
                    key = key,
                    durationMs = video.durationMs,
                    visibility = video.visibility,
                    state = if (failed) ItemState.FAILED else ItemState.PENDING,
                    error = failedError
                )
            )
        }
        records.keys.filter { it !in seen }.forEach { staleDocIds.add(it) }
        if (staleDocIds.isNotEmpty()) {
            db.deleteWaveformForDocIds(staleDocIds)
        }
        items.sortWith(
            compareBy<Item> { it.durationMs <= 0L }
                .thenBy { it.durationMs }
                .thenBy { it.name }
        )
        Inventory(
            total = seen.size,
            completed = completed,
            items = items
        )
        }
    }

    private fun updateOngoingNotification(force: Boolean) {
        if (!isInitialized() || _state.value.status != Status.RUNNING) {
            return
        }
        val now = System.currentTimeMillis()
        if (!force && now - lastNotifyAt < NOTIFY_INTERVAL_MS) {
            return
        }
        lastNotifyAt = now
        WaveformParseNotifier.updateProgress(appContext, _state.value)
    }

    private fun startService(): Boolean {
        return try {
            val intent = Intent(appContext, WaveformParseService::class.java)
                .setAction(WaveformParseService.ACTION_START)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                appContext.startForegroundService(intent)
            } else {
                appContext.startService(intent)
            }
            true
        } catch (_: Throwable) {
            false
        }
    }

    private fun stopService() {
        try {
            appContext.stopService(Intent(appContext, WaveformParseService::class.java))
        } catch (_: Throwable) {
        }
    }

    private const val NOTIFY_INTERVAL_MS = 500L
}
