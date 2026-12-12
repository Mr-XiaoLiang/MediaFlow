package com.lollipop.mediaflow.data.webdav

import java.io.ByteArrayOutputStream

/**
 * WebDAV 路径工具。
 *
 * 约定：
 * - **浏览路径（id）**：相对服务器地址的绝对路径，编码形式，以 `/` 开头、不以 `/` 结尾
 *   （根为 `/`）。例如 `/Media/2024`。它同时是 [com.lollipop.mediaflow.data.source.RemoteEntry.id]
 *   与 `LMedia.mediaId`。
 * - **根路径（rootPath）**：以 `/` 开头与结尾，用于界定浏览边界（面包屑不越过它）。
 *
 * 之所以保留编码形式：路径里可能出现空格、中文、`#`、`+`。若在解析 PROPFIND 结果时解码，
 * 再拼回 URL 就必须重新编码，容易漏；直接使用服务器返回的编码路径可以原样拼回。
 */
object WebDavPath {

    /** 根路径规范化：补首尾 `/`，空串视为 `/`。 */
    fun normalizeRoot(raw: String): String {
        var path = raw.trim().replace('\\', '/')
        if (path.isEmpty()) {
            path = "/"
        }
        if (!path.startsWith("/")) {
            path = "/$path"
        }
        if (!path.endsWith("/")) {
            path = "$path/"
        }
        return path
    }

    /** 浏览路径规范化：补首 `/`，去掉尾部 `/`（根除外）。 */
    fun normalizeId(raw: String): String {
        var path = raw.trim().replace('\\', '/')
        if (path.isEmpty()) {
            return "/"
        }
        if (!path.startsWith("/")) {
            path = "/$path"
        }
        while (path.length > 1 && path.endsWith("/")) {
            path = path.dropLast(1)
        }
        return path
    }

    /** 上一级；已在根返回 null。 */
    fun parent(path: String): String? {
        val id = normalizeId(path)
        if (id == "/") {
            return null
        }
        val index = id.lastIndexOf('/')
        return if (index <= 0) {
            "/"
        } else {
            id.substring(0, index)
        }
    }

    /**
     * 末段名称（**已解码**，用于展示）；根返回 `/`。
     *
     * 浏览路径是编码形式（`/相片` → `/%E7%9B%B8%E7%89%87`），直接取末段会把 `%E7%9B%B8…`
     * 显示到标题上。这里做一次百分号解码，只影响展示，不影响路径比较与请求拼接。
     */
    fun nameOf(path: String): String {
        val id = normalizeId(path)
        if (id == "/") {
            return "/"
        }
        return decodeSegment(id.substring(id.lastIndexOf('/') + 1))
    }

    /**
     * 百分号解码（UTF-8）。
     *
     * 不用 `java.net.URLDecoder`：它会把 `+` 当成空格，而路径里的 `+` 是字面量。
     * 非法的 `%` 序列原样保留（宁可不解码，也不抛异常）。
     */
    internal fun decodeSegment(raw: String): String {
        if ('%' !in raw) {
            return raw
        }
        val bytes = ByteArrayOutputStream(raw.length)
        var index = 0
        while (index < raw.length) {
            val current = raw[index]
            if (current == '%' && index + 2 < raw.length) {
                val value = raw.substring(index + 1, index + 3).toIntOrNull(16)
                if (value != null) {
                    bytes.write(value)
                    index += 3
                    continue
                }
            }
            bytes.write(current.toString().toByteArray(Charsets.UTF_8))
            index++
        }
        return bytes.toString("UTF-8")
    }

    /**
     * 祖先链：从当前目录开始，逐级向上，止于 [root]（含）。
     *
     * [path] 不在 [root] 之下时，一直走到根为止（防御性兜底）。
     */
    fun ancestors(path: String, root: String): List<String> {
        val boundary = normalizeId(root)
        val result = ArrayList<String>()
        var current: String? = normalizeId(path)
        while (current != null) {
            result.add(current)
            if (current == boundary) {
                break
            }
            current = parent(current)
        }
        return result
    }

    /** [path] 是否落在 [root] 之下（含自身）。 */
    fun isUnder(path: String, root: String): Boolean {
        val target = normalizeId(path)
        val boundary = normalizeId(root)
        if (boundary == "/") {
            return true
        }
        return target == boundary || target.startsWith("$boundary/")
    }
}
