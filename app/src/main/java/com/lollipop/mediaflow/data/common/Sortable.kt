package com.lollipop.mediaflow.data.common

/**
 * 排序所需的最小字段契约（跨来源通用）。
 *
 * 媒体（[com.lollipop.mediaflow.data.LMedia]）与远程浏览条目
 * （[com.lollipop.mediaflow.data.source.RemoteEntry]）同时实现本接口，
 * 使 [MediaSort] 只有一份排序实现：本地列表、远程文件夹、远程文件都按同一套规则排序。
 *
 * 之所以不直接用 `LMedia`：远程文件夹不是媒体，没有 `uri` / `mediaType` 等字段，
 * 但它同样需要参与「按名称 / 按修改时间」排序。
 */
interface Sortable {

    /** 展示名（含后缀的文件名，或文件夹名）。 */
    val name: String

    /** 修改时间（毫秒）；未知为 0。 */
    val lastModified: Long
}
