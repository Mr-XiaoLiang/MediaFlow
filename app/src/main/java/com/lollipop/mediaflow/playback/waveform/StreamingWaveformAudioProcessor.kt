package com.lollipop.mediaflow.playback.waveform

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessor.StreamMetadata
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicInteger

/**
 * 流式音量采集处理器（在线播放与本地抓取失败降级共用）。
 *
 * Media3 的 [AudioProcessor] 不提供媒体时间戳，因此以「重置以来累计 PCM 帧数」推算相对时间，
 * 再加由页面在起播 / seek 时写入的 [basePositionUs] 得到绝对媒体时间。
 * 页面在 seek 时须同步调用 [setBasePositionUs]，使跳播后的数据落入正确桶位。
 *
 * 开关关闭或未注册采集器时不计算 RMS，仅透传 PCM。
 */
@OptIn(UnstableApi::class)
class StreamingWaveformAudioProcessor : BaseAudioProcessor() {

    /** 由主线程写入、音频线程读取，必须保证可见性。 */
    @Volatile
    private var collector: WaveformCollector? = null

    /** 采集器代数：主线程切换采集器时自增，音频线程据此重置帧计数，避免跨线程写帧计数。 */
    private val collectorGeneration = AtomicInteger(0)

    /** 音频线程内部已消费的代数，仅音频线程访问。 */
    private var seenCollectorGeneration = -1

    /** 累计 PCM 帧数，仅音频线程读写。 */
    private var frameOffset = 0L

    /** 由主线程在起播 / seek 时写入、音频线程读取。 */
    @Volatile
    private var basePositionUs = 0L

    /** 注册采集器；传 null 进入 no-op。 */
    fun setCollector(collector: WaveformCollector?) {
        this.collector = collector
        collectorGeneration.incrementAndGet()
    }

    /** 设置当前播放器媒体位置的基准（微秒），在起播或 seek 时调用。 */
    fun setBasePositionUs(positionUs: Long) {
        basePositionUs = positionUs.coerceAtLeast(0L)
    }

    /**
     * 不支持的 PCM 编码返回 [AudioProcessor.AudioFormat.NOT_SET] 使处理器进入禁用态，
     * 绝不抛异常，避免影响音频渲染链路。
     *
     * 不覆写 `isActive()`：`BaseAudioProcessor` 以 `pendingOutputAudioFormat` 判定活跃状态，
     * 覆写为依赖运行时 collector 会破坏 `AudioProcessingPipeline.configure` 的时序。
     */
    override fun onConfigure(format: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (format.encoding != C.ENCODING_PCM_16BIT && format.encoding != C.ENCODING_PCM_FLOAT) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        frameOffset = 0L
        return format
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        // 采集器切换时在音频线程内部重置帧计数，避免主线程直接写音频线程状态
        val generation = collectorGeneration.get()
        if (generation != seenCollectorGeneration) {
            seenCollectorGeneration = generation
            frameOffset = 0L
        }
        val size = inputBuffer.remaining()
        val format = inputAudioFormat
        val target = collector
        if (target != null && size > 0 && format != AudioProcessor.AudioFormat.NOT_SET) {
            val bytesPerFrame = format.bytesPerFrame.coerceAtLeast(1)
            val frames = size / bytesPerFrame
            if (frames > 0) {
                val sampleRate = format.sampleRate.coerceAtLeast(1)
                val presentationTimeUs = basePositionUs + frameOffset * 1_000_000L / sampleRate
                val durationUs = frames * 1_000_000L / sampleRate
                frameOffset += frames
                val encoding = when (format.encoding) {
                    C.ENCODING_PCM_FLOAT -> WaveformPcmEncoding.PCM_FLOAT
                    else -> WaveformPcmEncoding.PCM_16BIT
                }
                // 以 duplicate 只读视图交给采集器（消费视图不影响原缓冲区），
                // 避免每 20ms 分配一次 DirectByteBuffer 带来的内存与 GC 压力。
                val view = inputBuffer.duplicate()
                view.limit(view.position() + frames * bytesPerFrame)
                try {
                    target.collect(
                        pcm = view,
                        encoding = encoding,
                        sampleRateHz = sampleRate,
                        channelCount = format.channelCount,
                        presentationTimeUs = presentationTimeUs,
                        durationUs = durationUs
                    )
                } catch (_: Throwable) {
                    // 采集异常不得影响音频渲染链路
                    collector = null
                }
            }
        }
        // 仅在有数据时产生输出。空输入必须保持无输出：
        // BaseAudioProcessor.replaceOutputBuffer(0) 会 clear() 返回 limit=capacity 的陈旧缓冲，
        // 会被 AudioProcessingPipeline 当成有效 PCM 写入 AudioTrack，导致电流声与永不结束。
        if (size > 0) {
            replaceOutputBuffer(size).put(inputBuffer).flip()
        }
    }

