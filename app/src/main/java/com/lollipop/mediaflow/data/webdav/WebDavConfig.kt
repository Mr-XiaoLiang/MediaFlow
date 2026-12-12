package com.lollipop.mediaflow.data.webdav

import android.net.Uri
import okhttp3.Credentials
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * WebDAV 来源的强类型配置（由 [com.lollipop.mediaflow.data.source.RemoteSourceConfig.values] 解析）。
 *
 * - [baseUrl]：服务器地址，规范化后**以 `/` 结尾**（例如 `https://dav.example.com/remote.php/dav/files/me/`）；
 * - [rootPath]：相对 [baseUrl] 的浏览根，以 `/` 开头与结尾，默认 `/`；
 * - 浏览路径（[urlOf] 的入参）是相对 [baseUrl] 的绝对路径。
 */
class WebDavConfig(
    val baseUrl: String,
    val username: String,
    val password: String,
    val rootPath: String
) {

    /** Basic 鉴权头；匿名访问为 null。 */
    val authHeader: String? = if (username.isEmpty() && password.isEmpty()) {
        null
    } else {
        Credentials.basic(username, password)
    }

    /** [baseUrl] 的编码路径，恒以 `/` 结尾。 */
    private val basePath: String = baseUrl.toHttpUrlOrNull()?.encodedPath ?: "/"

    /** 浏览边界的完整编码路径（[basePath] + [rootPath]），用于鉴权头匹配。 */
    private val boundaryPath: String = basePath + rootPath.trimStart('/')

    /** 文件 / 目录的完整 URL（不带尾部斜杠）。 */
    fun urlOf(path: String): String {
        return baseUrl + path.trimStart('/')
    }

    /** 目录的完整 URL（带尾部斜杠；部分服务端要求集合地址以 `/` 结尾）。 */
    fun folderUrl(path: String): String {
        val url = urlOf(path)
        return if (url.endsWith("/")) url else "$url/"
    }

    /** [uri] 是否属于本来源（协议 + 主机 + 端口一致，且路径落在浏览边界内）。 */
    fun matches(uri: Uri): Boolean {
        val url = baseUrl.toHttpUrlOrNull() ?: return false
        if (!uri.scheme.equals(url.scheme, ignoreCase = true)) {
            return false
        }
        if (!uri.host.equals(url.host, ignoreCase = true)) {
            return false
        }
        if (uri.port != url.port) {
            return false
        }
        val path = uri.encodedPath ?: return false
        return path.startsWith(boundaryPath)
    }

    /** 播放 / 图片需要的鉴权头；不属于本来源时返回 null。 */
    fun headersFor(uri: Uri): Map<String, String>? {
        val header = authHeader ?: return null
        if (!matches(uri)) {
            return null
        }
        return mapOf(HEADER_AUTHORIZATION to header)
    }

    companion object {

        const val KEY_BASE_URL = "baseUrl"
        const val KEY_USERNAME = "username"
        const val KEY_PASSWORD = "password"
        const val KEY_ROOT_PATH = "rootPath"

        const val HEADER_AUTHORIZATION = "Authorization"

        /**
         * 由配置值解析。
         *
         * 地址与根目录在这里做一次规范化，保证运行期拿到的一定是「带尾斜杠的地址」与「首尾斜杠的根」。
         */
        fun from(values: Map<String, String>): WebDavConfig {
            return WebDavConfig(
                baseUrl = normalizeBaseUrl(values[KEY_BASE_URL].orEmpty()),
                username = values[KEY_USERNAME].orEmpty().trim(),
                password = values[KEY_PASSWORD].orEmpty(),
                rootPath = normalizeRootPath(values[KEY_ROOT_PATH].orEmpty())
            )
        }

        /**
         * 地址规范化：缺省补 `https://`，去尾部斜杠后再补一个；无法解析返回空串。
         *
         * 只接受 `http` / `https`，其它 scheme 一律视为非法。
         */
        fun normalizeBaseUrl(raw: String): String {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) {
                return ""
            }
            val withScheme = when {
                trimmed.startsWith("http://", ignoreCase = true) -> trimmed
                trimmed.startsWith("https://", ignoreCase = true) -> trimmed
                trimmed.contains("://") -> return ""
                else -> "https://$trimmed"
            }
            val url = withScheme.toHttpUrlOrNull() ?: return ""
            val text = url.toString()
            return if (text.endsWith("/")) text else "$text/"
        }

        /** 根路径规范化：补首尾 `/`，空串视为 `/`。 */
        fun normalizeRootPath(raw: String): String {
            return WebDavPath.normalizeRoot(raw)
        }
    }
}
