package com.lollipop.mediaflow.data

import android.content.Context
import android.net.Uri
import com.lollipop.mediaflow.data.common.Sortable
import com.lollipop.mediaflow.data.local.MediaType

interface LMedia : Sortable {

    val uri: Uri
    override val name: String
    val mediaType: MediaType
    val mimeType: String
    val size: Long
    override val lastModified: Long
    val mediaId: String

    /** 该媒体的字幕集合；空集合表示无字幕（视频不一定有字幕，图片通常为空）。 */
    val subtitleList: List<LSubtitle>

    /**
     * 图片加载模型（交给 Glide 的 `data`）。
     *
     * 默认即 [uri]：本地媒体直接由 Glide 读取。
     * 远程来源可返回带鉴权头的 `GlideUrl`；返回 `null` 表示**没有可用封面**
     * （如远程视频：取帧需要下载整个文件，代价不可接受），由卡片渲染占位。
     */
    val imageModel: Any? get() = uri

    fun loadMetadata(context: Context, callback: (MediaMetadata?) -> Unit)

}