    override fun onFlush(streamMetadata: StreamMetadata) {
        frameOffset = 0L
    }

    override fun onReset() {
        frameOffset = 0L
    }
}

/**
 * 将 [StreamingWaveformAudioProcessor] 的 PCM 块增量写入仓库的采集器。
 *
 * 同一块 PCM 按 [presentationTimeUs] 与 [durationUs] 展开到全部覆盖桶，
 * 桶值取子窗 RMS 的最大值；检测到时间戳倒退（seek 前残留帧）时忽略该块。
 * 按固定块数节流发布，避免每 20ms 触发一次 Compose 重组。
 */
class IncrementalWaveformCollector(
    private val repository: WaveformRepository,
    private val key: String,
    private val uri: String,
    private val isLocal: Boolean,
    private val durationMs: Long,
    initial: VolumeWaveformData? = null
) : WaveformCollector {

    private val lock = Any()
    private var values: ByteArray = initial?.values?.copyOf()
        ?: ByteArray(VolumeWaveformData.BUCKET_COUNT) {
            VolumeWaveformData.UNKNOWN_VALUE.toByte()
        }
    private var recordedCount: Int = initial?.recordedCount
        ?: values.count { (it.toInt() and 0xFF) != VolumeWaveformData.UNKNOWN_VALUE }

    @Volatile
    private var lastPresentationTimeUs = Long.MIN_VALUE
    private var pendingBlocks = 0

    override fun collect(
        pcm: ByteBuffer,
        encoding: WaveformPcmEncoding,
        sampleRateHz: Int,
        channelCount: Int,
        presentationTimeUs: Long,
        durationUs: Long
    ) {
        if (presentationTimeUs < lastPresentationTimeUs) {
            return
        }
        lastPresentationTimeUs = presentationTimeUs
        val timelineUs = durationMs * 1000L
        if (timelineUs <= 0L) {
            return
        }
        // RMS 计算在锁外完成，尽量缩短音频线程的临界区
        val db = WaveformRms.dbfs(WaveformRms.rms(pcm, encoding, channelCount))
        val volume = WaveformRms.mapDbfsToByte(db)
        val start = WaveformRms.bucketIndex(presentationTimeUs, timelineUs)
        val end = WaveformRms.bucketIndex(presentationTimeUs + durationUs, timelineUs)
        val toPublish: VolumeWaveformData?
        synchronized(lock) {
            for (index in start..end) {
                if (WaveformRms.mergeBucketMax(values, index, volume)) {
                    recordedCount++
                }
            }
            pendingBlocks++
            if (pendingBlocks >= PUBLISH_BLOCK_COUNT) {
                pendingBlocks = 0
                toPublish = snapshotLocked()
            } else {
                toPublish = null
            }
        }
        toPublish?.let { repository.updateIncremental(it) }
    }

    /** 页面退出时调用，将剩余增量补写落盘。 */
    fun flush() {
        val snapshot = synchronized(lock) { snapshotLocked() }
        repository.scheduleDiskWrite(snapshot)
    }

    /** seek 后重置时间戳单调性基线，允许新位置的数据写入。 */
    fun onSeek() {
        lastPresentationTimeUs = Long.MIN_VALUE
    }

    private fun snapshotLocked(): VolumeWaveformData {
        return VolumeWaveformData(
            key = key,
            uri = uri,
            isLocal = isLocal,
            durationMs = durationMs,
            values = values.copyOf(),
            recordedCount = recordedCount,
            isComplete = false
        )
    }

    companion object {
        private const val PUBLISH_BLOCK_COUNT = 8
    }
}
