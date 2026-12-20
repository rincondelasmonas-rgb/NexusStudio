package com.nexus.studio.core.common

import org.junit.Assert.assertEquals
import org.junit.Test

class FrameRateTest {

    private val allRates = listOf(
        FrameRate.FPS_24,
        FrameRate.FPS_25,
        FrameRate.FPS_30,
        FrameRate.FPS_50,
        FrameRate.FPS_60,
        FrameRate.FPS_29_97,
        FrameRate.FPS_59_94,
    )

    @Test
    fun `ida y vuelta fotograma a tiempo a fotograma es exacta`() {
        for (rate in allRates) {
            for (frame in 0L..20_000L) {
                val time = rate.frameToTime(frame)
                assertEquals("$rate fotograma $frame", frame, rate.timeToFrame(time))
            }
        }
    }

    @Test
    fun `29,97 fps tiene 30 fotogramas en 1,001 segundos exactos`() {
        assertEquals(TimeUs(1_001_000L), FrameRate.FPS_29_97.frameToTime(30))
    }

    @Test
    fun `30 fps cae en el fotograma anterior un microsegundo antes del siguiente`() {
        val start = FrameRate.FPS_30.frameToTime(1)
        assertEquals(1L, FrameRate.FPS_30.timeToFrame(start))
        assertEquals(0L, FrameRate.FPS_30.timeToFrame(TimeUs(start.value - 1)))
    }

    @Test
    fun `una hora a 60 fps no acumula error`() {
        val oneHour = TimeUs.fromSeconds(3600)
        assertEquals(60L * 3600L, FrameRate.FPS_60.timeToFrame(oneHour))
        assertEquals(oneHour, FrameRate.FPS_60.frameToTime(60L * 3600L))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `una fraccion invalida se rechaza`() {
        FrameRate(0, 1)
    }
}
