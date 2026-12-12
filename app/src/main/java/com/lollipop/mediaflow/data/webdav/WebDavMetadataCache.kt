package com.lollipop.mediaflow.data.webdav

import android.content.Context
import com.lollipop.mediaflow.data.MediaMetadata
import com.lollipop.mediaflow.tools.LLog.Companion.registerLog
import com.lollipop.mediaflow.tools.Tasks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File

/**
 * 远程视频元数据的**持久缓存**（与本地 `Media.db` 完全隔离）。
 *
 * 文件：`files/config/webdav_metadata.json`，结构 `{ "version": 1, "entries": { key: {...} } }`。
 * 键 = `path / size / lastModified`（文件变化即失效）。
 *
 * 设计：
 * - 上限 [MAX_ENTRIES] 条，按最近使用淘汰；
 * - 写入合并：1.5 秒内的多次写入只落盘一次；
 * - 读取 / 写入都在 IO（调用方在 IO 上使用本类）。
 */
class WebDavMetadataCache private constructor(private val file: File) {

    private val log by lazy { registerLog() }

    private val entries = object : LinkedHashMap<String, MediaMetadata>(64, 0.75F, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, MediaMetadata>?): Boolean {
            return size > MAX_ENTRIES
        }
    }

    private var loaded = false

    private var saveJob: Job? = null

    fun get(key: String): MediaMetadata? {
        synchronized(this) {
            loadIfNeeded()
            return entries[key]
        }
    }

    fun put(key: String, metadata: MediaMetadata) {
        synchronized(this) {
            loadIfNeeded()
            entries[key] = metadata
            scheduleSave()
        }
    }

    private fun loadIfNeeded() {
        if (loaded) {
            return
        }
        loaded = true
        try {
            if (!file.exists()) {
                return
            }
            val json = JSONObject(file.readText())
            val entryJson = json.optJSONObject(KEY_ENTRIES) ?: return
            entryJson.keys().forEach { key ->
                val item = entryJson.optJSONObject(key) ?: return@forEach
                entries[key] = MediaMetadata(
                    docId = item.optString("id"),
                    width = item.optInt("w"),
                    height = item.optInt("h"),
                    duration = item.optLong("d"),
                    rotation = item.optInt("r"),
                    lastModified = item.optLong("m")
                )
            }
        } catch (e: Throwable) {
            log.e("load metadata cache failed", e)
        }
    }

    private fun scheduleSave() {
        saveJob?.cancel()
        saveJob = Tasks.scope.launch(Dispatchers.IO) {
            delay(SAVE_DELAY_MS)
            saveNow()
        }
    }

    @Synchronized
    private fun saveNow() {
        try {
            val entryJson = JSONObject()
            entries.forEach { (key, metadata) ->
                entryJson.put(
                    key,
                    JSONObject().apply {
                        put("id", metadata.docId)
                        put("w", metadata.width)
                        put("h", metadata.height)
                        put("d", metadata.duration)
                        put("r", metadata.rotation)
                        put("m", metadata.lastModified)
                    }
                )
            }
            val json = JSONObject().apply {
                put(KEY_VERSION, FORMAT_VERSION)
                put(KEY_ENTRIES, entryJson)
            }
            file.parentFile?.mkdirs()
            file.writeText(json.toString())
        } catch (e: Throwable) {
            log.e("save metadata cache failed", e)
        }
    }

    companion object {

        private const val KEY_VERSION = "version"
        private const val KEY_ENTRIES = "entries"
        private const val FORMAT_VERSION = 1
        private const val MAX_ENTRIES = 500
        private const val SAVE_DELAY_MS = 1500L

        @Volatile
        private var instance: WebDavMetadataCache? = null

        fun get(context: Context): WebDavMetadataCache {
            return instance ?: synchronized(this) {
                instance ?: WebDavMetadataCache(
                    File(File(context.applicationContext.filesDir, "config"), "webdav_metadata.json")
                ).also { instance = it }
            }
        }
    }
}
