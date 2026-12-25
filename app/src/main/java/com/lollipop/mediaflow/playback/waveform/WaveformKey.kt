package com.lollipop.mediaflow.playback.waveform

import java.security.MessageDigest

/**
 * 音量曲线缓存键生成。
 *
 * 本地键纳入文件大小与修改时间，防止文件被覆盖后命中旧曲线；
 * 在线键仅由视频地址派生，不带时长，避免播放初期时长未确定时键发生变化。
 */
object WaveformKey {

    /** 本地文件缓存键。 */
    fun local(uri: String, size: Long, lastModified: Long): String {
        return "local_" + digest("local|$uri|$size|$lastModified")
    }

    /** 在线视频缓存键。 */
    fun remote(uri: String): String {
        return "remote_" + digest("remote|$uri")
    }

    /** 取 SHA-256 摘要前 16 字节，转为 32 位小写十六进制。 */
    private fun digest(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256")
            .digest(input.toByteArray(Charsets.UTF_8))
        return buildString(32) {
            for (index in 0 until 16) {
                append((bytes[index].toInt() and 0xFF).toString(16).padStart(2, '0'))
            }
        }
    }
}
