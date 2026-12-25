package com.lollipop.mediaflow.page.flow.compose.control

import org.junit.Assert.assertEquals
import org.junit.Test
import androidx.compose.ui.unit.dp

class FlowSliderGeometryTest {

    @Test
    fun geometry_matchesOriginalSliderFormula() {
        val density = 2.75F
        val width = 1000F
        val activePx = 4.dp.value * density
        val inactivePx = 2.dp.value * density
        val expectedLeft = activePx / 2F
        val expectedLength = width - (activePx + inactivePx) / 2F

        val geometry = sliderTrackGeometry(
            width = width,
            defaultActive = 4.dp,
            defaultInactive = 2.dp,
            density = density
        )
        assertEquals(expectedLeft, geometry.left, 0.0001F)
        assertEquals(expectedLength, geometry.length, 0.0001F)
    }

    @Test
    fun fractionAndX_areInverse() {
        val geometry = sliderTrackGeometry(800F, 4.dp, 2.dp, 2F)
        assertEquals(0F, geometry.fractionOf(-100F), 0.0001F)
        assertEquals(1F, geometry.fractionOf(1000F), 0.0001F)
        assertEquals(0.25F, geometry.fractionOf(geometry.xOf(0.25F)), 0.0001F)
        assertEquals(0.75F, geometry.fractionOf(geometry.xOf(0.75F)), 0.0001F)
    }
}
