package com.lollipop.mediaflow.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lollipop.mediaflow.ui.theme.currentThemeColor

/**
 * 远程文件夹卡片：与媒体卡片同宽、同圆角、同内边距，1:1，中央为文件夹图标 + 名称。
 *
 * 之所以 1:1：文件夹没有封面，按媒体比例排会让同一行高矮不齐；方形块与图标最稳定。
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
            .background(themeColor.buttonMask)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Folder,
                contentDescription = null,
                tint = themeColor.buttonText,
                modifier = Modifier.size(FolderIconSize)
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = name,
                color = themeColor.buttonText,
                style = plainTextStyle(12.sp),
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** 与媒体卡片一致的外边距。 */
private val FolderCardPadding = 4.dp

private val FolderIconSize = 34.dp
