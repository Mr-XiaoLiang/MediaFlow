package com.lollipop.mediaflow.data.source

import com.lollipop.mediaflow.data.LMedia
import com.lollipop.mediaflow.data.common.Sortable

/**
 * 远程目录内的一个条目：文件夹或媒体（图片 / 视频）。
 *
 * 协议中立：WebDAV 与后续协议共用同一模型，页面只认本类型，不认具体协议。
 *
 * [id] 为**协议内的绝对标识**（WebDAV 为绝对路径），用于列表 key、跨页面传参与播放定位；
 * 不用「父地址 + 名称」拼接，避免编码差异。
 */
sealed interface RemoteEntry : Sortable {

    val id: String
    override val name: String
    override val lastModified: Long

    /** 文件夹：只参与浏览，不是媒体。 */
    class Folder(
        override val id: String,
        override val name: String,
        override val lastModified: Long
    ) : RemoteEntry

    /** 媒体：图片或视频。 */
    class Media(val media: LMedia) : RemoteEntry {
        override val id: String get() = media.mediaId
        override val name: String get() = media.name
        override val lastModified: Long get() = media.lastModified
    }
}
