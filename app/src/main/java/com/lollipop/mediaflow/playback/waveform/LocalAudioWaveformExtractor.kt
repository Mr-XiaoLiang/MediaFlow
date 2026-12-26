package com.lollipop.mediaflow.playback.waveform

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Process
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

/**
 * 本地视频离线音量抓取（[LocalWaveformExtractor] 的系统解码实现）。
 *
 * 为避免长视频全量解码占用解码器并拖慢播放，采用**采样时刻锚定最近帧**的抽样解码：
 * 采样间隔取 `min(500ms, 视频时长 / 256)`，每个采样时刻 `k × 间隔` 取「不早于该时刻的第一帧」
 * 送入 [MediaCodec]。每个锚点前先连续解码 [PRE_ROLL_US] 时长的预热帧，保证 HE-AAC 的 SBR、
 * MP3 位池等需要连续帧状态的编码器正确解码，避免孤立帧解出静音导致曲线贴底。
 * 其余压缩帧直接由 [MediaExtractor.advance] 跳过。
 * 不依赖固定窗口宽度，因此不会因帧间隔大于窗口而漏窗；长视频相邻采样时刻的最大间隙约
 * `间隔 + 单帧时长`（约 520ms），持续 520ms 以上的声音必定被捕获；
 * 短视频（< 128 秒）自动缩短间隔，保证 256 个桶每桶至少对应一个采样时刻，极短视频退化为全量解码。
 * 输出帧按 PCM 时长展开到其覆盖的桶（短视频一帧可能覆盖多个桶），
 * 桶值取该桶内所有采样的最大值，与随播放增量采集口径一致；两者在仓库层取并集。
 *
 * 抓取过程中按固定间隔回调 [onProgress] 供曲线增量呈现，结束后按整条峰值决定温和自适应上限。
 * 无音轨时返回全 0 的 FULL 结果。
 */
class LocalAudioWaveformExtractor(private val context: Context) : LocalWaveformExtractor {

