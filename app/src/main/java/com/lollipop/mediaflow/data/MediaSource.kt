package com.lollipop.mediaflow.data

import android.content.Context
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import com.lollipop.mediaflow.data.local.LocalState
import com.lollipop.mediaflow.data.local.MediaDirectoryTree
import com.lollipop.mediaflow.data.local.MediaType
import com.lollipop.mediaflow.data.local.MediaVisibility
import com.lollipop.mediaflow.data.source.MediaBackends
import com.lollipop.mediaflow.data.source.MediaCatalog
import com.lollipop.mediaflow.data.source.MediaQuery
import com.lollipop.mediaflow.data.source.MediaSnapshot
import com.lollipop.mediaflow.data.source.MediaView
import com.lollipop.mediaflow.data.source.RemoteEntry
import com.lollipop.mediaflow.data.source.SourceId
import com.lollipop.mediaflow.data.source.forHomeRow

/**
 * 面向 UI 的「展示来源组」：分区 = (visibility, mediaType)。
 *
 * - 本地：持有一个 [MediaView]，从 (Local, visibility) 的共享 Catalog 派生；
 * - 远程：**不经过 Catalog**，直接观察各来源实例的根目录快照，每个来源一行。
 *
 * 参数（sort / scopeId）来自 [LocalState]，因此视频与图片各自独立；
 * 远程的排序来自各来源自己的 `sort`，与本地互不影响。
 *
 * UI 侧以普通 List 暴露，读取时订阅对应 State，触发按需重组。
 */
class MediaSource internal constructor(
    val visibility: MediaVisibility,
    val mediaType: MediaType
) {

    /** 本地来源的共享数据单元。 */
    private val localCatalog: MediaCatalog = MediaBackends.local.catalog(visibility)

    /** 本地视图：从 (Local, visibility) 的共享 Catalog 派生。 */
    private val localView: MediaView = MediaView(
        catalog = localCatalog,
        queryProvider = { currentQuery() },
        scope = MediaBackends.viewScope
    )

    /** 本地展示列表。 */
    val local: List<LMedia> get() = localView.items.value

    /**
     * 远程来源行：每个来源一行，顺序与来源列表一致。
     *
     * 每行的条目按**本页媒体类型**过滤（文件夹始终保留），并采用「先媒体、后文件夹」的顺序。
     * 运行期增删来源会自动生效（[MediaBackends.remoteState] 是 State）。
     */
    val remoteRows: List<RemoteRow> by derivedStateOf {
        MediaBackends.remoteState(visibility).value.map { backend ->
            RemoteRow(
                sourceId = backend.sourceId,
                protocolNameRes = backend.protocolNameRes,
                alias = backend.alias,
                folder = backend.root,
                entries = backend.root.value.entries
                    .filter { entry ->
                        when (entry) {
                            is RemoteEntry.Folder -> true
                            is RemoteEntry.Media -> entry.media.mediaType == mediaType
                        }
                    }
                    .forHomeRow(backend.sort.value)
            )
        }
    }

    /**
     * 按来源取播放 / 浏览列表。
     *
     * - 本地：忽略 [folder]，返回本地投影；
     * - 远程：返回该来源在 [folder] 目录下的媒体（已按来源排序），供播放页与侧栏使用。
     */
    fun bySource(sourceId: SourceId, folder: String = ""): List<LMedia> {
        if (sourceId == SourceId.Local) {
            return local
        }
        return MediaBackends.remoteSource(sourceId)?.mediaOf(folder, mediaType) ?: emptyList()
    }

    /**
     * 打开某来源某目录前的数据准备。
     *
     * - 本地：从缓存投影（不扫描）；
     * - 远程：缓存优先，未加载才联网。
     */
    suspend fun prepare(context: Context, sourceId: SourceId, folder: String) {
        if (sourceId == SourceId.Local) {
            SourceLoader.Local.fill(context, LocalState.of(visibility, mediaType))
            return
        }
        MediaBackends.remoteSource(sourceId)?.ensureLoaded(context, folder)
    }

    /** 目录树（与 mediaType 无关，多视图共享同一份 Catalog 树）。 */
    val directoryTree: List<MediaDirectoryTree> get() = localView.directoryTree.value

    /**
     * 是否建议用户「添加来源或刷新」。
     *
     * 只看本地：远程目录为空是正常状态（空文件夹不是「没有来源」），
     * 远程的错误由来源行与详情页各自展示。
     */
    val suggestAddSourceOrRefresh: State<Boolean> = derivedStateOf {
        localCatalog.snapshot.value === MediaSnapshot.Empty
    }

    private fun currentQuery(): MediaQuery {
        val state = LocalState.of(visibility, mediaType)
        return MediaQuery(
            mediaType = mediaType,
            sort = state.sort.value,
            scopeId = state.scopeId.value
        )
    }

    companion object {

        private val instances = HashMap<Key, MediaSource>()

        /** 按 (visibility, mediaType) 找到对应的展示来源组。 */
        fun of(visibility: MediaVisibility, mediaType: MediaType): MediaSource {
            return instances.getOrPut(Key(visibility, mediaType)) {
                MediaSource(visibility, mediaType)
            }
        }

        private data class Key(
            val visibility: MediaVisibility,
            val mediaType: MediaType
        )
    }
}
