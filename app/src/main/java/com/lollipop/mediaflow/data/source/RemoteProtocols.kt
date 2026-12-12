package com.lollipop.mediaflow.data.source

/**
 * 远程协议注册表。
 *
 * 注册顺序即来源管理页类型对话框的展示顺序（「本地」固定在最前，不由本表决定）。
 * 协议实现在 `LApplication` 初始化时登记；新增协议只需多一行 [register]。
 */
object RemoteProtocols {

    private val protocols = LinkedHashMap<String, RemoteSourceProtocol>()

    fun register(protocol: RemoteSourceProtocol) {
        protocols[protocol.id] = protocol
    }

    /** 已注册协议（按注册顺序）。 */
    fun all(): List<RemoteSourceProtocol> = protocols.values.toList()

    fun find(id: String?): RemoteSourceProtocol? {
        if (id.isNullOrEmpty()) {
            return null
        }
        return protocols[id]
    }
}
