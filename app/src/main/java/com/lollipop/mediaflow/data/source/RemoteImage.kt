package com.lollipop.mediaflow.data.source

/**
 * 远程图片的加载模型（协议中立）。
 *
 * 图片层（Glide）需要「地址 + 鉴权头」两样东西，但数据层不应该依赖 Glide。
 * 因此这里只描述素材，由 `MediaImage` 在组合期转换成 `GlideUrl`。
 */
class RemoteImage(
    val url: String,
    val headers: Map<String, String>
)
