package com.lollipop.mediaflow.playback.waveform

import java.nio.ByteBuffer

/** PCM 编码格式（与 Media3 的 C.ENCODING_PCM_* 对应，保持纯逻辑层无 Media3 依赖）。 */
enum class WaveformPcmEncoding {
    PCM_16BIT,
    PCM_FLOAT
}

/**
 * 流式音量采集回调。
 *
 * 本地降级与在线增量采集共用此接口；[collect] 可消费（读取位置前移）[pcm]，
 * 调用方负责在每次调用前重置缓冲区位置与字节序。
 *
 * 约束：[collect] 在播放器的音频线程上同步调用，**不得执行阻塞操作、磁盘 IO 或加锁等待**，
 * 只允许做轻量计算与投递异步任务，否则会拖慢音频渲染。
 */
interface WaveformCollector {

    fun collect(
        pcm: ByteBuffer,
        encoding: WaveformPcmEncoding,
        sampleRateHz: Int,
        channelCount: Int,
        presentationTimeUs: Long,
        durationUs: Long
    )
}
