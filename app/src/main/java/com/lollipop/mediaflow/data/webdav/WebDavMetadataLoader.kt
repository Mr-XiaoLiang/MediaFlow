package com.lollipop.mediaflow.data.webdav

import android.content.Context
import android.media.MediaMetadataRetriever
import androidx.collection.LruCache
import com.lollipop.mediaflow.data.MediaMetadata
import com.lollipop.mediaflow.tools.LLog.Companion.registerLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

/**
 * 远程视频元数据加载器（时长 / 宽高）。
 *
 * 读取顺序（命中即止）：
 * 1. 目录列举携带的时长属性（[WebDavMedia.durationHint]）；
 * 2. 持久缓存（[WebDavMetadataCache]，键 `path / size / lastModified`）；
 * 3. 一次 Range 请求（[MediaMetadataRetriever.setDataSource] 带鉴权头）。
 *
 * 并发：
 * - 同一媒体的多次请求合并为一个任务（[taskCache]）；
 * - 只对**视频**触发；图片直接回调 null，不产生网络请求。
 *
 * 线程：加载在 IO，回调在主线程（与 `data/local/MetadataLoader.kt` 同一范式）。
 */
object WebDavMetadataLoader {

    private val log by lazy { registerLog() }

    private const val MEMORY_CACHE_SIZE = 200

    private val taskCache = object : LruCache<String, Deferred<MediaMetadata?>>(MEMORY_CACHE_SIZE) {
        override fun entryRemoved(
            evicted: Boolean,
            key: String,
            oldValue: Deferred<MediaMetadata?>,
            newValue: Deferred<MediaMetadata?>?
        ) {
            if (evicted) {
                oldValue.cancel()
            }
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    fun load(context: Context, media: WebDavMedia, callback: (MediaMetadata?) -> Unit) {
        if (media.mediaType != com.lollipop.mediaflow.data.local.MediaType.Video) {
            callback(null)
            return
        }
        media.cachedMetadata?.let {
            callback(it)
            return
        }
        val key = media.metadataKey
        val deferred = synchronized(taskCache) {
            taskCache[key] ?: scope.async(Dispatchers.IO) {
                resolve(context.applicationContext, media)
            }.also { taskCache.put(key, it) }
        }
        scope.launch {
            val metadata = try {
                deferred.await()
            } catch (_: CancellationException) {
                return@launch
            } catch (e: Throwable) {
                log.e("load remote metadata failed: ${media.path}", e)
                null
            }
            if (metadata != null) {
                media.cachedMetadata = metadata
            }
            callback(metadata)
        }
    }

    /** IO 线程：属性 → 缓存 → Range。 */
    private fun resolve(context: Context, media: WebDavMedia): MediaMetadata? {
        media.durationHint?.let { hint ->
            if (hint > 0) {
                return MediaMetadata.fromVideo(
                    docId = media.mediaId,
                    width = 0,
                    height = 0,
                    duration = hint,
                    lastModified = media.lastModified
                )
            }
        }
        val cache = WebDavMetadataCache.get(context)
        cache.get(media.metadataKey)?.let { return it }
        val fetched = fetch(media)
        if (fetched != null) {
            cache.put(media.metadataKey, fetched)
        }
        return fetched
    }

    /** 一次 Range 请求：只读取容器元数据所需的区间。 */
    private fun fetch(media: WebDavMedia): MediaMetadata? {
        val retriever = MediaMetadataRetriever()
        return try {
            if (media.headers.isEmpty()) {
                retriever.setDataSource(media.url)
            } else {
                retriever.setDataSource(media.url, media.headers)
            }
            val duration = retriever.extractMetadata(METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val width = retriever.extractMetadata(METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val height = retriever.extractMetadata(METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            if (duration <= 0 && width <= 0 && height <= 0) {
                null
            } else {
                MediaMetadata.fromVideo(
                    docId = media.mediaId,
                    width = width,
                    height = height,
                    duration = duration,
                    lastModified = media.lastModified
                )
            }
        } catch (e: Throwable) {
            log.e("fetch remote metadata failed: ${media.path}", e)
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private const val METADATA_KEY_DURATION = MediaMetadataRetriever.METADATA_KEY_DURATION
    private const val METADATA_KEY_VIDEO_WIDTH = MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH
    private const val METADATA_KEY_VIDEO_HEIGHT = MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT
}
