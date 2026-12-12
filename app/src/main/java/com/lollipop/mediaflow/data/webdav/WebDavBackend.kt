package com.lollipop.mediaflow.data.webdav

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.State
import com.lollipop.mediaflow.data.LMedia
import com.lollipop.mediaflow.data.common.MediaSort
import com.lollipop.mediaflow.data.local.MediaType
import com.lollipop.mediaflow.data.local.MediaVisibility
import com.lollipop.mediaflow.data.source.RemoteAuth
import com.lollipop.mediaflow.data.source.RemoteEntry
import com.lollipop.mediaflow.data.source.RemoteFolder
import com.lollipop.mediaflow.data.source.RemoteMediaBackend
import com.lollipop.mediaflow.data.source.RemoteSortState
import com.lollipop.mediaflow.data.source.RemoteSourceConfig
import com.lollipop.mediaflow.data.source.SourceId

/**
 * WebDAV 来源实例。
 *
 * 组装关系：
 * - [WebDavConfig] 提供地址 / 凭据 / 根目录；
 * - [WebDavClient] 负责网络；
 * - [WebDavFolderCache] 负责目录快照与并发去重；
 * - [RemoteSortState] 负责排序（与详情页、播放页共用同一份）。
 *
 * 排序变更由外部注入的 [onSortChanged] 落盘，因此排序不会重建实例、不会丢缓存。
 */
class WebDavBackend(
    override val config: RemoteSourceConfig,
    override val protocolNameRes: Int,
    initialSort: MediaSort,
    onSortChanged: (MediaSort) -> Unit
) : RemoteMediaBackend {

    private val davConfig = WebDavConfig.from(config.values)

    private val client = WebDavClient(davConfig)

    private val sortState = RemoteSortState(initialSort, onSortChanged)

    private val cache = WebDavFolderCache { path ->
        WebDavEntryFactory.create(
            config = davConfig,
            resources = client.list(path),
            folderPath = path
        )
    }

    override val sourceId: SourceId.Remote = config.sourceId

    override val visibility: MediaVisibility = config.visibility

    override val alias: String = config.alias

    override val sort: State<MediaSort> get() = sortState.sort

    override fun setSort(sort: MediaSort) {
        sortState.set(sort)
    }

    override val root: State<RemoteFolder> = cache.stateOf(davConfig.rootPath)

    override fun folder(path: String): State<RemoteFolder> {
        return cache.stateOf(path)
    }

    /** 快照本身就是唯一数据源，无需额外投影。 */
    override suspend fun fill(context: Context) {
        // 无操作：根目录快照由 [root] 直接暴露。
    }

    override suspend fun refresh(context: Context) {
        cache.load(davConfig.rootPath, force = true)
    }

    override suspend fun load(context: Context, path: String, force: Boolean) {
        cache.load(path, force)
    }

    override suspend fun ensureLoaded(context: Context, path: String) {
        cache.load(path, force = false)
    }

    override fun mediaOf(path: String, mediaType: MediaType): List<LMedia> {
        val folder = cache.stateOf(path).value
        val sort = sortState.sort.value
        val result = ArrayList<LMedia>()
        for (entry in folder.entries) {
            if (entry is RemoteEntry.Media && entry.media.mediaType == mediaType) {
                result.add(entry.media)
            }
        }
        sort.sort(result)
        return result
    }

    /** 播放 / 图片的鉴权头；匿名访问为 null。 */
    override val authProvider: RemoteAuth.Provider? = if (davConfig.authHeader == null) {
        null
    } else {
        object : RemoteAuth.Provider {
            override fun headersFor(uri: Uri): Map<String, String>? {
                return davConfig.headersFor(uri)
            }
        }
    }

    /** 浏览根（详情页的面包屑边界）。 */
    override val rootPath: String get() = davConfig.rootPath

    override fun nameOf(path: String): String {
        return WebDavPath.nameOf(path)
    }

    override fun parentOf(path: String): String? {
        val parent = WebDavPath.parent(path) ?: return null
        if (!WebDavPath.isUnder(parent, davConfig.rootPath)) {
            return null
        }
        return parent
    }

    override fun ancestorsOf(path: String): List<String> {
        return WebDavPath.ancestors(path, davConfig.rootPath)
    }
}
