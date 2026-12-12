package com.lollipop.mediaflow.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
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
 * - 标题：「协议名·别名」，点击进入详情页（根目录）；
 * - 条目：**先媒体、后文件夹**（顺序由 `RemoteRow.entries` 决定）；
 * - 状态：加载中 / 加载失败（可点重试）/ 空目录，只在没有条目时占位，不遮挡已有数据。
 */
@Composable
fun RemoteSourceRow(
    row: RemoteRow,
    modifier: Modifier = Modifier,
    showLabel: Boolean = false,
    showSize: Boolean = false,
    onTitleClick: () -> Unit,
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
            .padding(vertical = 4.dp)
    ) {
        Text(
            text = title,
            modifier = Modifier
                .clickable(onClick = onTitleClick)
                .padding(horizontal = 16.dp, vertical = 4.dp),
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
            val clickable = folder.error != null && !folder.isLoading
            Text(
                text = statusText,
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (clickable) Modifier.clickable(onClick = onRetry) else Modifier)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                color = themeColor.buttonText.copy(alpha = StatusTextAlpha),
                style = plainTextStyle(13.sp),
            )
            return@Column
        }
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 12.dp)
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
        }
    }
}

/** 远程来源行的固定卡片宽度（与详情页网格的最小列宽同一口径）。 */
private val RemoteCardWidth = 150.dp

/** 状态文本不透明度（弱化处理，不与内容抢视线）。 */
private const val StatusTextAlpha = 0.7F
