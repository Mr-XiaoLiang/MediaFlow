package com.lollipop.mediaflow.data.source

/**
 * 某个远程目录的快照（不可变）。
 *
 * 与 [MediaCatalog] 的差别：这里没有「拍平列表 + 目录树」，只有**当前这一层**的条目。
 * 远程不做递归检测（网络成本不可接受），目录即边界。
 *
 * 更新方式与 `MediaCatalog.publish` 一致：整体替换 + [version] 自增，UI 直接订阅 [androidx.compose.runtime.State]。
 */
class RemoteFolder(
    val path: String,
    val entries: List<RemoteEntry>,
    val isLoading: Boolean,
    val error: Throwable?,
    val version: Long
) {

    companion object {

        /** 尚未加载过。 */
        val Unloaded: RemoteFolder = RemoteFolder(
            path = "",
            entries = emptyList(),
            isLoading = false,
            error = null,
            version = -1L
        )

        /** 某目录的初始态（还没有数据、也没有在加载）。 */
        fun initial(path: String): RemoteFolder {
            return RemoteFolder(
                path = path,
                entries = emptyList(),
                isLoading = false,
                error = null,
                version = -1L
            )
        }
    }
}
