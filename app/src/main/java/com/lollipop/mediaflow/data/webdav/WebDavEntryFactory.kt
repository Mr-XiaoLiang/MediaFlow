package com.lollipop.mediaflow.data.webdav

import android.net.Uri
import com.lollipop.mediaflow.data.LSubtitle
import com.lollipop.mediaflow.data.common.SubtitleInfo
import com.lollipop.mediaflow.data.local.MediaType
import com.lollipop.mediaflow.data.source.RemoteEntry
import com.lollipop.webdav.DavResource
import java.net.URI

/**
 * PROPFIND 结果 → 浏览条目 的纯映射。
 *
 * 规则（对应方案 §7.1）：
 * - 路径一律取 `href` 解析结果，不用「父地址 + 名字」拼接；
 * - 剔除目录自身；不在当前目录下的条目直接丢弃（防御性）；
 * - 只保留文件夹与图片 / 视频；字幕单独收集并按 baseName 关联到同名视频；其余类型丢弃；
 * - 名称回退链：`displayname` → `href` 末段 → `href` 原文；
 * - 时长优先取目录列举携带的扩展属性（不同服务端命名不一，见 [DURATION_PROPERTY_NAMES]）。
 */
object WebDavEntryFactory {

    private val VIDEO_EXTENSIONS = setOf(
        "mp4", "mkv", "webm", "avi", "mov", "m4v", "ts", "m2ts", "flv", "wmv", "mpg", "mpeg", "3gp", "ogv"
    )

    private val IMAGE_EXTENSIONS = setOf(
        "jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif", "avif", "jfif"
    )

    /**
     * 时长属性的候选 local name。
     *
     * WebDAV 标准没有时长属性，但部分实现会以扩展属性返回。命中即用，避免一次 Range 请求；
     * 未命中则交给元数据缓存与 Range 请求（见 [WebDavMetadataLoader]）。
     */
    private val DURATION_PROPERTY_NAMES = listOf(
        "getcontentduration",
        "contentduration",
        "duration",
        "video-duration"
    )

    /**
     * @param resources PROPFIND depth=1 的原始结果（包含目录自身）。
     * @param folderPath 本次列举的目录路径（浏览路径形式）。
     */
    fun create(
        config: WebDavConfig,
        resources: List<DavResource>,
        folderPath: String
    ): List<RemoteEntry> {
        val folder = WebDavPath.normalizeId(folderPath)
        val folders = ArrayList<RemoteEntry>()
        val medias = ArrayList<RawMedia>()
        val subtitles = HashMap<String, MutableList<RawSubtitle>>()

        for (resource in resources) {
            val path = pathOf(config, resource) ?: continue
            if (path == folder || !WebDavPath.isUnder(path, folder)) {
                continue
            }
            val name = displayNameOf(resource, path)
            val modified = resource.getModified()?.time ?: 0L
            if (resource.isDirectory()) {
                folders.add(RemoteEntry.Folder(id = path, name = name, lastModified = modified))
                continue
            }
            val mime = resource.getContentType()
            val mediaType = mediaTypeOf(mime, name)
            if (mediaType == null) {
                // 非图片 / 视频：可能是字幕，单独收集用于关联；其余丢弃。
                SubtitleInfo.parse(name)?.let { info ->
                    subtitles.getOrPut(info.baseName) { ArrayList() }.add(RawSubtitle(path, info))
                }
                continue
            }
            medias.add(
                RawMedia(
                    path = path,
                    name = name,
                    mimeType = mime ?: "",
                    size = resource.getContentLength(),
                    lastModified = modified,
                    mediaType = mediaType,
                    durationHint = readDurationHint(resource),
                    baseName = name.substringBeforeLast('.', name)
                )
            )
        }

        val result = ArrayList<RemoteEntry>(folders.size + medias.size)
        result.addAll(folders)
        for (raw in medias) {
            val matched = subtitles[raw.baseName]
            val subtitleList = ArrayList<LSubtitle>(matched?.size ?: 0)
            matched?.forEach { subtitle ->
                subtitleList.add(
                    WebDavSubtitle(
                        uri = Uri.parse(config.urlOf(subtitle.path)),
                        name = subtitle.info.name,
                        language = subtitle.info.language,
                        mimeType = subtitle.info.mimeType?.mime
                    )
                )
            }
            result.add(
                RemoteEntry.Media(
                    WebDavMedia(
                        config = config,
                        path = raw.path,
                        name = raw.name,
                        mimeType = raw.mimeType,
                        size = raw.size,
                        lastModified = raw.lastModified,
                        mediaType = raw.mediaType,
                        durationHint = raw.durationHint,
                        subtitleList = subtitleList
                    )
                )
            )
        }
        return result
    }

