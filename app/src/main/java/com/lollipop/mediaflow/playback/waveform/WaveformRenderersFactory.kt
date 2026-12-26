package com.lollipop.mediaflow.playback.waveform

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.NextRenderersFactory

/**
 * 在默认渲染器工厂的 [AudioSink] 上挂载音量采集处理器的工厂集合。
 *
 * Media3 1.11 不再提供 `DefaultRenderersFactory.setAudioProcessors`，
 * 需覆写 [DefaultRenderersFactory.buildAudioSink]，通过 [DefaultAudioSink.Builder.setAudioProcessors]
 * 注入。系统解码器与 FFmpeg 扩展解码器两条路径各有一个工厂，均保持原有解码器行为不变。
 */
@OptIn(UnstableApi::class)
private fun buildWaveformAudioSink(
    context: Context,
    enableFloatOutput: Boolean,
    enableAudioOutputPlaybackParameters: Boolean,
    processor: AudioProcessor
): AudioSink {
    return DefaultAudioSink.Builder(context)
        .setEnableFloatOutput(enableFloatOutput)
        .setEnableAudioOutputPlaybackParameters(enableAudioOutputPlaybackParameters)
        .setAudioProcessors(arrayOf(processor))
        .build()
}

/** 系统解码器路径的渲染器工厂。 */
@OptIn(UnstableApi::class)
class WaveformDefaultRenderersFactory(
    context: Context,
    private val processor: AudioProcessor
) : DefaultRenderersFactory(context) {

    override fun buildAudioSink(
        context: Context,
        enableFloatOutput: Boolean,
        enableAudioTrackPlaybackParams: Boolean
    ): AudioSink {
        return buildWaveformAudioSink(context, enableFloatOutput, enableAudioTrackPlaybackParams, processor)
    }
}

/** FFmpeg 扩展解码器路径的渲染器工厂。 */
@OptIn(UnstableApi::class)
class WaveformNextRenderersFactory(
    context: Context,
    private val processor: AudioProcessor
) : NextRenderersFactory(context) {

    override fun buildAudioSink(
        context: Context,
        enableFloatOutput: Boolean,
        enableAudioTrackPlaybackParams: Boolean
    ): AudioSink {
        return buildWaveformAudioSink(context, enableFloatOutput, enableAudioTrackPlaybackParams, processor)
    }
}
