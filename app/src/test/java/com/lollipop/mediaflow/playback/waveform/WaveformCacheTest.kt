package com.lollipop.mediaflow.playback.waveform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

class WaveformCacheTest {

    @Test
    fun localKey_includesSizeAndModified() {
        val base = WaveformKey.local("content://media/1", 100L, 200L)
        assertEquals(base, WaveformKey.local("content://media/1", 100L, 200L))
        assertNotEquals(base, WaveformKey.local("content://media/1", 101L, 200L))
        assertNotEquals(base, WaveformKey.local("content://media/1", 100L, 201L))
        assertTrue(base.startsWith("local_"))
    }

    @Test
    fun remoteKey_isDerivedFromUriOnly() {
        val key = WaveformKey.remote("https://example.com/video.mp4")
        assertEquals(key, WaveformKey.remote("https://example.com/video.mp4"))
        assertNotEquals(key, WaveformKey.remote("https://example.com/other.mp4"))
        assertTrue(key.startsWith("remote_"))
    }

    @Test
    fun codec_roundTripsFullAndPartial() {
        val full = sampleData(key = "local_abc", isLocal = true, isComplete = true)
        val decodedFull = WaveformCodec.decode(WaveformCodec.encode(full))
        assertDataEquals(full, decodedFull)
        assertEquals(true, decodedFull?.isComplete)

        val partial = sampleData(key = "remote_def", uri = "https://example.com/v.mp4", isLocal = false, isComplete = false)
        val decodedPartial = WaveformCodec.decode(WaveformCodec.encode(partial))
        assertDataEquals(partial, decodedPartial)
        assertEquals(false, decodedPartial?.isComplete)
        assertEquals("https://example.com/v.mp4", decodedPartial?.uri)
    }

    @Test
    fun codec_rejectsCorruptedBytes() {
        assertNull(WaveformCodec.decode(byteArrayOf(1, 2, 3)))
        val valid = WaveformCodec.encode(sampleData())
        val truncated = valid.copyOf(valid.size - 10)
        assertNull(WaveformCodec.decode(truncated))
    }

    @Test
    fun lruCache_evictsLeastRecentlyUsedAtLimit() {
        val cache = WaveformLruCache(maxEntries = 3)
        cache.put(sampleData(key = "a"))
        cache.put(sampleData(key = "b"))
        cache.put(sampleData(key = "c"))
        cache.get("a") // 刷新 a 的访问顺序
        cache.put(sampleData(key = "d"))
        assertNull(cache.get("b"))
        assertEquals(3, cache.size())
        assertEquals("a", cache.get("a")?.key)
    }

    @Test
    fun diskStore_sharesEvictionAcrossLocalAndRemoteAndRecoversCorruption() {
        val dir = File(System.getProperty("java.io.tmpdir"), "waveform_cache_test_${Random.nextLong()}")
        try {
            val store = WaveformDiskStore(dir, maxEntries = 2)
            val local = sampleData(key = "local_1", isLocal = true)
            val remote = sampleData(key = "remote_1", uri = "https://example.com/1", isLocal = false)
            store.put(local)
            store.put(remote)
            assertDataEquals(local, store.get("local_1")) // 只刷新 local_1 的访问时间

            val newer = sampleData(key = "remote_2", uri = "https://example.com/2", isLocal = false)
            store.put(newer)
            assertNull(store.get("remote_1")) // 最久未访问的 remote_1 被淘汰
            assertDataEquals(local, store.get("local_1"))
            assertDataEquals(newer, store.get("remote_2"))

            File(dir, "remote_2.wavf").writeBytes(byteArrayOf(0, 1, 2))
            assertNull(store.get("remote_2"))
        } finally {
            dir.deleteRecursively()
        }
    }

    /** ByteArray 在 data class 中按引用比较，这里逐字段比对。 */
    private fun assertDataEquals(expected: VolumeWaveformData, actual: VolumeWaveformData?) {
        assertEquals(expected.key, actual?.key)
        assertEquals(expected.uri, actual?.uri)
        assertEquals(expected.isLocal, actual?.isLocal)
        assertEquals(expected.durationMs, actual?.durationMs)
        assertEquals(expected.bucketCount, actual?.bucketCount)
        assertEquals(expected.recordedCount, actual?.recordedCount)
        assertEquals(expected.isComplete, actual?.isComplete)
        org.junit.Assert.assertArrayEquals(expected.values, actual?.values)
    }

    private fun sampleData(
        key: String = "local_sample",
        uri: String = "content://media/sample",
        isLocal: Boolean = true,
        isComplete: Boolean = true
    ): VolumeWaveformData {
        val values = ByteArray(VolumeWaveformData.BUCKET_COUNT) { it.toByte() }
        return VolumeWaveformData(
            key = key,
            uri = uri,
            isLocal = isLocal,
            durationMs = 60_000L,
            values = values,
            recordedCount = values.size,
            isComplete = isComplete
        )
    }
}
