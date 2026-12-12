package com.lollipop.mediaflow.data.source

import com.lollipop.mediaflow.data.local.MediaVisibility

/**
 * 一条远程来源的配置（与本地来源完全隔离，存于 `files/config/remote_sources.json`）。
 *
 * 字段分两部分：
 * - 通用字段：[alias] / [visibility] / [protocol]，所有协议共用；
 * - 协议字段：[values]，键来自 [RemoteSourceProtocol.fields] 的 `key`，值统一以字符串承载，
 *   由协议自行解析（WebDAV 会解析成 [com.lollipop.mediaflow.data.webdav.WebDavConfig]）。
 *
 * 说明：排序（`MediaSort`）不放在这里，单独存于同一文件的 `sorts` 段。
 * 排序变更只更新排序状态与文件，不产生新的配置对象，因此不会触发来源实例重建。
 */
data class RemoteSourceConfig(
    val id: String,
    val protocol: String,
    val visibility: MediaVisibility,
    val alias: String,
    val values: Map<String, String>,
    val createdAt: Long
) {

    /** 跨页面 / 缓存使用的稳定标识。 */
    val sourceId: SourceId.Remote get() = SourceId.Remote(protocol = protocol, serverId = id)

    /** 配置值（缺省空串）。 */
    fun value(key: String): String = values[key] ?: ""
}
