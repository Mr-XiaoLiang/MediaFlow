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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.lollipop.mediaflow.ui.theme.currentThemeColor

/**
 * 远程文件夹卡片。
 *
 * 与媒体卡片保持同一套视觉：同宽、同圆角（12dp）、同内边距（4dp）、1:1；
 * 中央是文件夹图标，**名称以角标形式贴在右下角**（与媒体卡片的名称角标同款），
 * 因此深色模式下随主题自动切换，不需要单独配色。
 */
@Composable
fun RemoteFolderCard(
    name: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val themeColor = currentThemeColor()
    Box(
        modifier = modifier
            .padding(FolderCardPadding)
            .fillMaxWidth()
            .aspectRatio(1F)
            .clip(RoundedCornerShape(12.dp))
            // 用设置卡片同款底色：深色模式下 buttonMask 接近纯黑，会让文件夹卡片「消失」。
            .background(themeColor.preferencesGroup)
            .clickable(onClick = onClick)
    ) {
        Icon(
            imageVector = Icons.Filled.Folder,
            contentDescription = null,
            tint = themeColor.buttonText,
            modifier = Modifier
                .align(Alignment.Center)
                .size(CardPlaceholderIconSize)
        )
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Bottom,
            horizontalAlignment = Alignment.End
        ) {
            // 不给 fillMaxWidth：角标按内容宽度自适应（与体积 / 时长角标一致），
            // 名称过长时才在卡片宽度内换行，最多 2 行。
            MediaCardTag(
                text = name,
                maxLines = 2
            )
        }
    }
}

/** 与媒体卡片一致的外边距。 */
private val FolderCardPadding = 4.dp

