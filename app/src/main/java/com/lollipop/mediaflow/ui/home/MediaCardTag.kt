package com.lollipop.mediaflow.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lollipop.mediaflow.ui.theme.currentThemeColor

/**
 * 媒体 / 文件夹卡片上的角标（名称、时长、体积共用）。
 *
 * 统一走主题色（`buttonBackground` + `buttonText`），因此深色模式下自动跟随；
 * 字号用 11sp 的 TextView 度量，避免继承 BodyLarge 的 24sp 行高与 0.5sp 字距。
 */
@Composable
internal fun MediaCardTag(
    text: String,
    modifier: Modifier = Modifier,
    maxLines: Int = 1,
    fontFamily: FontFamily? = null,
    fontWeight: FontWeight? = null,
) {
    val themeColor = currentThemeColor()
    Text(
        text = text,
        modifier = modifier
            .padding(start = 3.dp, end = 3.dp, bottom = 3.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(themeColor.buttonBackground)
            .padding(horizontal = 4.dp, vertical = 2.dp),
        color = themeColor.buttonText,
        style = plainTextStyle(11.sp),
        fontFamily = fontFamily,
        fontWeight = fontWeight,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}
