package com.lollipop.mediaflow.data.local

/** 本地视频音量曲线的持久解析结果。未入表的本地视频视为待解析。 */
enum class WaveformRecordState {
    DONE,
    FAILED
}

/** 音量曲线记录（与本地视频 docId 一一对应）。 */
data class WaveformRecord(
    val docId: String,
    val uri: String,
    val waveformKey: String,
    val durationMs: Long,
    val visibility: MediaVisibility,
    val state: WaveformRecordState,
    val error: String?,
    val updatedAt: Long
)

/** 本地视频条目（后台解析队列的数据源，来自本地媒体缓存表与元数据表）。 */
data class LocalVideoRecord(
    val docId: String,
    val displayName: String,
    val uri: String,
    val size: Long,
    val lastModified: Long,
    val durationMs: Long,
    val visibility: MediaVisibility
)
