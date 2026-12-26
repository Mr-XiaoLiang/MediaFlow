package com.lollipop.mediaflow.data.local

import android.content.Context
import com.lollipop.mediaflow.data.LMedia
import com.lollipop.mediaflow.data.source.MediaBackend
import com.lollipop.mediaflow.data.source.MediaCatalog
import com.lollipop.mediaflow.data.source.SourceId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.LinkedList

/**
 * Local 来源实现（来源轴）。
 *
 * 复用既有的 [LocalMediaStore]（分区 = (Local, visibility)）作为扫描 / 缓存层，
 * 只在其上做一件事：把原始数据拍平（含全部 mediaType）后发布进共享 [MediaCatalog]。
 *
 * ## 线程约定
 * - 读取 / 扫描：[LocalMediaStore] 内部已切 IO；
 * - 拍平等耗时操作：本类显式切 [Dispatchers.IO]；
 * - 发布：[MediaCatalog.publish] 内部固定切 Main。
 */
object LocalMediaBackend : MediaBackend {

    override val sourceId: SourceId = SourceId.Local

    private val catalogs = HashMap<MediaVisibility, MediaCatalog>()

    override fun catalog(visibility: MediaVisibility): MediaCatalog {
        return catalogs.getOrPut(visibility) {
            MediaCatalog(sourceId = sourceId, visibility = visibility)
        }
    }

    override suspend fun fill(context: Context, visibility: MediaVisibility) {
        val store = LocalMediaStore.from(visibility)
        val data = store.fill(context)
        publish(visibility, data, store.dataVersion)
    }

    override suspend fun refresh(context: Context, visibility: MediaVisibility) {
        val store = LocalMediaStore.from(visibility)
        val data = store.refresh(context)
        publish(visibility, data, store.dataVersion)
    }

    override suspend fun loadMore(context: Context, visibility: MediaVisibility) {
        // Local 无分页，保持空实现。
    }

    override suspend fun remove(
        context: Context,
        visibility: MediaVisibility,
        item: LMedia
    ) {
        val store = LocalMediaStore.from(visibility)
        // 移除前用标识在内存里取回原始项（不做类型转换）；取不到即视为已不存在。
        val file = store.findFile(item.mediaId) ?: return
        // 删除（IO）→ 用删除后的快照重投影 → 发布（Main）。
        // 不用 store.fill：它会合并正在进行的旧加载任务，可能把删除前的数据发布出去。
        val removal = withContext(Dispatchers.IO) {
            val result = store.removeFile(file).getOrNull()
            if (result != null) {
                // 级联清理该视频的音量曲线记录与本地文件
                LocalMediaLoader.getMediaDatabase(context).deleteWaveformForDocIds(listOf(item.mediaId))
            }
            result
        }
        if (removal != null) {
            publish(visibility, removal.data, removal.version)
        } else {
            val data = store.fill(context)
            publish(visibility, data, store.dataVersion)
        }
    }

    /**
     * 在 Local 的内存数据中按媒体标识映射查询原始文件项。
     *
     * - 不区分可见性：依次查 [LocalMediaStore.Public] / [LocalMediaStore.Private] 的内存目录树；
     * - **纯内存**：不触发 SAF / 数据库访问；
     * - 查不到返回 null。
     *
     * 供归档等「只拿到 [LMedia]、需要取回来源具体类型」的场景使用，替代类型转换。
     */
    fun findLocalFile(mediaId: String): MediaInfo.File? {
        return LocalMediaStore.Public.findFile(mediaId)
            ?: LocalMediaStore.Private.findFile(mediaId)
    }

    /** 耗时的拍平显式切 IO；发布由 [MediaCatalog.publish] 固定切回 Main。 */
    private suspend fun publish(
        visibility: MediaVisibility,
        data: LocalMediaStore.Data,
        version: Long
    ) {
        val items = withContext(Dispatchers.IO) { flatten(data) }
        catalog(visibility).publish(items = items, trees = data.trees, version = version)
    }

    /** 把带层级的 roots 拍平成文件列表（含全部 mediaType，供各视图自行筛选）。 */
    private fun flatten(data: LocalMediaStore.Data): List<LMedia> {
        val result = ArrayList<LMedia>()
        val pending = LinkedList<MediaInfo>()
        data.roots.forEach { pending.addAll(it.children) }
        while (pending.isNotEmpty()) {
            when (val item = pending.removeFirst()) {
                is MediaInfo.File -> result.add(item)
                is MediaInfo.Directory -> pending.addAll(item.children)
            }
        }
        return result
    }
}
