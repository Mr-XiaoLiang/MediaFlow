package com.lollipop.mediaflow.data.source

import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import com.lollipop.mediaflow.data.local.LocalArchiveBackend
import com.lollipop.mediaflow.data.local.LocalMediaBackend
import com.lollipop.mediaflow.data.local.MediaVisibility
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * 来源注册表。
 *
 * - [local]：本地来源，常驻；
 * - 远程来源：按**可见性分区**登记，由 [RemoteSourceStore] 在配置增删改时提交。
 *
 * 远程来源不再实现 [MediaBackend]：远程是「按目录懒加载」，与本地「拍平列表 + 目录树」
 * 是两套模型（见方案 §3.5）。因此本表把两者分开存放，避免把本地语义带进远程。
 */
object MediaBackends {

    /** 本地来源（唯一）。 */
    val local: MediaBackend = LocalMediaBackend

    private val remoteStates = mapOf(
        MediaVisibility.Public to mutableStateOf<List<RemoteMediaBackend>>(emptyList()),
        MediaVisibility.Private to mutableStateOf<List<RemoteMediaBackend>>(emptyList())
    )

    /** 某分区的远程来源集合（可观察；运行期可变）。 */
    fun remoteState(visibility: MediaVisibility): State<List<RemoteMediaBackend>> {
        return remoteStates.getValue(visibility)
    }

    /** 某分区的远程来源列表。 */
    fun remote(visibility: MediaVisibility): List<RemoteMediaBackend> {
        return remoteStates.getValue(visibility).value
    }

    /** 由 [RemoteSourceStore] 提交（Main 线程调用）。 */
    internal fun setRemote(visibility: MediaVisibility, backends: List<RemoteMediaBackend>) {
        remoteStates.getValue(visibility).value = backends
    }

    /** 按来源标识定位远程实例；未注册返回 null。 */
    fun remoteSource(sourceId: SourceId): RemoteMediaBackend? {
        if (sourceId !is SourceId.Remote) {
            return null
        }
        for (visibility in MediaVisibility.entries) {
            remote(visibility).firstOrNull { it.sourceId == sourceId }?.let { return it }
        }
        return null
    }

    /**
     * 按 [SourceId] 定位本地来源，未注册返回 null。
     *
     * 远程来源不走本方法（见 [remoteSource]）；保留本方法是为了让归档等
     * 「只支持本地」的入口保持显式。
     */
    fun find(sourceId: SourceId): MediaBackend? {
        if (sourceId == local.sourceId) {
            return local
        }
        return null
    }

    /** 按 (来源, 可见性) 取共享数据单元；仅本地有该模型。 */
    fun catalog(sourceId: SourceId, visibility: MediaVisibility): MediaCatalog? {
        return find(sourceId)?.catalog(visibility)
    }

    /**
     * 按来源取归档能力；来源未注册返回 null。
     *
     * 本轮远程不提供归档（`ArchiveBackend` 的远程实现留到归档多来源阶段），
     * 因此远程条目在播放页不展示归档入口。
     */
    fun archiver(sourceId: SourceId): ArchiveBackend? {
        return when (sourceId) {
            SourceId.Local -> LocalArchiveBackend
            else -> null
        }
    }

    /**
     * 视图物化的应用级作用域。
     *
     * 约定：[MediaView] 的投影（过滤 / 排序）在 [Dispatchers.Default] 执行，
     * 结果回到主线程推送；此作用域只负责"启动收集"，不承载计算。
     */
    internal val viewScope: CoroutineScope =
        CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
}
