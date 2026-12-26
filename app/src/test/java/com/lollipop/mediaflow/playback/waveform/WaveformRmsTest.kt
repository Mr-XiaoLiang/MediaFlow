package com.lollipop.mediaflow.playback.waveform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

class WaveformRmsTest {

    @Test
    fun rms_readsLittleEndianPcm16AndDownmixesChannels() {
        val buffer = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
        buffer.putShort(1000)
        buffer.putShort(-1000)
        buffer.putShort(2000)
        buffer.putShort(-2000)
        buffer.flip()
        // 两帧下混后均为 0，RMS 为 0
        assertEquals(0F, WaveformRms.rms(buffer, WaveformPcmEncoding.PCM_16BIT, 2), 0.0001F)
        assertEquals(buffer.limit(), buffer.position())
    }

    @Test
    fun rms_readsFloat32Pcm() {
        val buffer = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
        buffer.putFloat(0.5F)
        buffer.putFloat(-0.5F)
        buffer.flip()
        assertEquals(0.5F, WaveformRms.rms(buffer, WaveformPcmEncoding.PCM_FLOAT, 1), 0.0001F)
    }

    @Test
    fun dbfsMapping_keepsSilenceAtBottomAndLoudAtTop() {
        assertEquals(0, WaveformRms.mapDbfsToByte(WaveformRms.dbfs(0F)))
        assertEquals(0, WaveformRms.mapDbfsToByte(-60F))
        assertEquals(0, WaveformRms.mapDbfsToByte(-50F))
        assertEquals(VolumeWaveformData.MAX_VOLUME, WaveformRms.mapDbfsToByte(-3F))
        val middle = WaveformRms.mapDbfsToByte(-28F)
        assertTrue(middle > 0 && middle < VolumeWaveformData.MAX_VOLUME)
    }

    @Test
    fun adaptiveReferenceMax_dropsAtMostTwelveDecibels() {
        assertEquals(WaveformRms.REFERENCE_MAX_DB, WaveformRms.adaptiveReferenceMax(-20F), 0.001F)
        assertEquals(-18F, WaveformRms.adaptiveReferenceMax(-40F), 0.001F)
        assertEquals(-18F, WaveformRms.adaptiveReferenceMax(-60F), 0.001F)
    }

    @Test
    fun bucketIndex_mapsByPresentationTimeNotFrameOrder() {
        val durationUs = 256_000_000L
        assertEquals(0, WaveformRms.bucketIndex(0L, durationUs))
        assertEquals(128, WaveformRms.bucketIndex(128_000_000L, durationUs))
        assertEquals(255, WaveformRms.bucketIndex(durationUs, durationUs))
        assertEquals(0, WaveformRms.bucketIndex(0L, 0L))
    }

    @Test
    fun mergeBucketMax_preservesScreamOverQuietTail() {
        val values = ByteArray(VolumeWaveformData.BUCKET_COUNT) {
            VolumeWaveformData.UNKNOWN_VALUE.toByte()
        }
        assertTrue(WaveformRms.mergeBucketMax(values, 10, 12))
        assertFalse(WaveformRms.mergeBucketMax(values, 10, 240))
        assertFalse(WaveformRms.mergeBucketMax(values, 10, 3))
        assertEquals(240, values[10].toInt() and 0xFF)
    }

    @Test
    fun resample_downsampleKeepsPeakAndUpsampleBreaksOnUnknown() {
        val values = ByteArray(VolumeWaveformData.BUCKET_COUNT) {
            VolumeWaveformData.UNKNOWN_VALUE.toByte()
        }
        for (index in 0..128) {
            values[index] = 10
        }
        values[1] = 250.toByte()
        values[100] = 180.toByte()
        values[128] = 100.toByte()
        values[129] = VolumeWaveformData.UNKNOWN_VALUE.toByte()

        val down = WaveformRms.resample(values, 200)
        assertEquals(200, down.size)
        assertEquals(250, down.take(3).maxOrNull())

        val up = WaveformRms.resample(values, 400)
        assertEquals(400, up.size)
        assertEquals(-1, up[201])
        assertTrue(up.take(100).all { it >= 0 })
    }

    @Test
    fun volumeData_withValueReturnsNewInstanceAndTracksRecordedCount() {
        val initial = VolumeWaveformData.createEmpty("k", "u", false, 1000L)
        assertEquals(0, initial.recordedCount)
        assertTrue(initial.isUnknown(7))

        val updated = initial.withValue(7, 123)
        assertEquals(0, initial.recordedCount)
        assertEquals(1, updated.recordedCount)
        assertEquals(123, updated.valueAt(7))
        assertEquals(123, (updated.values[7].toInt() and 0xFF))
        assertEquals(updated, updated.withValue(7, 123))
    }

