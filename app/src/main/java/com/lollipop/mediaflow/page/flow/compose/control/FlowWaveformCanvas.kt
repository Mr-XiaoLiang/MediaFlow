package com.lollipop.mediaflow.page.flow.compose.control

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.lollipop.mediaflow.playback.waveform.VolumeWaveformData
import com.lollipop.mediaflow.playback.waveform.WaveformRms
import kotlin.math.roundToInt

/**
 * 音量曲线图（纯展示，不处理任何手势）。
 *
 * 与 [FlowProgressSlider] 共用 [sliderTrackGeometry]，因此左右端点与进度条可滑动轨道严格对齐；
 * 独立 Canvas，不改变进度条的高度与绘制。未采集区间（`0xFF`）断开路径、不填充，
 * 静音自然贴底，不额外绘制静音标记。
 *
 * 交互统一由进度条承载，本组件不订阅指针事件、不消费触摸，避免两套手势并存带来的
 * 行为与维护不一致。
 */
@Composable
fun FlowWaveformCanvas(
    data: VolumeWaveformData?,
    style: FlowSliderStyle,
    baseColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val waveform = data ?: return@Canvas
        val geometry = sliderTrackGeometry(
            width = size.width,
            defaultActive = style.defaultSize.active,
            defaultInactive = style.defaultSize.inactive,
            density = density
        )
        val targetCount = (size.width / PointsPerPixel).roundToInt().coerceIn(200, 500)
        val points = WaveformRms.resample(waveform.values, targetCount)
        val topY = WaveformTopPadding.toPx()
        val baselineY = size.height - WaveformBottomPadding.toPx()
        val usableHeight = (baselineY - topY).coerceAtLeast(1F)
        val strokeWidth = WaveformStrokeWidth.toPx()
        val solidColor = baseColor.copy(alpha = 1F)
        val gradient = Brush.verticalGradient(
            colors = listOf(
                solidColor.copy(alpha = FillTopAlpha),
                solidColor.copy(alpha = 0F)
            ),
            startY = topY,
            endY = baselineY
        )

        fun yOf(volume: Int): Float {
            return baselineY - (volume.toFloat() / VolumeWaveformData.MAX_VOLUME) * usableHeight
        }

        fun xOf(index: Int): Float {
            return geometry.xOf(index.toFloat() / (points.lastIndex.coerceAtLeast(1)))
        }

        var cursor = 0
        while (cursor < points.size) {
            while (cursor < points.size && points[cursor] < 0) {
                cursor++
            }
            val start = cursor
            while (cursor < points.size && points[cursor] >= 0) {
                cursor++
            }
            val end = cursor
            if (end - start < 2) {
                continue
            }
            val strokePath = Path().apply {
                moveTo(xOf(start), yOf(points[start]))
                for (index in start + 1 until end) {
                    val x0 = xOf(index - 1)
                    val y0 = yOf(points[index - 1])
                    val x1 = xOf(index)
                    val y1 = yOf(points[index])
                    val midX = (x0 + x1) / 2F
                    cubicTo(midX, y0, midX, y1, x1, y1)
                }
            }
            val fillPath = Path().apply {
                addPath(strokePath)
                lineTo(xOf(end - 1), baselineY)
                lineTo(xOf(start), baselineY)
                close()
            }
            drawPath(fillPath, brush = gradient)
            drawPath(
                strokePath,
                color = solidColor.copy(alpha = StrokeAlpha),
                style = Stroke(width = strokeWidth)
            )
        }
    }
}

/** 每个采样点占用的像素宽度，结果钳制在 200..500 点。 */
private const val PointsPerPixel = 4F

/** 顶部与基线留白。 */
private val WaveformTopPadding = 2.dp
private val WaveformBottomPadding = 1.dp

/** 曲线描边宽度与透明度。 */
private val WaveformStrokeWidth = 1.75.dp
private const val StrokeAlpha = 0.9F

/** 渐变顶部透明度（底部过渡至 0）。 */
private const val FillTopAlpha = 0.65F
