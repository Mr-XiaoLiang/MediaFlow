package com.lollipop.mediaflow.playback.waveform

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

/**
 * 本地视频离线音量抓取（[LocalWaveformExtractor] 的系统解码实现）。
 *
 * 为避免长视频全量解码占用解码器并拖慢播放，采用**按绝对时间栅格抽样解码**：
 * 采样间隔取 `min(500ms, 视频时长 / 256)`，窗口宽度取 `min(20ms, 采样间隔)`，
 * 仅将落在窗口内的压缩音频帧送入 [MediaCodec]，其余帧直接由 [MediaExtractor.advance] 跳过。
 * 长视频未覆盖的最大间隙为 `500ms - 20ms = 480ms`，持续 480ms 以上的声音必定被捕获；
 * 短视频（< 128 秒）自动缩短间隔，保证 256 个桶每桶至少有一个采样窗口。
 * 采样窗口按 `presentationTimeUs` 归入 256 桶，桶值取该桶内所有窗口的最大值，
 * 与随播放增量采集口径一致；两者在仓库层取并集。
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
        val fileDescriptor = context.contentResolver.openFileDescriptor(Uri.parse(uri), "r")
            ?: return@withContext null
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            fileDescriptor.use { pfd ->
                extractor.setDataSource(pfd.fileDescriptor)
                val audioTrack = (0 until extractor.trackCount).firstOrNull { index ->
                    extractor.getTrackFormat(index)
                        .getString(MediaFormat.KEY_MIME)
                        ?.startsWith("audio/") == true
                } ?: return@withContext silentFullResult(key, uri, durationMs)

                val format = extractor.getTrackFormat(audioTrack)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: return@withContext null
                val timelineUs = if (durationMs > 0L) {
                    durationMs * 1000L
                } else {
                    format.getLong(MediaFormat.KEY_DURATION)
                }
                if (timelineUs <= 0L) {
                    return@withContext null
                }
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
                    durationMs = durationMs,
                    onProgress = onProgress
                )
            }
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
        // 长视频固定 500ms 间隔；短视频自动缩短为「时长 / 256」，保证每桶至少采到一个窗口
        val sampleIntervalUs = WaveformRms.adaptiveSampleIntervalUs(
            durationUs = timelineUs,
            maxIntervalUs = SAMPLE_INTERVAL_US
        )
        val sampleWindowUs = SAMPLE_WINDOW_US.coerceAtMost(sampleIntervalUs)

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
                } else if (!WaveformRms.inSampleWindow(
                        extractor.sampleTime,
                        sampleIntervalUs,
                        sampleWindowUs
                    )
                ) {
                    // 非采样窗口的压缩帧直接跳过，不占用解码器
                    hasMoreSamples = extractor.advance()
                } else {
                    val inputIndex = decoder.dequeueInputBuffer(DEQUEUE_TIMEOUT_US)
                    if (inputIndex >= 0) {
                        val inputBuffer = decoder.getInputBuffer(inputIndex) ?: return null
                        inputBuffer.clear()
                        val pts = extractor.sampleTime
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
                            val bucket = WaveformRms.bucketIndex(
                                bufferInfo.presentationTimeUs,
                                timelineUs
                            )
                            val db = WaveformRms.dbfs(
                                WaveformRms.rms(outputBuffer, encoding, channelCount)
                            )
                            if (db > peakDb[bucket]) {
                                peakDb[bucket] = db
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
        /** 采样间隔（微秒）：每 500ms 采一个窗口，保证持续 480ms 以上的声音必定被捕获。 */
        const val SAMPLE_INTERVAL_US = 500_000L
        /** 采样窗口宽度（微秒）：20ms，覆盖一个 AAC 帧。 */
        const val SAMPLE_WINDOW_US = 20_000L
    }
}
