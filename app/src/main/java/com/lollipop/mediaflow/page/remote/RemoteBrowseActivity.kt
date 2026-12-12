package com.lollipop.mediaflow.page.remote

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.lollipop.mediaflow.data.local.MediaType
import com.lollipop.mediaflow.data.source.MediaBackends
import com.lollipop.mediaflow.data.source.SourceId
import com.lollipop.mediaflow.tools.MediaPlayLauncher
import com.lollipop.mediaflow.ui.BasicComposeActivity

/**
 * 远程来源的「详情页」：按目录浏览，支持排序、面包屑与下拉刷新。
 *
 * 入参（全部通过 Intent）：
 * - [EXTRA_SOURCE_ID]：来源标识（`SourceId.key`）；
 * - [EXTRA_PATH]：初始目录；为空时取来源的浏览根；
 * - [EXTRA_MEDIA_TYPE]：入口分页的媒体类型，详情页据此过滤（视频 / 图片）；
 * - [EXTRA_AUTO_PLAY]：要自动打开的条目 id（来自首页点击视频 / 图片）。
 *
 * 从首页点视频时，先进入本页、待目录加载完成后再拉起播放页；从播放页返回自然回到本页。
 */
class RemoteBrowseActivity : BasicComposeActivity() {

    companion object {

        private const val EXTRA_SOURCE_ID = "extra_source_id"
        private const val EXTRA_PATH = "extra_path"
        private const val EXTRA_AUTO_PLAY = "extra_auto_play"
        private const val EXTRA_MEDIA_TYPE = "extra_media_type"

        fun start(
            context: Context,
            sourceId: SourceId,
            mediaType: MediaType,
            path: String? = null,
            autoPlay: String? = null
        ) {
            val intent = Intent(context, RemoteBrowseActivity::class.java)
            intent.putExtra(EXTRA_SOURCE_ID, sourceId.key)
            intent.putExtra(EXTRA_PATH, path.orEmpty())
            intent.putExtra(EXTRA_AUTO_PLAY, autoPlay.orEmpty())
            intent.putExtra(EXTRA_MEDIA_TYPE, mediaType.dataKey)
            if (context !is Activity) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    private val playLauncher = MediaPlayLauncher { }

    private var sourceId: SourceId = SourceId.Local

    private var currentPath by mutableStateOf("")

    private var autoPlay by mutableStateOf<String?>(null)

    /** 入口分页的媒体类型：详情页只展示文件夹与该类型的媒体。 */
    private var mediaType: MediaType = MediaType.Video

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        playLauncher.register(this)
        sourceId = SourceId.parse(intent.getStringExtra(EXTRA_SOURCE_ID))
        autoPlay = intent.getStringExtra(EXTRA_AUTO_PLAY)?.takeIf { it.isNotEmpty() }
        mediaType = MediaType.findByKey(intent.getStringExtra(EXTRA_MEDIA_TYPE).orEmpty())
            ?: MediaType.Video
        val backend = MediaBackends.remoteSource(sourceId)
        if (backend == null) {
            finish()
            return
        }
        currentPath = intent.getStringExtra(EXTRA_PATH)?.takeIf { it.isNotEmpty() }
            ?: backend.rootPath
    }

    @Composable
    override fun Content(innerPadding: PaddingValues) {
        val backend = MediaBackends.remoteSource(sourceId)
        if (backend == null) {
            // 来源在别处被删除：不停留在无数据页面。
            LaunchedEffect(Unit) { finish() }
            return
        }
        RemoteBrowseScreen(
            innerPadding = innerPadding,
            backend = backend,
            path = currentPath,
            mediaType = mediaType,
            autoPlay = autoPlay,
            onPathChange = { currentPath = it },
            onAutoPlayConsumed = { autoPlay = null },
            onPlay = { type: MediaType, position: Int ->
                playLauncher.launch(
                    visibility = backend.visibility,
                    position = position,
                    type = type,
                    sourceId = sourceId,
                    folder = currentPath
                )
            },
            onFinish = { finish() }
        )
    }
}