    override suspend fun extract(
        key: String,
        uri: String,
        durationMs: Long,
        onProgress: (VolumeWaveformData) -> Unit
    ): VolumeWaveformData? = withContext(Dispatchers.IO) {
        // 降为后台优先级，避免离线抓取与播放争抢 CPU / 解码器调度
        val threadId = Process.myTid()
        val originalPriority = Process.getThreadPriority(threadId)
        Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
        try {
            val fileDescriptor = context.contentResolver.openFileDescriptor(Uri.parse(uri), "r")
                ?: return@withContext null
            val extractor = MediaExtractor()
            var codec: MediaCodec? = null
            try {
                fileDescriptor.use { pfd ->
                    extractor.setDataSource(pfd.fileDescriptor)
                    // 元数据时长可能缺失（后台队列场景）：回退到 MediaMetadataRetriever 读取
                    val baseDurationMs = if (durationMs > 0L) {
                        durationMs
                    } else {
                        readDurationMsFromRetriever(uri)
                    }
                    val audioTrack = (0 until extractor.trackCount).firstOrNull { index ->
                        extractor.getTrackFormat(index)
                            .getString(MediaFormat.KEY_MIME)
                            ?.startsWith("audio/") == true
                    } ?: return@withContext silentFullResult(key, uri, baseDurationMs)

                    val format = extractor.getTrackFormat(audioTrack)
                    val mime = format.getString(MediaFormat.KEY_MIME) ?: return@withContext null
                    val timelineUs = when {
                        baseDurationMs > 0L -> baseDurationMs * 1000L
                        format.containsKey(MediaFormat.KEY_DURATION) -> format.getLong(MediaFormat.KEY_DURATION)
                        else -> 0L
                    }
                    if (timelineUs <= 0L) {
                        return@withContext null
                    }
                    // 传入时长为 0（元数据缺失）时，用回退得到的时长写入产物，避免产物时长为 0
                    val resolvedDurationMs = if (baseDurationMs > 0L) baseDurationMs else timelineUs / 1000L
                    extractor.selectTrack(audioTrack)

                    val decoder = MediaCodec.createDecoderByType(mime)
                    codec = decoder
                    decoder.configure(format, null, null, 0)
                    decoder.start()
                    decodeSampled(
                        decoder = decoder,
                        extractor = extractor,
                        initialFormat = format,
                        timelineUs = timelineUs,
                        key = key,
                        uri = uri,
                        durationMs = resolvedDurationMs,
                        onProgress = onProgress
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Throwable) {
                null
            } finally {
                try {
                    codec?.release()
                } catch (_: Throwable) {
                    // 释放失败不影响已产出的曲线数据
                }
                try {
                    extractor.release()
                } catch (_: Throwable) {
                    // 释放失败不影响已产出的曲线数据
                }
            }
        } finally {
            Process.setThreadPriority(threadId, originalPriority)
        }
    }

    private suspend fun decodeSampled(
        decoder: MediaCodec,
        extractor: MediaExtractor,
        initialFormat: MediaFormat,
        timelineUs: Long,
        key: String,
        uri: String,
        durationMs: Long,
        onProgress: (VolumeWaveformData) -> Unit
    ): VolumeWaveformData? {
        val bufferInfo = MediaCodec.BufferInfo()
        val peakDb = FloatArray(VolumeWaveformData.BUCKET_COUNT) { Float.NEGATIVE_INFINITY }
        var encoding = encodingOf(initialFormat)
        var channelCount = initialFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT, 1)
        var sampleRateHz = initialFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE, DEFAULT_SAMPLE_RATE_HZ)
        var hasMoreSamples = true
        var eosQueued = false
        var outputDone = false
        var lastPublishMs = 0L
        // 长视频固定 500ms 间隔；短视频自动缩短为「时长 / 256」，保证每桶至少一个采样时刻
        val sampleIntervalUs = WaveformRms.adaptiveSampleIntervalUs(
            durationUs = timelineUs,
            maxIntervalUs = SAMPLE_INTERVAL_US
        )
        var nextSampleUs = 0L
        var inSampleWindow = false

        while (!outputDone && currentCoroutineContext().isActive) {
            if (!eosQueued) {
                if (!hasMoreSamples) {
                    val inputIndex = decoder.dequeueInputBuffer(DEQUEUE_TIMEOUT_US)
                    if (inputIndex >= 0) {
                        decoder.queueInputBuffer(
                            inputIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                        )
                        eosQueued = true
                    }
                } else {
                    val pts = extractor.sampleTime
                    if (!inSampleWindow && pts < nextSampleUs - PRE_ROLL_US) {
                        // 采样窗口之前的压缩帧直接跳过，不占用解码器
                        hasMoreSamples = extractor.advance()
                    } else {
                        val inputIndex = decoder.dequeueInputBuffer(DEQUEUE_TIMEOUT_US)
                        if (inputIndex >= 0) {
                            val inputBuffer = decoder.getInputBuffer(inputIndex) ?: return null
                            inputBuffer.clear()
                            if (pts >= nextSampleUs) {
                                // 到达锚点帧：推进到下一个采样时刻并结束当前采样窗口
                                nextSampleUs = (pts / sampleIntervalUs + 1L) * sampleIntervalUs
                                inSampleWindow = false
                            } else {
                                // 锚点之前的预热帧：保持解码器状态连续（HE-AAC 的 SBR / MP3 位池等）
                                inSampleWindow = true
                            }
                            val size = extractor.readSampleData(inputBuffer, 0)
                            hasMoreSamples = extractor.advance()
                            if (size > 0) {
                                decoder.queueInputBuffer(inputIndex, 0, size, pts, 0)
                            } else {
                                decoder.queueInputBuffer(
                                    inputIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                )
                                eosQueued = true
                            }
                        }
                    }
                }
            }

            when (val outputIndex = decoder.dequeueOutputBuffer(bufferInfo, DEQUEUE_TIMEOUT_US)) {
                MediaCodec.INFO_TRY_AGAIN_LATER -> {}
                MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    val changed = decoder.outputFormat
                    encoding = encodingOf(changed)
                    channelCount = changed.getInteger(MediaFormat.KEY_CHANNEL_COUNT, 1)
                    sampleRateHz = changed.getInteger(
                        MediaFormat.KEY_SAMPLE_RATE,
                        DEFAULT_SAMPLE_RATE_HZ
                    )
                }

                else -> {
                    if (outputIndex >= 0) {
                        val outputBuffer = decoder.getOutputBuffer(outputIndex)
                        if (outputBuffer != null &&
                            bufferInfo.size > 0 &&
                            bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0
                        ) {
                            outputBuffer.position(bufferInfo.offset)
                            outputBuffer.limit(bufferInfo.offset + bufferInfo.size)
                            val bytesPerSample = if (encoding == WaveformPcmEncoding.PCM_FLOAT) 4 else 2
                            val frameBytes = bytesPerSample * channelCount.coerceAtLeast(1)
                            val frameCount = bufferInfo.size / frameBytes.coerceAtLeast(1)
                            val durationUs = frameCount * 1_000_000L /
                                sampleRateHz.coerceAtLeast(1)
                            val startBucket = WaveformRms.bucketIndex(
                                bufferInfo.presentationTimeUs,
                                timelineUs
                            )
                            val endBucket = WaveformRms.bucketIndex(
                                bufferInfo.presentationTimeUs + durationUs,
                                timelineUs
                            )
                            val db = WaveformRms.dbfs(
                                WaveformRms.rms(outputBuffer, encoding, channelCount)
                            )
                            for (bucket in startBucket..endBucket) {
                                if (db > peakDb[bucket]) {
                                    peakDb[bucket] = db
                                }
                            }
                            val now = System.currentTimeMillis()
                            if (now - lastPublishMs >= PUBLISH_INTERVAL_MS) {
                                lastPublishMs = now
                                onProgress(buildData(key, uri, durationMs, peakDb, isComplete = false))
                            }
                        }
                        decoder.releaseOutputBuffer(outputIndex, false)
                        if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                            outputDone = true
                        }
                    }
                }
            }
        }
        if (!outputDone || !currentCoroutineContext().isActive) {
            return null
        }
        return buildData(key, uri, durationMs, peakDb, isComplete = true)
    }

    private fun buildData(
        key: String,
        uri: String,
        durationMs: Long,
        peakDb: FloatArray,
        isComplete: Boolean
    ): VolumeWaveformData {
        val referenceMax = if (isComplete) {
            WaveformRms.adaptiveReferenceMax(peakDb.maxOrNull() ?: Float.NEGATIVE_INFINITY)
        } else {
            WaveformRms.REFERENCE_MAX_DB
        }
        val values = ByteArray(VolumeWaveformData.BUCKET_COUNT) { index ->
            val db = peakDb[index]
            if (db.isInfinite() || db.isNaN()) {
                if (isComplete) 0 else VolumeWaveformData.UNKNOWN_VALUE.toByte()
            } else {
                WaveformRms.mapDbfsToByte(db, referenceMax).toByte()
            }
        }
        val filled = values.count { (it.toInt() and 0xFF) != VolumeWaveformData.UNKNOWN_VALUE }
        return VolumeWaveformData(
            key = key,
            uri = uri,
            isLocal = true,
            durationMs = durationMs,
            values = values,
            recordedCount = filled,
            isComplete = isComplete
        )
    }

    /** 用 MediaMetadataRetriever 读取视频时长（毫秒），失败返回 0。 */
    private fun readDurationMsFromRetriever(uri: String): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, Uri.parse(uri))
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.coerceAtLeast(0L)
                ?: 0L
        } catch (_: Throwable) {
            0L
        } finally {
            try {
                retriever.release()
            } catch (_: Throwable) {
            }
        }
    }

    private fun silentFullResult(
        key: String,
        uri: String,
        durationMs: Long
    ): VolumeWaveformData {
        return VolumeWaveformData(
            key = key,
            uri = uri,
            isLocal = true,
            durationMs = durationMs,
            values = ByteArray(VolumeWaveformData.BUCKET_COUNT),
            recordedCount = VolumeWaveformData.BUCKET_COUNT,
            isComplete = true
        )
    }

    private fun encodingOf(format: MediaFormat): WaveformPcmEncoding {
        return when (
            format.getInteger(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
        ) {
            AudioFormat.ENCODING_PCM_FLOAT -> WaveformPcmEncoding.PCM_FLOAT
            else -> WaveformPcmEncoding.PCM_16BIT
        }
    }

    companion object {
        private const val DEQUEUE_TIMEOUT_US = 1_000L
        private const val PUBLISH_INTERVAL_MS = 200L
        private const val DEFAULT_SAMPLE_RATE_HZ = 48_000
        /** 采样间隔（微秒）：每 500ms 锚定一帧，长视频保证持续约 520ms 以上的声音必被捕获。 */
        const val SAMPLE_INTERVAL_US = 500_000L
        /** 锚点前的连续预热时长（微秒），用于恢复 HE-AAC 的 SBR / MP3 位池等解码器状态。 */
        private const val PRE_ROLL_US = 90_000L
    }
}
