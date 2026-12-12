package com.lollipop.mediaflow.data.webdav

import android.content.Context
import android.net.Uri
import com.lollipop.mediaflow.data.LMedia
import com.lollipop.mediaflow.data.LSubtitle
import com.lollipop.mediaflow.data.MediaMetadata
import com.lollipop.mediaflow.data.local.MediaType
import com.lollipop.mediaflow.data.source.RemoteImage

/**
 * WebDAV 字幕（[LSubtitle] 的远程实现）。
 *
 * 与本地字幕一样，只描述播放所需信息，不承载来源专属字段。
 */
class WebDavSubtitle(
    override val uri: Uri,
    override val name: String,
    override val language: String,
    override val mimeType: String?
) : LSubtitle

/**
 * WebDAV 媒体条目（[LMedia] 的远程实现）。
 *
 * 设计要点：
 * - [mediaId] 与 [path] 一致（相对服务器地址的编码路径），可作列表 key 与跨页面标识；
 * - [imageModel]：图片返回 [RemoteImage]（地址 + 鉴权头），**视频返回 null**——远程取帧
 *   需要下载整个文件，代价不可接受，由卡片渲染占位；
 * - [durationHint]：目录列举携带的时长（若有），优先于网络请求；
 * - [loadMetadata]：按「属性 → 缓存 → Range 请求」的顺序获取时长与宽高。
 */
class WebDavMedia(
    private val config: WebDavConfig,
    val path: String,
    override val name: String,
    override val mimeType: String,
    override val size: Long,
    override val lastModified: Long,
    override val mediaType: MediaType,
    /** 目录列举携带的时长（毫秒）；未携带为 null。 */
    val durationHint: Long?,
    override val subtitleList: List<LSubtitle>
) : LMedia {

    /** 完整 URL（不含尾部斜杠）。 */
    val url: String = config.urlOf(path)

    /** 播放 / 图片 / 元数据需要的鉴权头；匿名访问为空表。 */
    val headers: Map<String, String> = config.authHeader?.let {
        mapOf(WebDavConfig.HEADER_AUTHORIZATION to it)
    } ?: emptyMap()

    // 延迟解析：构造条目（映射 / 排序 / 单测）不需要 URI，避免无谓的对象创建。
    override val uri: Uri by lazy { Uri.parse(url) }

    override val mediaId: String = path

    override val imageModel: Any? = if (mediaType == MediaType.Image) {
        RemoteImage(url = url, headers = headers)
    } else {
        null
    }

    /** 元数据缓存（由 [WebDavMetadataLoader] 回填，卡片重组时直接可用）。 */
    @Volatile
    var cachedMetadata: MediaMetadata? = null

    /**
     * 元数据缓存键：完整地址 + 体积 + 修改时间。
     *
     * 用完整地址（而非仅路径）是为了区分**不同来源下同名路径**的文件；
     * 体积与修改时间参与键，文件一变即失效。
     */
    val metadataKey: String get() = "$url|$size|$lastModified"

    override fun loadMetadata(context: Context, callback: (MediaMetadata?) -> Unit) {
        WebDavMetadataLoader.load(context, this, callback)
    }

    override fun toString(): String {
        return "WebDavMedia(path=$path, name=$name)"
    }
}
