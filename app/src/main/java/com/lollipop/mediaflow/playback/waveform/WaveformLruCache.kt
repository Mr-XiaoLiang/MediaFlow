package com.lollipop.mediaflow.playback.waveform

/**
 * 音量曲线内存 LRU 缓存，本地与在线共享同一容量上限。
 *
 * 淘汰最久未访问条目；内存淘汰不删除磁盘文件，磁盘侧另有独立且同样为 500 条的 LRU。
 */
class WaveformLruCache(private val maxEntries: Int = DEFAULT_MAX_ENTRIES) {

    private val map = object : LinkedHashMap<String, VolumeWaveformData>(
        maxEntries.coerceAtLeast(1),
        0.75F,
        true
    ) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<String, VolumeWaveformData>?
        ): Boolean {
            return size > maxEntries
        }
    }

    @Synchronized
    fun get(key: String): VolumeWaveformData? {
        return map[key]
    }

    @Synchronized
    fun put(data: VolumeWaveformData) {
        map[data.key] = data
    }

    @Synchronized
    fun remove(key: String) {
        map.remove(key)
    }

    @Synchronized
    fun clear() {
        map.clear()
    }

    @Synchronized
    fun size(): Int = map.size

    companion object {
        /** 本地与在线共享的缓存上限。 */
        const val DEFAULT_MAX_ENTRIES = 500
    }
}
