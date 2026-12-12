package com.lollipop.mediaflow.data.source

import android.net.Uri
import java.util.concurrent.CopyOnWriteArrayList

/**
 * 远程鉴权头注册表。
 *
 * 播放层（Media3 数据源）与图片层（Glide）只依赖本对象，**不 import 任何协议实现**；
 * 协议实现（WebDAV 等）在创建来源实例时注册自己的 [Provider]，销毁时注销。
 *
 * 约定：
 * - [Provider.headersFor] 只对**属于自己来源**的 URI 返回头（按协议 + host + 端口 + 路径前缀匹配），
 *   其它 URI 返回 null，避免把凭据带给无关主机；
 * - 多个 Provider 命中时取第一个（正常情况下各来源的主机互不重叠）。
 */
object RemoteAuth {

    interface Provider {
        fun headersFor(uri: Uri): Map<String, String>?
    }

    private val providers = CopyOnWriteArrayList<Provider>()

    fun register(provider: Provider) {
        if (!providers.contains(provider)) {
            providers.add(provider)
        }
    }

    fun unregister(provider: Provider) {
        providers.remove(provider)
    }

    /** 取某个 URI 需要追加的请求头；无需鉴权时返回 null。 */
    fun headersFor(uri: Uri): Map<String, String>? {
        for (provider in providers) {
            provider.headersFor(uri)?.let { return it }
        }
        return null
    }
}
