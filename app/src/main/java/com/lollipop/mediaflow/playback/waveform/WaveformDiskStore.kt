package com.lollipop.mediaflow.playback.waveform

import java.io.File

/**
 * 音量曲线磁盘存储，本地与在线共享 [maxEntries] 条 LRU 上限。
 *
 * 文件名为 `<key>.wavf`（key 仅含十六进制字符，天然安全）；最近访问时间由文件修改时间承载，
 * 命中与写入均刷新，超出上限时按最久未访问顺序淘汰。写入采用临时文件原子替换。
 */
class WaveformDiskStore(
    private val directory: File,
    private val maxEntries: Int = WaveformLruCache.DEFAULT_MAX_ENTRIES
) {

    /** 单调递增访问时钟，避免同毫秒内多次访问在文件修改时间上并列导致淘汰顺序不确定。 */
    private var accessClock: Long

    init {
        directory.mkdirs()
        accessClock = directory.listFiles { file -> file.isFile && file.extension == EXTENSION }
            ?.maxOfOrNull { it.lastModified() }
            ?.coerceAtLeast(System.currentTimeMillis())
            ?: System.currentTimeMillis()
    }

    @Synchronized
    private fun touch(file: File) {
        file.setLastModified(++accessClock)
    }

    fun get(key: String): VolumeWaveformData? {
        val file = fileOf(key)
        if (!file.isFile) {
            return null
        }
        val data = WaveformCodec.decode(file.readBytes())
        if (data == null) {
            file.delete()
            return null
        }
        touch(file)
        return data
    }

    fun put(data: VolumeWaveformData) {
        val target = fileOf(data.key)
        val temp = File(directory, "${data.key}.tmp")
        try {
            temp.writeBytes(WaveformCodec.encode(data))
            if (!temp.renameTo(target)) {
                target.delete()
                temp.renameTo(target)
            }
            touch(target)
            evictIfNeeded()
        } finally {
            if (temp.exists()) {
                temp.delete()
            }
        }
    }

    fun touch(key: String) {
        fileOf(key).takeIf { it.isFile }?.let { touch(it) }
    }

    fun remove(key: String) {
        fileOf(key).delete()
    }

    fun clear() {
        directory.listFiles()?.forEach { it.delete() }
    }

    /** 文件数量超过上限时，按最久未访问顺序删除至上限；[maxEntries] 不为正表示不淘汰。 */
    private fun evictIfNeeded() {
        if (maxEntries <= 0) {
            return
        }
        val limit = maxEntries
        val files = directory.listFiles { file -> file.isFile && file.extension == EXTENSION }
            ?: return
        if (files.size <= limit) {
            return
        }
        files.sortedBy { it.lastModified() }
            .take(files.size - limit)
            .forEach { it.delete() }
    }

    private fun fileOf(key: String): File {
        return File(directory, "$key.$EXTENSION")
    }

    companion object {
        private const val EXTENSION = "wavf"
    }
}
