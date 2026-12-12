package com.lollipop.mediaflow.ui.home

import androidx.annotation.DrawableRes
import com.lollipop.mediaflow.R
import com.lollipop.mediaflow.data.common.MediaSort

/**
 * 排序方式对应的图标（本地标题行与远程详情页共用）。
 */
@DrawableRes
fun sortIconRes(sort: MediaSort): Int {
    return when (sort) {
        MediaSort.DateDesc -> R.drawable.clock_arrow_down_24
        MediaSort.DateAsc -> R.drawable.clock_arrow_up_24
        MediaSort.NameDesc -> R.drawable.text_arrow_down_24
        MediaSort.NameAsc -> R.drawable.text_arrow_up_24
        MediaSort.Random -> R.drawable.shuffle_24
    }
}
