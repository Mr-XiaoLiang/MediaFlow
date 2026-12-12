package com.lollipop.mediaflow.data.source

import com.lollipop.mediaflow.data.common.MediaSort

/**
 * 远程条目的两种分组顺序（方案 D8）。
 *
 * 排序实现只有一份（[MediaSort]），分组顺序由调用方决定：
 * - 首页来源行：**先媒体、后文件夹**（视觉上先看到内容）；
 * - 详情页：**先文件夹、后媒体**（文件浏览器习惯）。
 */
fun List<RemoteEntry>.forHomeRow(sort: MediaSort): List<RemoteEntry> {
    return groupSorted(sort = sort, mediaFirst = true)
}

/** 详情页：先文件夹、后媒体。 */
fun List<RemoteEntry>.forBrowse(sort: MediaSort): List<RemoteEntry> {
    return groupSorted(sort = sort, mediaFirst = false)
}

private fun List<RemoteEntry>.groupSorted(
    sort: MediaSort,
    mediaFirst: Boolean
): List<RemoteEntry> {
    val folders = ArrayList<RemoteEntry.Folder>()
    val media = ArrayList<RemoteEntry.Media>()
    for (entry in this) {
        when (entry) {
            is RemoteEntry.Folder -> folders.add(entry)
            is RemoteEntry.Media -> media.add(entry)
        }
    }
    sort.sort(folders)
    sort.sort(media)
    return if (mediaFirst) {
        media + folders
    } else {
        folders + media
    }
}
