package com.lollipop.mediaflow.playback.waveform

import android.content.Context
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

/**
 * 本地离线音量抓取接口；实现由 T2 提供，失败返回 null，抓取过程中可分批回调 [onProgress]。
 */
fun interface LocalWaveformExtractor {

    suspend fun extract(
        key: String,
        uri: String,
        durationMs: Long,
        onProgress: (VolumeWaveformData) -> Unit
    ): VolumeWaveformData?
}

/**
 * 音量曲线仓库：内存 LRU → 磁盘存储 → 后台抓取，本地与在线共享 500 条 LRU 上限。
 *
 * 本地视频在解析期间播放已经开始，因此「离线抓取阶段性结果」与「随播放增量结果」并行写入，
 * 在仓库层按桶取并集（[WaveformRms.merge]）：抓取尚未覆盖的区间由播放增量补齐，
 * 播放尚未到达的区间由抓取阶段性结果覆盖。抓取完成（FULL）后停止增量记录并以 FULL 为权威数据。
 *
 * FULL 与 PARTIAL 均可落库；仅暴露当前活动媒体的 Compose 状态。
 */
class WaveformRepository(
    context: Context,
    private val extractor: LocalWaveformExtractor? = null,
    diskDirectory: File = File(context.applicationContext.filesDir, DISK_DIR_NAME)
) {

    private val memory = WaveformLruCache()
    private val disk = WaveformDiskStore(diskDirectory)
    private val inFlight = ConcurrentHashMap<String, CompletableDeferred<Unit>>()
    private val diskWriteCounts = HashMap<String, Int>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _waveform = mutableStateOf<VolumeWaveformData?>(null)
    val waveform: State<VolumeWaveformData?> = _waveform

    private var activeKey: String? = null
    private var captureData: VolumeWaveformData? = null
    private var streamData: VolumeWaveformData? = null

    /** 按内存 → 磁盘顺序取数，命中即刷新两级缓存并设为当前状态。 */
    suspend fun load(
        key: String,
        uri: String,
        isLocal: Boolean,
        durationMs: Long
    ): VolumeWaveformData? {
        if (activeKey != key) {
            captureData = null
            streamData = null
            synchronized(diskWriteCounts) { diskWriteCounts.clear() }
        }
        activeKey = key
        val cached = memory.get(key)
            ?: withContext(Dispatchers.IO) { disk.get(key) }?.also { memory.put(it) }
        val valid = cached?.takeIf {
            it.uri == uri &&
                it.isLocal == isLocal &&
                abs(it.durationMs - durationMs) <= DURATION_TOLERANCE_MS
        }
        if (cached != null && valid == null) {
            memory.remove(key)
            withContext(Dispatchers.IO) { disk.remove(key) }
        }
        captureData = valid?.takeIf { it.isLocal }
        streamData = valid?.takeIf { !it.isLocal }
        _waveform.value = valid
        return valid
    }

    /**
     * 启动本地全量抓取（同 key 去重）。
     *
     * 抓取阶段性结果经 [updateCapture] 与播放增量取并集；成功以 FULL 替换并写盘后回调
     * [onComplete]，调用方据此停止增量采集；失败回调 [onFailure]，保留已有并集继续补全。
     */
    suspend fun captureLocal(
        key: String,
        uri: String,
        durationMs: Long,
        onFailure: suspend () -> Unit = {},
        onComplete: suspend () -> Unit = {}
    ) {
        val extractor = this.extractor
        if (extractor == null) {
            onFailure()
            return
        }
        val gate = CompletableDeferred<Unit>()
        if (inFlight.putIfAbsent(key, gate) != null) {
            return
        }
        scope.launch(Dispatchers.IO) {
            // 全进程串行抓取：避免切页时多个解码任务同时与播放争抢系统解码器
            extractionSemaphore.withPermit {
                try {
                    val result = extractor.extract(key, uri, durationMs) { progress ->
                        updateCapture(progress.copy(isComplete = false))
                    }
                    if (isActive && result != null) {
                        withContext(Dispatchers.Main) {
                            finishCapture(result.copy(isComplete = true))
                        }
                        onComplete()
                    } else if (isActive) {
                        onFailure()
                    }
                } catch (_: Throwable) {
                    if (isActive) {
                        onFailure()
                    }
                } finally {
                    inFlight.remove(key, gate)
                    gate.complete(Unit)
                }
            }
        }
    }

    /**
     * 写入随播放增量采集的 PARTIAL 数据，与离线抓取阶段性结果取并集。
     *
     * 可在音频渲染线程调用：并集计算与状态更新投递到主线程，磁盘写入投递到 IO 线程。
     * FULL 已就位时忽略后续增量，防止权威数据被回退。
     */
    fun updateIncremental(data: VolumeWaveformData) {
        scope.launch {
            if (captureData?.isComplete == true) {
                return@launch
            }
            streamData = data
            publishMerged(writeDiskIfChanged = true)
        }
    }

    /** 在 IO 线程补写一次当前数据，供页面退出时调用。 */
    fun scheduleDiskWrite(data: VolumeWaveformData) {
        scope.launch(Dispatchers.IO) {
            if (memory.get(data.key)?.isComplete == true && !data.isComplete) {
                return@launch
            }
            disk.put(data)
        }
    }

    /** 清除当前活动状态并释放后台协程。 */
    fun release() {
        scope.cancel()
        inFlight.clear()
        memory.clear()
        activeKey = null
        captureData = null
        streamData = null
        _waveform.value = null
    }

    /** 接收离线抓取的阶段性与最终结果（主线程执行）。 */
    private fun updateCapture(data: VolumeWaveformData) {
        scope.launch {
            captureData = data
            if (data.isComplete) {
                streamData = null
                publish(data, writeDisk = true)
            } else {
                publishMerged(writeDiskIfChanged = false)
            }
        }
    }

    /** 抓取成功：合并播放期间已采到的峰值，以 FULL 落盘并停止增量。 */
    private fun finishCapture(data: VolumeWaveformData) {
        val full = WaveformRms.merge(data, streamData)
            ?.copy(isComplete = true)
            ?: data
        captureData = full
        streamData = null
        publish(full, writeDisk = true)
    }

    /** 计算并集并按需节流落盘（主线程执行）。 */
    private fun publishMerged(writeDiskIfChanged: Boolean) {
        val merged = WaveformRms.merge(captureData, streamData) ?: return
        var shouldWrite = false
        if (writeDiskIfChanged && !merged.isComplete) {
            val previous = synchronized(diskWriteCounts) { diskWriteCounts[merged.key] ?: 0 }
            if (merged.recordedCount - previous >= DISK_WRITE_BUCKET_STEP) {
                synchronized(diskWriteCounts) { diskWriteCounts[merged.key] = merged.recordedCount }
                shouldWrite = true
            }
        }
        publish(merged, writeDisk = shouldWrite)
    }

    private fun publish(data: VolumeWaveformData, writeDisk: Boolean) {
        val existing = memory.get(data.key)
        if (existing != null && existing.isComplete && !data.isComplete) {
            return
        }
        memory.put(data)
        if (data.key == activeKey) {
            _waveform.value = data
        }
        if (writeDisk) {
            scheduleDiskWrite(data)
        }
    }

    companion object {
        /** 离线抓取全局串行信号量，避免与播放争抢系统解码器。 */
        private val extractionSemaphore = Semaphore(1)
        private const val DISK_DIR_NAME = "waveform"
        private const val DURATION_TOLERANCE_MS = 1000L
        private const val DISK_WRITE_BUCKET_STEP = 32
    }
}
