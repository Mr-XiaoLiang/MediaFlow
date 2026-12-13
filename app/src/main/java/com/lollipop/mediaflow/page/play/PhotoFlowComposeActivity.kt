package com.lollipop.mediaflow.page.play

import android.net.Uri
import android.os.Bundle
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.lifecycle.lifecycleScope
import com.lollipop.mediaflow.data.MediaSource
import com.lollipop.mediaflow.data.source.MediaBackends
import com.lollipop.mediaflow.data.local.ArchiveQuick
import com.lollipop.mediaflow.data.LMedia
import com.lollipop.mediaflow.data.local.MediaType
import com.lollipop.mediaflow.page.flow.compose.FlowSidePanel
import com.lollipop.mediaflow.page.flow.compose.photo.FlowPhotoPreview
import com.lollipop.mediaflow.page.flow.compose.photo.PhotoFlowComposeScreen
import com.lollipop.mediaflow.playback.SchemeDataSource
import com.lollipop.mediaflow.tools.ArchiveHelper
import com.lollipop.mediaflow.tools.MediaPlayLauncher
import com.lollipop.mediaflow.tools.Preferences
import com.lollipop.mediaflow.ui.BasicFlowComposeActivity
import com.lollipop.mediaflow.ui.archiveIcon
import com.lollipop.mediaflow.ui.image.MediaImage
import kotlinx.coroutines.launch

/**
 * 图片浏览页（**纯 Compose 新版**，与旧 [PhotoFlowActivity] 并存）。
 *
 * 与视频页保持同一套数据语义：观察 `MediaSource` 投影（不拷贝列表）、归档走唯一写路径、
 * 索引收敛由列表长度变化统一处理、`onStop` 回传位置。
 *
 * 页面内容见 [PhotoFlowComposeScreen]；归档动作固定使用 `ArchiveQuick.Other`
 * （与旧 `PhotoFlowActivity.onArchiveClick` 一致）。
 *
 * 入口（里程碑 9）：首页图片入口已指向本页（见 `MediaPlayLauncher` 与 manifest）；
 * 旧 `PhotoFlowActivity` 仅保留代码，待人工验证通过后随旧表现层一并删除。
 *
 * 仍待接入：多来源（`SourceId` 固定 Local）。
 */
class PhotoFlowComposeActivity : BasicFlowComposeActivity() {

    private val mediaParams = MediaPlayLauncher.params()

    private val currentIndex = mutableIntStateOf(0)

    /** 侧栏点击产生的跳转请求（[NoScrollRequest] 表示无）。 */
    private val scrollRequest = mutableIntStateOf(NoScrollRequest)

    /** 当前打开的整图预览（`null` = 未打开）。 */
    private var preview by mutableStateOf<PreviewParams?>(null)

