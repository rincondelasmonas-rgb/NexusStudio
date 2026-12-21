package com.nexus.studio.core.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FrameRateApproximateTest {

    @Test
    fun `los valores NTSC se convierten a su fraccion exacta`() {
        assertEquals(FrameRate(24000, 1001), FrameRate.fromApproximate(23.976))
        assertEquals(FrameRate.FPS_29_97, FrameRate.fromApproximate(29.97))
        assertEquals(FrameRate.FPS_29_97, FrameRate.fromApproximate(29.970029970029971))
        assertEquals(FrameRate.FPS_59_94, FrameRate.fromApproximate(59.94))
    }

    @Test
    fun `los valores enteros quedan como enteros`() {
        assertEquals(FrameRate.FPS_24, FrameRate.fromApproximate(24.0))
        assertEquals(FrameRate.FPS_25, FrameRate.fromApproximate(25.0))
        assertEquals(FrameRate.FPS_30, FrameRate.fromApproximate(30.0))
        assertEquals(FrameRate.FPS_60, FrameRate.fromApproximate(60.0))
    }

    @Test
    fun `un valor casi entero se redondea`() {
        assertEquals(FrameRate.FPS_30, FrameRate.fromApproximate(30.2))
        assertEquals(FrameRate(31, 1), FrameRate.fromApproximate(30.6))
    }

    @Test
    fun `los valores inutilizables devuelven null`() {
        assertNull(FrameRate.fromApproximate(0.0))
        assertNull(FrameRate.fromApproximate(-5.0))
        assertNull(FrameRate.fromApproximate(Double.NaN))
        assertNull(FrameRate.fromApproximate(Double.POSITIVE_INFINITY))
        assertNull(FrameRate.fromApproximate(5000.0))
    }
}
