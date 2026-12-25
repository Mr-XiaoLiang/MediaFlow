package com.lollipop.mediaflow.playback.waveform

import java.nio.ByteBuffer
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * 音量曲线纯算法集合（不依赖 Android 框架，供 JVM 单测直接覆盖）。
 *
 * 分桶策略：桶内按约 10~20ms 子窗计算 RMS，桶值取子窗 RMS 的最大值。
 * 这样既能保留「长时间安静 + 一声短促尖叫」中的尖峰，又能过滤单样本爆音，
 * 与「贴底 = 可跳过」的交互语义一致。
 */
object WaveformRms {

    /** 固定刻度下界与绝对静音阈值（dBFS）。 */
    const val REFERENCE_MIN_DB = -50F

    /** 固定刻度上界（dBFS）。 */
    const val REFERENCE_MAX_DB = -6F

    /** 触发温和自适应的整条视频峰值阈值（dBFS）。 */
    const val ADAPTIVE_PEAK_THRESHOLD_DB = -35F

    /** 自适应参考上限的最大下调幅度（dB）。 */
    const val ADAPTIVE_MAX_DROP_DB = 12F

    /**
     * 计算一段 PCM 的 RMS，并消费 [pcm] 的剩余字节。
     *
     * 多声道按帧取各声道平均后下混为单声道；按小端序读取，与 Android 的 PCM 输出一致。
     */
    fun rms(
        pcm: ByteBuffer,
        encoding: WaveformPcmEncoding,
        channelCount: Int
    ): Float {
        val channels = channelCount.coerceAtLeast(1)
        val bytesPerSample = when (encoding) {
            WaveformPcmEncoding.PCM_16BIT -> 2
            WaveformPcmEncoding.PCM_FLOAT -> 4
        }
        val frameBytes = channels * bytesPerSample
        val frames = pcm.remaining() / frameBytes
        if (frames <= 0) {
            pcm.position(pcm.limit())
            return 0F
        }
        var sumSquares = 0F
        repeat(frames) {
            var mono = 0F
            repeat(channels) {
                mono += when (encoding) {
                    WaveformPcmEncoding.PCM_16BIT -> readInt16Le(pcm)
                    WaveformPcmEncoding.PCM_FLOAT -> readFloat32Le(pcm)
                }
            }
            mono /= channels
            sumSquares += mono * mono
        }
        pcm.position(pcm.limit())
        return sqrt(sumSquares / frames)
    }

    /** 线性 RMS 转 dBFS；零值返回负无穷。 */
    fun dbfs(rms: Float): Float {
        return if (rms <= 0F) {
            Float.NEGATIVE_INFINITY
        } else {
            (20.0 * log10(rms.toDouble())).toFloat()
        }
    }

    /**
     * 整条视频峰值显著偏低时，温和下调参考上限，避免全程轻声视频贴底。
     *
     * 下调幅度不超过 [ADAPTIVE_MAX_DROP_DB]，绝对静音阈值不变。
     */
    fun adaptiveReferenceMax(peakDb: Float): Float {
        if (peakDb >= ADAPTIVE_PEAK_THRESHOLD_DB) {
            return REFERENCE_MAX_DB
        }
        return (peakDb + 6F).coerceIn(
            REFERENCE_MAX_DB - ADAPTIVE_MAX_DROP_DB,
            REFERENCE_MAX_DB
        )
    }

    /**
     * 将 dBFS 映射到 `0..[VolumeWaveformData.MAX_VOLUME]`。
     *
     * 低于 [REFERENCE_MIN_DB] 归零（贴底），高于 [referenceMaxDb] 夹到上限；
     * 不使用单条视频内部最大值归一化，以保持跨视频的响度可比性。
     */
    fun mapDbfsToByte(
        db: Float,
        referenceMaxDb: Float = REFERENCE_MAX_DB
    ): Int {
        if (db.isNaN() || db <= REFERENCE_MIN_DB) {
            return 0
        }
        val span = (referenceMaxDb - REFERENCE_MIN_DB).coerceAtLeast(1F)
        val normalized = ((db - REFERENCE_MIN_DB) / span).coerceIn(0F, 1F)
        return (normalized * VolumeWaveformData.MAX_VOLUME).roundToInt()
            .coerceIn(0, VolumeWaveformData.MAX_VOLUME)
    }

    /** 按媒体时间戳映射到桶下标，不按 PCM 帧序号等分。 */
    fun bucketIndex(presentationTimeUs: Long, durationUs: Long): Int {
        if (durationUs <= 0L) {
            return 0
        }
        return (presentationTimeUs * VolumeWaveformData.BUCKET_COUNT / durationUs)
            .toInt()
            .coerceIn(0, VolumeWaveformData.BUCKET_COUNT - 1)
    }

