package com.lollipop.mediaflow.data

import androidx.annotation.StringRes
import androidx.compose.runtime.State
import com.lollipop.mediaflow.data.source.RemoteEntry
import com.lollipop.mediaflow.data.source.RemoteFolder
import com.lollipop.mediaflow.data.source.SourceId

/**
 * 首页的一条远程来源行（一个来源一行）。
 *
 * @param protocolNameRes 协议展示名；标题由 UI 组合为「协议名·别名」。
 * @param entries 本页要展示的条目：**先媒体（已按本页媒体类型过滤）、后文件夹**。
 */
class RemoteRow(
    val sourceId: SourceId,
    @get:StringRes val protocolNameRes: Int,
    val alias: String,
    val folder: State<RemoteFolder>,
    val entries: List<RemoteEntry>
)
