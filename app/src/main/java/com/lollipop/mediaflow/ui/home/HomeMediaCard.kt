package com.lollipop.mediaflow.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.lollipop.mediaflow.R
import com.lollipop.mediaflow.data.LMedia
import com.lollipop.mediaflow.data.local.MediaInfo
import com.lollipop.mediaflow.data.local.MediaType
import com.lollipop.mediaflow.data.sizeFormat
import com.lollipop.mediaflow.ui.image.MediaImage
import com.lollipop.mediaflow.ui.theme.currentThemeColor
import kotlin.math.roundToInt

/**
 * 首页媒体卡片：固定宽度卡片，宽高比由元数据决定（用于瀑布流错落展示）。
 * 复用 [LMedia.loadMetadata] 异步加载时长 / 尺寸，加载完成后自动重排。
 *
 * 角标统一位于**右下角、纵向堆叠**（时长 → 体积 → 名称）：
 * 小屏或窄卡片上横向并排会互相挤压，导致文字被裁。
 */

/** 时长标签字体，对齐 View 版 item_media_staggered.xml 的 `@font/roboto_medium`。 */
private val DurationFontFamily = FontFamily(
    Font(R.font.roboto_medium, FontWeight.Medium)
)

/** 卡片四周的内边距：封面实际显示区域 = 列宽 - 2 × 本值。 */
private val CardPadding = 4.dp

/** 无封面（远程视频）与文件夹卡片共用的占位图标尺寸，保证两类卡片同一视觉量级。 */
internal val CardPlaceholderIconSize = 56.dp
private val VideoPlaceholderCornerRadius = 16.dp

@Composable
fun HomeMediaCard(
    media: LMedia,
    /**
     * 卡片所在列的宽度（像素）。
     *
     * 用来把封面的**解码尺寸钉死**（见 [thumbnailSizeFor]）。尺寸会参与 Glide 的缓存 key
     * （`EngineKey` 含 width/height），若让 Glide 从 Compose 布局推断，尺寸一旦波动就会反复加载、
     * 缓存不命中——这与旧 View 版 `CoverLoader` 显式 `override(viewWidth, viewHeight)` 是同一考虑。
     */
    slotWidthPx: Int,
    modifier: Modifier = Modifier,
    showLabel: Boolean = false,
    /** 是否显示体积角标（由页面读取偏好后传入，本地与远程一致）。 */
    showSize: Boolean = false,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    var metadata by remember(media) {
        mutableStateOf((media as? MediaInfo.File)?.metadata)
    }
    DisposableEffect(media) {
        media.loadMetadata(context) { result ->
            metadata = result
        }
        onDispose { }
    }

    val ratio = remember(metadata) {
        val width = (metadata?.width ?: 1).coerceAtLeast(1)
        var height = (metadata?.height ?: 1).coerceAtLeast(1)
        if (height < width) {
            height = width
        }
        if (height * 9F / 16F > width) {
            height = (width / 9F * 16F).toInt()
        }
        width.toFloat() / height.toFloat()
    }

    val thumbnailSize = remember(slotWidthPx, ratio, density) {
        thumbnailSizeFor(slotWidthPx, ratio, density.density)
    }

    val duration = metadata?.durationFormat ?: ""
    val sizeText = remember(media.size) { media.sizeFormat }
    val themeColor = currentThemeColor()
    val imageModel = media.imageModel

    Box(
        modifier = modifier
            .padding(CardPadding)
            .fillMaxWidth()
            .aspectRatio(ratio)
            .clip(RoundedCornerShape(12.dp))
            .background(themeColor.buttonMask)
            .clickable(onClick = onClick)
    ) {
        if (imageModel != null) {
            MediaImage(
                data = imageModel,
                contentDescription = media.name,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                targetSize = thumbnailSize,
            )
        } else {
            // 无可用封面（远程视频）：用品牌前景图标占位，不发起加载。
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_launcher_foreground),
                    contentDescription = null,
                    // 与文件夹图标同一套不透明主题色，避免深浅色下出现「箭头更浅」。
                    tint = themeColor.buttonText,
                    modifier = Modifier
                        .size(CardPlaceholderIconSize)
                        // launcher 前景是方形矢量，裁成圆角后才与卡片风格一致。
                        .clip(RoundedCornerShape(VideoPlaceholderCornerRadius))
                )
            }
        }
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Bottom,
            horizontalAlignment = Alignment.End,
        ) {
            if (media.mediaType == MediaType.Video && duration.isNotEmpty()) {
                MediaCardTag(
                    text = duration,
                    fontFamily = DurationFontFamily,
                    fontWeight = FontWeight.Medium
                )
            }
            if (showSize && sizeText.isNotEmpty()) {
                MediaCardTag(text = sizeText)
            }
            if (showLabel) {
                MediaCardTag(
                    text = media.name,
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

/**
 * 由「列宽 + 展示宽高比」推出封面的解码尺寸（像素）。
 *
 * 宽高比与卡片一致，所以解出来的位图恰好贴合卡片：既不会多解（浪费内存），也不会少解（发虚）。
 * 上限夹逼（1440×3168）由 [`MediaImage`] 统一负责，这里只负责与展示比例对齐。
 */
private fun thumbnailSizeFor(slotWidthPx: Int, ratio: Float, density: Float): IntSize {
    val paddingPx = CardPadding.value * density
    val width = (slotWidthPx - paddingPx * 2F).roundToInt().coerceAtLeast(1)
    val height = (width / ratio).roundToInt().coerceAtLeast(1)
    return IntSize(width, height)
}