    /**
     * 将子窗音量按「桶内最大值」合并进 [values]（原地写入）。
     *
     * 返回 true 表示该桶原先为「未采集」，供调用方统计新增覆盖数。
     */
    fun mergeBucketMax(values: ByteArray, index: Int, volume: Int): Boolean {
        val safeIndex = index.coerceIn(0, values.lastIndex)
        val clamped = volume.coerceIn(0, VolumeWaveformData.MAX_VOLUME)
        val current = values[safeIndex].toInt() and 0xFF
        val wasUnknown = current == VolumeWaveformData.UNKNOWN_VALUE
        val next = if (wasUnknown) clamped else maxOf(current, clamped)
        values[safeIndex] = next.toByte()
        return wasUnknown
    }

    /**
     * 将 256 桶重采样到 [targetCount] 点，返回无符号音量；`-1` 表示「未采集」。
     *
     * - 降采样：取区间内已知值的最大值，保留孤立尖峰；
     * - 升采样：在两侧均已知时线性插值；任一相邻点为「未采集」则保持断开，不填假音量。
     */
    fun resample(values: ByteArray, targetCount: Int): IntArray {
        val size = values.size
        val target = targetCount.coerceAtLeast(1)
        val result = IntArray(target) { -1 }
        if (size == 0) {
            return result
        }
        if (target <= size) {
            for (index in 0 until target) {
                val start = (index.toLong() * size / target).toInt()
                val end = ((index + 1L) * size / target).toInt().coerceAtMost(size)
                var max = -1
                for (source in start until end) {
                    val volume = values[source].toInt() and 0xFF
                    if (volume == VolumeWaveformData.UNKNOWN_VALUE) {
                        continue
                    }
                    if (volume > max) {
                        max = volume
                    }
                }
                result[index] = max
            }
            return result
        }
        val step = size.toDouble() / target
        for (index in 0 until target) {
            val position = (index + 0.5) * step - 0.5
            val left = floor(position).toInt().coerceIn(0, size - 1)
            val right = (left + 1).coerceIn(0, size - 1)
            val leftValue = values[left].toInt() and 0xFF
            val rightValue = values[right].toInt() and 0xFF
            if (leftValue == VolumeWaveformData.UNKNOWN_VALUE ||
                rightValue == VolumeWaveformData.UNKNOWN_VALUE
            ) {
                continue
            }
            val ratio = (position - left).coerceIn(0.0, 1.0)
            result[index] = (leftValue + (rightValue - leftValue) * ratio).roundToInt()
        }
        return result
    }

    /**
     * 合并离线抓取阶段性结果与随播放增量结果（逐桶取并集）。
     *
     * 一侧为「未采集」时取另一侧；两侧均有值时取较大者，保持「桶内短窗 RMS 最大值」语义，
     * 避免一段静音覆盖另一来源捕获到的尖叫。若 [capture] 已为 FULL，则直接以 FULL 为准。
     */
    fun merge(
        capture: VolumeWaveformData?,
        stream: VolumeWaveformData?
    ): VolumeWaveformData? {
        if (capture?.isComplete == true) {
            return capture
        }
        val primary = capture ?: stream ?: return null
        val values = ByteArray(VolumeWaveformData.BUCKET_COUNT) {
            VolumeWaveformData.UNKNOWN_VALUE.toByte()
        }
        var filled = 0
        for (index in values.indices) {
            val fromCapture = capture?.valueAt(index) ?: VolumeWaveformData.UNKNOWN_VALUE
            val fromStream = stream?.valueAt(index) ?: VolumeWaveformData.UNKNOWN_VALUE
            val volume = when {
                fromCapture == VolumeWaveformData.UNKNOWN_VALUE -> fromStream
                fromStream == VolumeWaveformData.UNKNOWN_VALUE -> fromCapture
                else -> maxOf(fromCapture, fromStream)
            }
            values[index] = volume.toByte()
            if (volume != VolumeWaveformData.UNKNOWN_VALUE) {
                filled++
            }
        }
        return primary.copy(values = values, recordedCount = filled, isComplete = false)
    }

    private fun readInt16Le(buffer: ByteBuffer): Float {
        val low = buffer.get().toInt() and 0xFF
        val high = buffer.get().toInt() and 0xFF
        return (low or (high shl 8)).toShort().toFloat() / 32768F
    }

    private fun readFloat32Le(buffer: ByteBuffer): Float {
        val b0 = buffer.get().toInt() and 0xFF
        val b1 = buffer.get().toInt() and 0xFF
        val b2 = buffer.get().toInt() and 0xFF
        val b3 = buffer.get().toInt() and 0xFF
        return Float.fromBits(b0 or (b1 shl 8) or (b2 shl 16) or (b3 shl 24))
    }
}
