package com.lollipop.mediaflow.playback.waveform

import android.content.Context
import java.io.File

/**
 * 本地视频音量曲线文件目录。
 *
 * 本地曲线跟随本地视频记录持久化，**不参与**在线 500 条匿名 LRU 淘汰；
 * 记录删除时调用方通过 [delete] 同步删除文件。
 */
object WaveformLocalFiles {

    private const val DIR_NAME = "waveform/local"

    fun dir(context: Context): File {
        return File(context.filesDir, DIR_NAME).also { it.mkdirs() }
    }

    fun file(context: Context, key: String): File {
        return File(dir(context), "$key.wavf")
    }

    fun exists(context: Context, key: String): Boolean {
        return file(context, key).isFile
    }

    fun delete(context: Context, key: String) {
        try {
            file(context, key).delete()
        } catch (_: Throwable) {
        }
    }
}
