package com.lollipop.mediaflow.page.flow.compose.control

import androidx.compose.ui.unit.Dp

/**
 * 滑块可滑动轨道的横轴几何。
 *
 * 波形与滑块共用此几何，保证波形左右端点与点击比例严格对齐进度条。
 */
data class SliderTrackGeometry(
    val left: Float,
    val length: Float
) {

    /** 将控件内横坐标映射到 0..1 进度。 */
    fun fractionOf(x: Float): Float {
        return ((x - left) / length).coerceIn(0F, 1F)
    }

    /** 将 0..1 进度映射到控件内横坐标。 */
    fun xOf(fraction: Float): Float {
        return left + fraction.coerceIn(0F, 1F) * length
    }
}

/**
 * 按默认态尺寸计算轨道几何（纯函数，供 JVM 单测覆盖）。
 *
 * 固定使用默认态尺寸，避免触摸态滑块变粗时波形横向伸缩；与改造前
 * `FlowProgressSlider.pointerInput` 内的计算逐值一致。
 */
fun sliderTrackGeometry(
    width: Float,
    defaultActive: Dp,
    defaultInactive: Dp,
    density: Float
): SliderTrackGeometry {
    val activePx = defaultActive.value * density
    val inactivePx = defaultInactive.value * density
    val decorationPx = (activePx + inactivePx) / 2F
    return SliderTrackGeometry(
        left = activePx / 2F,
        length = (width - decorationPx).coerceAtLeast(1F)
    )
}
