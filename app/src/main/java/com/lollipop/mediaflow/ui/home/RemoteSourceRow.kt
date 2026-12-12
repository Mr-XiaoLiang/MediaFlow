package com.lollipop.mediaflow.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lollipop.mediaflow.R
import com.lollipop.mediaflow.data.RemoteRow
import com.lollipop.mediaflow.data.source.RemoteEntry
import com.lollipop.mediaflow.ui.theme.currentThemeColor

/**
 * 首页的一条远程来源行：标题 + 横向卡片列表。
 *
 * - 整行可点击：标题与行内空白都会进入详情页（根目录）；
 *   卡片各自消费点击（文件夹进入该目录、媒体进入详情页并自动播放）；
 * - 条目：**先媒体、后文件夹**（顺序由 `RemoteRow.entries` 决定）；
 * - 列表末尾有一枚竖直胶囊，提示可进入详情页；胶囊不设自己的点击，事件由整行接收；
 * - 状态：加载中 / 加载失败（可点重试）/ 空目录，只在没有条目时占位，不遮挡已有数据。
 */
@Composable
fun RemoteSourceRow(
    row: RemoteRow,
    modifier: Modifier = Modifier,
    showLabel: Boolean = false,
    showSize: Boolean = false,
    onRootClick: () -> Unit,
    onEntryClick: (RemoteEntry) -> Unit,
    onRetry: () -> Unit,
) {
    val density = LocalDensity.current
    val slotWidthPx = remember(density) { with(density) { RemoteCardWidth.roundToPx() } }
    val themeColor = currentThemeColor()
    val folder = row.folder.value
    val title = if (row.alias.isBlank()) {
        stringResource(row.protocolNameRes)
    } else {
        stringResource(row.protocolNameRes) + "·" + row.alias
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            // 点击区域 = 整行（含标题与卡片之间的空白）；卡片自身的 clickable 会先消费事件。
            // clickable 放在 padding 之前，让行内上下留白也属于点击范围。
            .clickable(onClick = onRootClick)
            .padding(vertical = 4.dp)
    ) {
        Text(
            text = title,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            color = themeColor.buttonText,
            style = plainTextStyle(16.sp),
            fontWeight = FontWeight.Bold,
        )
        if (row.entries.isEmpty()) {
            val statusText = when {
                folder.isLoading -> stringResource(R.string.remote_source_loading)
                folder.error != null -> stringResource(R.string.remote_source_load_failed)
                folder.version >= 0 -> stringResource(R.string.remote_source_empty_folder)
                else -> stringResource(R.string.remote_source_loading)
            }
            val retryable = folder.error != null && !folder.isLoading
            Text(
                text = statusText,
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (retryable) Modifier.clickable(onClick = onRetry) else Modifier)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                color = themeColor.buttonText.copy(alpha = StatusTextAlpha),
                style = plainTextStyle(13.sp),
            )
            return@Column
        }
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            // 左侧不额外留白：网格已给 4dp、卡片自身再给 4dp，
            // 与 Local 瀑布流第一列的 8dp 起始位置对齐；右侧保留边距。
            contentPadding = PaddingValues(start = 0.dp, end = 12.dp)
        ) {
            items(items = row.entries, key = { it.id }) { entry ->
                when (entry) {
                    is RemoteEntry.Folder -> RemoteFolderCard(
                        name = entry.name,
                        modifier = Modifier.width(RemoteCardWidth),
                        onClick = { onEntryClick(entry) }
                    )

                    is RemoteEntry.Media -> HomeMediaCard(
                        media = entry.media,
                        slotWidthPx = slotWidthPx,
                        modifier = Modifier.width(RemoteCardWidth),
                        showLabel = showLabel,
                        showSize = showSize,
                        onClick = { onEntryClick(entry) }
                    )
                }
            }
            item(key = "enter_detail") {
                EnterDetailCapsule()
            }
        }
    }
}

/**
 * 横向列表末尾的「进入详情页」提示胶囊。
 *
 * 刻意不挂 `clickable`：整行 `Column` 已经可点击，点击胶囊会由整行接收并打开根目录详情页。
 */
@Composable
private fun EnterDetailCapsule() {
    val themeColor = currentThemeColor()
    // 提示而非条目：底色比卡片淡一档，箭头也弱化。
    val backgroundAlpha = if (isSystemInDarkTheme()) DarkCapsuleAlpha else LightCapsuleAlpha
    Box(
        modifier = Modifier
            .height(RemoteCardWidth)
            .width(EnterDetailCapsuleWidth)
            .padding(4.dp)
            .clip(RoundedCornerShape(percent = 50))
            .background(themeColor.buttonText.copy(alpha = backgroundAlpha)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
            contentDescription = stringResource(R.string.remote_source_enter_detail),
            tint = themeColor.buttonText.copy(alpha = CapsuleIconAlpha),
            modifier = Modifier.size(24.dp)
        )
    }
}

/** 远程来源行的固定卡片宽度（与详情页网格的最小列宽同一口径）。 */
private val RemoteCardWidth = 150.dp

/** 提示胶囊宽度 = 普通卡片的一半；圆角 50% 让两端成半圆。 */
private val EnterDetailCapsuleWidth = RemoteCardWidth / 2

/** 胶囊底色与箭头的弱化系数：始终比卡片底色淡，避免被误认为一个条目。 */
private const val LightCapsuleAlpha = 0.05F
private const val DarkCapsuleAlpha = 0.14F
private const val CapsuleIconAlpha = 0.5F

/** 状态文本不透明度（弱化处理，不与内容抢视线）。 */
private const val StatusTextAlpha = 0.7F
