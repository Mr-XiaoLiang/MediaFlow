package com.lollipop.mediaflow.data.webdav

import com.lollipop.mediaflow.tools.LLog.Companion.registerLog
import com.lollipop.webdav.DavResource
import com.lollipop.webdav.Sardine
import com.lollipop.webdav.impl.OkHttpSardine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * WebDAV 客户端封装（一个来源一个实例）。
 *
 * 只暴露两个动作：目录列举与连接测试。写操作（上传 / 删除 / 移动）本轮不做。
 *
 * 线程：全部切到 [Dispatchers.IO]；调用方（缓存层）负责状态提交。
 */
class WebDavClient(val config: WebDavConfig) {

    private val log by lazy { registerLog() }

    private val sardine: Sardine = run {
        val client = OkHttpClient.Builder()
            .connectTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .writeTimeout(WRITE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
        OkHttpSardine(client).apply {
            if (config.authHeader != null) {
                // 抢占式：首次请求即带 Authorization，避免 401 往返。
                setCredentials(config.username, config.password, true)
            }
        }
    }

    /**
     * 列举目录的下一层（depth = 1）。
     *
     * 返回结果**包含目录自身**，由 [WebDavEntryFactory] 剔除。
     */
    suspend fun list(path: String): List<DavResource> {
        val url = config.folderUrl(path)
        val start = System.currentTimeMillis()
        log.i("list start: $url")
        return try {
            withContext(Dispatchers.IO) {
                sardine.list(url, 1)
            }.also { resources ->
                log.i("list done: $url, ${resources.size} items, ${System.currentTimeMillis() - start}ms")
            }
        } catch (e: Throwable) {
            log.e("list failed: $url, ${System.currentTimeMillis() - start}ms", e)
            throw e
        }
    }

    /**
     * 连接测试：对根目录做一次 depth = 0 的列举。
     *
     * 能返回即代表「地址可达 + 鉴权通过 + 根目录存在」。
     */
    suspend fun test() {
        withContext(Dispatchers.IO) {
            sardine.list(config.folderUrl(config.rootPath), 0)
        }
    }

    private companion object {
        const val CONNECT_TIMEOUT_SECONDS = 15L
        const val READ_TIMEOUT_SECONDS = 30L
        const val WRITE_TIMEOUT_SECONDS = 30L
    }
}