    /** 已点击归档、等待列表投影移除的条目；移除后据此定位到下一张。 */
    private var pendingArchive by mutableStateOf<PendingArchive?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        mediaParams.onCreate(this, savedInstanceState)
        lifecycleScope.launch {
            MediaSource.of(mediaParams.visibility, MediaType.Image).prepare(
                context = this@PhotoFlowComposeActivity,
                sourceId = mediaParams.params.sourceId,
                folder = mediaParams.params.folder
            )
        }
    }

    override fun onStop() {
        super.onStop()
        mediaParams.onSelected(this, currentIndex.intValue)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        mediaParams.onSaveInstanceState(this, outState)
    }

    @Composable
    override fun ContentPanel() {
        val source = remember {
            MediaSource.of(mediaParams.visibility, MediaType.Image)
        }
        val photos = source.bySource(mediaParams.params.sourceId, mediaParams.params.folder)
        // 图片页固定走 Other 槽位归档；按钮图标按最终归档点配置的类目显示，
        // 与仓库页里给该仓库设置的图标保持一致。
        val archiveQuick by remember {
            derivedStateOf { ArchiveHelper.quickArchiveType(ArchiveQuick.Other) }
        }

        LaunchedEffect(photos.size) {
            val lastIndex = photos.lastIndex
            if (lastIndex < 0) {
                // 集合为空 → 关闭页面（Pager 给不了，必须由我们做）
                finish()
                return@LaunchedEffect
            }
            if (currentIndex.intValue > lastIndex) {
                currentIndex.intValue = lastIndex
            }
        }
        // 归档确认后等投影移除该项：移除瞬间定位到原位置的下一张（没有则停在最后一张）。
        // 只发跳转请求，不手工改列表。
        val archive = pendingArchive
        LaunchedEffect(photos, archive) {
            if (archive == null || photos.any { it.mediaId == archive.mediaId }) {
                return@LaunchedEffect
            }
            val lastIndex = photos.lastIndex
            if (lastIndex >= 0) {
                scrollRequest.intValue = archive.index.coerceAtMost(lastIndex)
            }
            pendingArchive = null
        }

        PhotoFlowComposeScreen(
            items = photos,
            initialIndex = mediaParams.currentPosition,
            // 与旧实现一致：归档按钮的显隐由「快速归档」偏好决定
            isArchiveEnabled = Preferences.isQuickArchiveEnable.get() &&
                MediaBackends.archiver(mediaParams.params.sourceId) != null,
            archiveIcon = archiveQuick.archiveIcon,
            scrollToIndex = scrollRequest.intValue,
            onScrollRequestHandled = { scrollRequest.intValue = NoScrollRequest },
            onIndexChanged = { index ->
                currentIndex.intValue = index
                mediaParams.onSelected(this, index)
            },
            onArchiveClick = { media -> archive(media) },
            // 预览交给 overlay 层：它位于脚手架之外，可覆盖侧栏且独占触摸。
            // 这里保存的是「读取函数」而非矩形快照——转屏不会重建本 Activity，
            // 预览层在组合期重新读取即可拿到新方向下的 item 矩形。
            onPreview = { media, ratio, originProvider ->
                preview = PreviewParams(
                    data = media.imageModel,
                    uri = media.uri,
                    ratio = ratio,
                    originProvider = originProvider
                )
            }
        )
    }

    /**
     * 整图预览浮层（[BasicFlowComposeActivity.Overlay]）。
     *
     * 位于脚手架**之外**、铺满整屏：因此不会被侧栏让位收窄，触摸也不会漏给侧栏。
     * 进出场动画的几何由列表回传的「源 item 完整矩形」推导，详见 [FlowPhotoPreview]。
     */
    @Composable
    override fun Overlay() {
        val params = preview ?: return
        // 本地图片：沿用 SubsamplingScaleImageView（支持双指缩放 / 瓦片解码）。
        // 远程图片：该 View 不支持带鉴权头的 HTTP 读取，退化为 Glide 整屏预览（无缩放）。
        if (SchemeDataSource.isLocalScheme(params.uri)) {
            FlowPhotoPreview(
                uri = params.uri,
                ratio = params.ratio,
                // 组合期读取：item 在新方向下重新布局后，这里会拿到最新矩形并驱动预览层重组
                origin = params.originProvider(),
                onDismiss = { preview = null }
            )
        } else {
            RemotePhotoPreview(
                data = params.data,
                onDismiss = { preview = null }
            )
        }
    }

    /** 整图预览的启动参数（源 item 的显示比例与完整矩形读取函数）。 */
    private data class PreviewParams(
        /** 交给 Glide 的加载模型（本地为 Uri，远程为带鉴权头的 RemoteImage）。 */
        val data: Any?,
        val uri: Uri,
        /** 源 item 的显示比例；`null` = 元数据未就绪（预览层退化为纯淡入）。 */
        val ratio: Float?,
        /** 读取源 item **当前**在根坐标系中的完整矩形（可能部分在屏幕外，不做裁剪）。 */
        val originProvider: () -> Rect
    )

    /** 侧栏内容：与主内容区读同一个 `MediaSource` 投影，选中项取自 [currentIndex]。 */
    @Composable
    override fun SidePanel() {
        val source = remember {
            MediaSource.of(mediaParams.visibility, MediaType.Image)
        }
        FlowSidePanel(
            items = source.bySource(mediaParams.params.sourceId, mediaParams.params.folder),
            selectedIndex = currentIndex.intValue,
            onItemClick = { index -> scrollRequest.intValue = index }
        )
    }

    private fun archive(media: LMedia) {
        val index = MediaSource.of(mediaParams.visibility, MediaType.Image)
            .bySource(mediaParams.params.sourceId, mediaParams.params.folder)
            .indexOfFirst { it.mediaId == media.mediaId }
        if (index >= 0) {
            pendingArchive = PendingArchive(media.mediaId, index)
        }
        lifecycleScope.launch {
            ArchiveHelper.remove(
                context = this@PhotoFlowComposeActivity,
                item = media,
                sourceId = mediaParams.params.sourceId,
                quick = ArchiveQuick.Other,
                visibility = mediaParams.visibility
            ) {}
        }
    }

    /** 归档请求快照：条目身份 + 点击时在列表中的位置。 */
    private data class PendingArchive(val mediaId: String, val index: Int)
}

/** 无跳转请求。 */
private const val NoScrollRequest = -1

/**
 * 远程图片的整图预览（无缩放）。
 *
 * `SubsamplingScaleImageView` 只接受本地 URI（无法携带鉴权头），因此远程图片退化为
 * Glide 整屏预览：双击 / 双指缩放不支持，但浏览、返回与本地一致。
 */
@Composable
private fun RemotePhotoPreview(data: Any?, onDismiss: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(onClick = onDismiss)
    ) {
        MediaImage(
            data = data,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize()
        )
    }
}
