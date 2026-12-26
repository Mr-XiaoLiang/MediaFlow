package com.lollipop.mediaflow.playback.waveform

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

@OptIn(UnstableApi::class)
class StreamingWaveformAudioProcessorTest {

    private val format = AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_16BIT)

    @Test
    fun emptyInput_neverProducesStaleOutput() {
        val processor = StreamingWaveformAudioProcessor()
        assertEquals(format, processor.configure(format))
        processor.flush()

        // 先写入真实 PCM 并取走输出，使内部缓冲被使用过
        processor.queueInput(pcmBuffer(shortArrayOf(1000, -1000, 2000, -2000)))
        val output = processor.getOutput()
        assertTrue(output.hasRemaining())
        output.position(output.limit())

        // 流水线在无新输入时会以空缓冲调用 queueInput，此时必须没有输出
        processor.queueInput(AudioProcessor.EMPTY_BUFFER)
        assertFalse(processor.getOutput().hasRemaining())

        processor.queueEndOfStream()
        processor.queueInput(AudioProcessor.EMPTY_BUFFER)
        assertFalse(processor.getOutput().hasRemaining())
        assertTrue(processor.isEnded())
    }

    @Test
    fun queueInput_passesPcmThroughUnchanged() {
        val processor = StreamingWaveformAudioProcessor()
        processor.configure(format)
        processor.flush()
        val expected = shortArrayOf(32767, -32768, 123, -456, 789, -321, 42, 0)
        processor.queueInput(pcmBuffer(expected))
        val output = processor.getOutput()
        val actual = ShortArray(expected.size) { output.short }
        assertArrayEquals(expected, actual)
    }

    private fun pcmBuffer(samples: ShortArray): ByteBuffer {
        val buffer = ByteBuffer.allocateDirect(samples.size * 2).order(ByteOrder.nativeOrder())
        samples.forEach { buffer.putShort(it) }
        buffer.flip()
        return buffer
    }
}
