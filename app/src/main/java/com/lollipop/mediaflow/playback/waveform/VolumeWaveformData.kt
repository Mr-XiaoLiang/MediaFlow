package com.lollipop.mediaflow.playback.waveform

/**
 * 音量曲线数据契约。
 *
 * 存储与采集统一按 [BUCKET_COUNT] 个时间等分桶进行，UI 绘制时再重采样到当前宽度对应的
 * 200..500 点；因此桶下标不随屏幕宽度、横竖屏变化。
 *
 * [values] 中 `0..254` 表示归一化音量，`0xFF` 表示「未采集」；不设静音标记，
 * 绝对静音自然归零并贴底。[isComplete] 区分全量抓取（FULL）与增量采集（PARTIAL），
 * 两者均可落库，本地命中 PARTIAL 时优先重试全量解析。
 *
 * 注意：`ByteArray` 在 Kotlin 的 `data class` 中按引用比较，状态更新须构造新实例。
 */
data class VolumeWaveformData(
    /** 缓存唯一键。 */
    val key: String,
    /** 来源标记：本地文件 uri 或在线视频地址。 */
    val uri: String,
    /** 是否为本地来源。 */
    val isLocal: Boolean,
    /** 视频总时长（毫秒）。 */
    val durationMs: Long,
    /** 桶数，固定为 [BUCKET_COUNT]。 */
    val bucketCount: Int = BUCKET_COUNT,
    /** 长度等于 [bucketCount] 的音量数组。 */
    val values: ByteArray,
    /** 已覆盖桶数，用于完整性判断与写盘节流。 */
    val recordedCount: Int,
    /** true = 全量抓取；false = 增量采集。 */
    val isComplete: Boolean
) {

    init {
        require(bucketCount == BUCKET_COUNT) {
            "bucketCount must be $BUCKET_COUNT, but was $bucketCount"
        }
        require(values.size == bucketCount) {
            "values size must be $bucketCount, but was ${values.size}"
        }
        require(recordedCount in 0..bucketCount) {
            "recordedCount must be in 0..$bucketCount, but was $recordedCount"
        }
    }

    /** 读取指定桶的无符号音量；未采集时返回 [UNKNOWN_VALUE]。 */
    fun valueAt(index: Int): Int {
        return values[index].toInt() and 0xFF
    }

    /** 指定桶是否尚未采集。 */
    fun isUnknown(index: Int): Boolean {
        return valueAt(index) == UNKNOWN_VALUE
    }

    /** 实际已填充的桶数。 */
    fun filledCount(): Int {
        return values.count { (it.toInt() and 0xFF) != UNKNOWN_VALUE }
    }

    /**
     * 写入单个桶并返回新实例，保证 Compose 状态可观察到变化。
     *
     * 仅当桶值发生变化时返回新实例；原先为「未采集」时 [recordedCount] 加一。
     */
    fun withValue(index: Int, volume: Int): VolumeWaveformData {
        val clamped = volume.coerceIn(0, MAX_VOLUME)
        val current = valueAt(index)
        if (current == clamped) {
            return this
        }
        val next = values.copyOf()
        next[index] = clamped.toByte()
        return copy(
            values = next,
            recordedCount = recordedCount + if (current == UNKNOWN_VALUE) 1 else 0
        )
    }

    /** 以新的时长与完整度构造实例（数组内容不变）。 */
    fun withMeta(durationMs: Long, isComplete: Boolean): VolumeWaveformData {
        return copy(durationMs = durationMs, isComplete = isComplete)
    }

    companion object {

        /** 固定桶数：2 的幂，便于时间均分与下标计算。 */
        const val BUCKET_COUNT = 256

        /** 最大有效音量值，留出 0xFF 作为「未采集」哨兵。 */
        const val MAX_VOLUME = 0xFE

        /** 「未采集」哨兵值。 */
        const val UNKNOWN_VALUE = 0xFF

        /** 构造全为空（未采集）的初始数据。 */
        fun createEmpty(
            key: String,
            uri: String,
            isLocal: Boolean,
            durationMs: Long,
            isComplete: Boolean = false
        ): VolumeWaveformData {
            return VolumeWaveformData(
                key = key,
                uri = uri,
                isLocal = isLocal,
                durationMs = durationMs,
                values = ByteArray(BUCKET_COUNT) { UNKNOWN_VALUE.toByte() },
                recordedCount = 0,
                isComplete = isComplete
            )
        }
    }
}