    // ---------------------------------------------------------------------
    // 路径与名称
    // ---------------------------------------------------------------------

    /**
     * `href` → 浏览路径。
     *
     * `href` 可能是绝对 URL，也可能只有路径；一律以 [WebDavConfig.baseUrl] 为基准解析，
     * 再减去服务器地址的路径前缀。使用**编码路径**（`rawPath`），保证能原样拼回 URL。
     */
    private fun pathOf(config: WebDavConfig, resource: DavResource): String? {
        val href = runCatching { resource.getHref() }.getOrNull() ?: return null
        val absolute = if (href.isAbsolute) {
            href
        } else {
            runCatching { URI(config.baseUrl).resolve(href) }.getOrNull() ?: return null
        }
        val rawPath = absolute.rawPath ?: return null
        val basePath = runCatching { URI(config.baseUrl).rawPath }.getOrNull() ?: return null
        if (!rawPath.startsWith(basePath)) {
            return null
        }
        val relative = rawPath.substring(basePath.length)
        return WebDavPath.normalizeId("/$relative")
    }

    private fun displayNameOf(resource: DavResource, path: String): String {
        val displayName = resource.getDisplayName()?.trim().orEmpty()
        if (displayName.isNotEmpty()) {
            return displayName
        }
        val name = resource.getName()?.trim().orEmpty()
        if (name.isNotEmpty()) {
            return name
        }
        return WebDavPath.nameOf(path)
    }

    // ---------------------------------------------------------------------
    // 类型与时长
    // ---------------------------------------------------------------------

    private fun mediaTypeOf(mime: String?, name: String): MediaType? {
        val type = mime?.lowercase().orEmpty()
        if (type.startsWith("video/")) {
            return MediaType.Video
        }
        if (type.startsWith("image/")) {
            return MediaType.Image
        }
        val extension = name.substringAfterLast('.', "").lowercase()
        return when {
            VIDEO_EXTENSIONS.contains(extension) -> MediaType.Video
            IMAGE_EXTENSIONS.contains(extension) -> MediaType.Image
            else -> null
        }
    }

    /** 读取目录列举携带的时长（毫秒）；未携带或无法解析返回 null。 */
    private fun readDurationHint(resource: DavResource): Long? {
        val props = runCatching { resource.getCustomProps() }.getOrNull() ?: return null
        for (name in DURATION_PROPERTY_NAMES) {
            val value = props[name]?.trim().orEmpty()
            if (value.isEmpty()) {
                continue
            }
            parseDuration(value)?.let { return it }
        }
        return null
    }

    /**
     * 时长解析（best-effort）：
     * - ISO-8601（`PT1H2M3S`）按段换算；
     * - 纯数字先按秒解释，超出 `0 < s < 24h` 的合理区间再按毫秒解释。
     */
    internal fun parseDuration(raw: String): Long? {
        val value = raw.trim()
        if (value.isEmpty()) {
            return null
        }
        if (value.startsWith("P", ignoreCase = true)) {
            return parseIsoDuration(value)
        }
        val number = value.toDoubleOrNull() ?: return null
        if (number <= 0) {
            return null
        }
        val seconds = if (number >= MAX_PLAUSIBLE_SECONDS) number / 1000.0 else number
        return (seconds * 1000.0).toLong().takeIf { it > 0 }
    }

    private fun parseIsoDuration(value: String): Long? {
        val match = ISO_DURATION_REGEX.matchEntire(value.uppercase()) ?: return null
        val days = match.groupValues[1].toLongOrNull() ?: 0L
        val hours = match.groupValues[2].toLongOrNull() ?: 0L
        val minutes = match.groupValues[3].toLongOrNull() ?: 0L
        val seconds = match.groupValues[4].toDoubleOrNull() ?: 0.0
        val total = days * 86400.0 + hours * 3600.0 + minutes * 60.0 + seconds
        return (total * 1000.0).toLong().takeIf { it > 0 }
    }

    private const val MAX_PLAUSIBLE_SECONDS = 24.0 * 60.0 * 60.0

    private val ISO_DURATION_REGEX =
        Regex("""P(?:(\d+)D)?(?:T(?:(\d+)H)?(?:(\d+)M)?(?:(\d+(?:\.\d+)?)S)?)?""")

    /** 解析中间态：文件夹之外的媒体。 */
    private class RawMedia(
        val path: String,
        val name: String,
        val mimeType: String,
        val size: Long,
        val lastModified: Long,
        val mediaType: MediaType,
        val durationHint: Long?,
        val baseName: String
    )

    private class RawSubtitle(
        val path: String,
        val info: SubtitleInfo
    )
}
