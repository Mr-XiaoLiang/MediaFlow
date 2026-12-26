package com.lollipop.mediaflow.playback.waveform

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets

/**
 * 音量曲线二进制编解码（纯逻辑，供 JVM 单测直接覆盖）。
 *
 * 格式（小端序）：magic(4) + version(4) + keyLen(4) + key + uriLen(4) + uri
 * + isLocal(1) + durationMs(8) + bucketCount(4) + recordedCount(4) + isComplete(1) + 256 bytes。
 */
object WaveformCodec {

    private const val MAGIC = 0x57415646 // "WAVF"
    /** 版本 2：本地抽样加入预热帧，旧版孤立帧解码结果作废并触发重算。 */
    private const val VERSION = 2

    fun encode(data: VolumeWaveformData): ByteArray {
        val keyBytes = data.key.toByteArray(StandardCharsets.UTF_8)
        val uriBytes = data.uri.toByteArray(StandardCharsets.UTF_8)
        val size = 4 + 4 + 4 + keyBytes.size + 4 + uriBytes.size + 1 + 8 + 4 + 4 + 1 + data.values.size
        val buffer = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN)
        buffer.putInt(MAGIC)
        buffer.putInt(VERSION)
        buffer.putInt(keyBytes.size)
        buffer.put(keyBytes)
        buffer.putInt(uriBytes.size)
        buffer.put(uriBytes)
        buffer.put(if (data.isLocal) 1 else 0)
        buffer.putLong(data.durationMs)
        buffer.putInt(data.bucketCount)
        buffer.putInt(data.recordedCount)
        buffer.put(if (data.isComplete) 1 else 0)
        buffer.put(data.values)
        return buffer.array()
    }

    /** 解析失败（魔数、版本、长度或桶数不符）返回 null。 */
    fun decode(bytes: ByteArray): VolumeWaveformData? {
        return runCatching {
            val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            if (buffer.getInt() != MAGIC || buffer.getInt() != VERSION) {
                return null
            }
            val key = readString(buffer)
            val uri = readString(buffer)
            val isLocal = buffer.get() != 0.toByte()
            val durationMs = buffer.getLong()
            val bucketCount = buffer.getInt()
            val recordedCount = buffer.getInt()
            val isComplete = buffer.get() != 0.toByte()
            if (bucketCount != VolumeWaveformData.BUCKET_COUNT) {
                return null
            }
            val values = ByteArray(bucketCount)
            if (buffer.remaining() < values.size) {
                return null
            }
            buffer.get(values)
            VolumeWaveformData(
                key = key,
                uri = uri,
                isLocal = isLocal,
                durationMs = durationMs,
                bucketCount = bucketCount,
                values = values,
                recordedCount = recordedCount,
                isComplete = isComplete
            )
        }.getOrNull()
    }

    private fun readString(buffer: ByteBuffer): String {
        val length = buffer.getInt()
        if (length < 0 || length > buffer.remaining()) {
            throw IllegalArgumentException("Invalid string length: $length")
        }
        val bytes = ByteArray(length)
        buffer.get(bytes)
        return String(bytes, StandardCharsets.UTF_8)
    }
}