    @Test
    fun inSampleWindow_usesAbsoluteGrid() {
        val interval = 500_000L
        val window = 20_000L
        assertTrue(WaveformRms.inSampleWindow(0L, interval, window))
        assertTrue(WaveformRms.inSampleWindow(19_999L, interval, window))
        assertFalse(WaveformRms.inSampleWindow(20_000L, interval, window))
        assertFalse(WaveformRms.inSampleWindow(499_999L, interval, window))
        assertTrue(WaveformRms.inSampleWindow(500_000L, interval, window))
        assertTrue(WaveformRms.inSampleWindow(1_000_005L, interval, window))
        assertFalse(WaveformRms.inSampleWindow(-1L, interval, window))
    }

    @Test
    fun adaptiveSampleInterval_shortensForShortVideos() {
        val maxInterval = 500_000L
        // 2 小时：保持 500ms
        assertEquals(maxInterval, WaveformRms.adaptiveSampleIntervalUs(7_200_000_000L, maxInterval))
        // 128 秒：恰好 500ms
        assertEquals(maxInterval, WaveformRms.adaptiveSampleIntervalUs(128_000_000L, maxInterval))
        // 60 秒：60s / 256
        assertEquals(60_000_000L / 256, WaveformRms.adaptiveSampleIntervalUs(60_000_000L, maxInterval))
        // 5 秒：5s / 256，窗口会自适应等于间隔
        assertEquals(5_000_000L / 256, WaveformRms.adaptiveSampleIntervalUs(5_000_000L, maxInterval))
        // 极短视频不越界为 0
        assertTrue(WaveformRms.adaptiveSampleIntervalUs(100L, maxInterval) >= 1L)
        assertEquals(maxInterval, WaveformRms.adaptiveSampleIntervalUs(0L, maxInterval))
    }

    @Test
    fun merge_unionsCaptureAndStreamAndKeepsPeak() {
        fun data(vararg entries: Pair<Int, Int>, isComplete: Boolean = false): VolumeWaveformData {
            val values = ByteArray(VolumeWaveformData.BUCKET_COUNT) {
                VolumeWaveformData.UNKNOWN_VALUE.toByte()
            }
            entries.forEach { (index, volume) -> values[index] = volume.toByte() }
            return VolumeWaveformData(
                key = "k",
                uri = "u",
                isLocal = true,
                durationMs = 1000L,
                values = values,
                recordedCount = entries.size,
                isComplete = isComplete
            )
        }

        val capture = data(0 to 30, 1 to 0, 2 to 200)
        val stream = data(0 to 0, 1 to 180, 3 to 90)

        val merged = WaveformRms.merge(capture, stream)
        assertEquals(4, merged?.recordedCount)
        assertEquals(false, merged?.isComplete)
        assertEquals(30, merged?.valueAt(0)) // 重叠区间取较大值，静音不覆盖尖叫
        assertEquals(180, merged?.valueAt(1)) // 抓取的 0 不覆盖播放采到的尖叫
        assertEquals(200, merged?.valueAt(2)) // 抓取超过播放进度的部分保留
        assertEquals(90, merged?.valueAt(3)) // 播放超过抓取进度的部分保留
        assertEquals(VolumeWaveformData.UNKNOWN_VALUE, merged?.valueAt(4))

        val full = data(0 to 10, isComplete = true)
        val authoritative = WaveformRms.merge(full, merged)
        assertEquals(true, authoritative?.isComplete)
        assertEquals(VolumeWaveformData.BUCKET_COUNT, authoritative?.recordedCount)
        assertEquals(30, authoritative?.valueAt(0)) // 保留播放期已采到的更高峰值
        assertEquals(180, authoritative?.valueAt(1))
    }

    @Test
    fun shortWindowMax_keepsScreamWhileFilteringSingleSampleClick() {
        // 模拟一个桶：多段安静子窗 + 1 秒尖叫；与单样本爆音对比
        val windowSize = 960 // 48kHz 下 20ms 子窗
        val quiet = (0.001 * 32767).roundToInt().toShort()
        val scream = (0.8 * 32767).roundToInt().toShort()
        val click = (32767).toShort()

        fun subWindow(fill: Short, clickAt: Int = -1): ShortArray {
            return ShortArray(windowSize) { index ->
                if (index == clickAt) click else fill
            }
        }
        val screamBlocks = List(50) { subWindow(quiet) } + List(50) { subWindow(scream) }
        val clickBlocks = List(99) { subWindow(quiet) } + listOf(subWindow(quiet, clickAt = 0))

        fun bucketMax(blocks: List<ShortArray>): Int {
            var peak = 0
            for (block in blocks) {
                val buffer = ByteBuffer.allocate(block.size * 2).order(ByteOrder.LITTLE_ENDIAN)
                block.forEach { buffer.putShort(it) }
                buffer.flip()
                val volume = WaveformRms.mapDbfsToByte(
                    WaveformRms.dbfs(WaveformRms.rms(buffer, WaveformPcmEncoding.PCM_16BIT, 1))
                )
                if (volume > peak) {
                    peak = volume
                }
            }
            return peak
        }

        val screamPeak = bucketMax(screamBlocks)
        val clickPeak = bucketMax(clickBlocks)
        assertEquals(VolumeWaveformData.MAX_VOLUME, screamPeak)
        assertTrue(clickPeak < screamPeak)
    }
}
