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
import java.nio.ByteBuffer

/**
 * 本地视频离线音量抓取（[LocalWaveformExtractor] 的系统解码实现）。
 *
 * 通过 [MediaExtractor] + [MediaCodec] 解码音频轨为 PCM，按约 20ms 子窗计算 RMS，
 * 再以「桶内子窗 RMS 最大值」写入 256 桶。时间轴以视频总时长为分母按
 * `presentationTimeUs / (durationMs * 1000)` 分桶，避免音频轨起止偏移造成横向漂移。
 *
 * 抓取过程中按固定间隔回调 [onProgress] 供曲线增量呈现；抓取结束后按整条峰值
 * 决定温和自适应参考上限，生成 FULL 结果。无音轨时返回全 0 的 FULL 结果。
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
                decodePcm(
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

    private suspend fun decodePcm(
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
        var inputDone = false
        var outputDone = false
        var lastPublishMs = 0L

        while (!outputDone && currentCoroutineContext().isActive) {
            if (!inputDone) {
                val inputIndex = decoder.dequeueInputBuffer(DEQUEUE_TIMEOUT_US)
                if (inputIndex >= 0) {
                    val inputBuffer = decoder.getInputBuffer(inputIndex) ?: return null
                    inputBuffer.clear()
                    val sampleSize = extractor.readSampleData(inputBuffer, 0)
                    if (sampleSize < 0) {
                        decoder.queueInputBuffer(
                            inputIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                        )
                        inputDone = true
                    } else {
                        decoder.queueInputBuffer(inputIndex, 0, sampleSize, extractor.sampleTime, 0)
                        extractor.advance()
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
                            consumeBlock(
                                buffer = outputBuffer,
                                info = bufferInfo,
                                encoding = encoding,
                                channelCount = channelCount,
                                sampleRateHz = sampleRateHz,
                                timelineUs = timelineUs,
                                peakDb = peakDb
                            )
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

    private fun consumeBlock(
        buffer: ByteBuffer,
        info: MediaCodec.BufferInfo,
        encoding: WaveformPcmEncoding,
        channelCount: Int,
        sampleRateHz: Int,
        timelineUs: Long,
        peakDb: FloatArray
    ) {
        buffer.position(info.offset)
        buffer.limit(info.offset + info.size)
        val rms = WaveformRms.rms(buffer, encoding, channelCount)
        val db = WaveformRms.dbfs(rms)
        val start = WaveformRms.bucketIndex(info.presentationTimeUs, timelineUs)
        val bytesPerSample = if (encoding == WaveformPcmEncoding.PCM_FLOAT) 4 else 2
        val frameBytes = bytesPerSample * channelCount.coerceAtLeast(1)
        val durationUs = (info.size / frameBytes.coerceAtLeast(1)) * 1_000_000L /
            sampleRateHz.coerceAtLeast(1)
        val end = WaveformRms.bucketIndex(
            info.presentationTimeUs + durationUs,
            timelineUs
        )
        for (index in start..end) {
            if (db > peakDb[index]) {
                peakDb[index] = db
            }
        }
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
        private const val DEQUEUE_TIMEOUT_US = 10_000L
        private const val PUBLISH_INTERVAL_MS = 50L
        private const val DEFAULT_SAMPLE_RATE_HZ = 48_000
    }
}
