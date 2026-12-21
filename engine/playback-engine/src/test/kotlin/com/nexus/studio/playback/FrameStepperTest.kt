package com.nexus.studio.playback

import com.nexus.studio.core.common.FrameRate
import com.nexus.studio.core.common.TimeUs
import org.junit.Assert.assertEquals
import org.junit.Test

class FrameStepperTest {

    private val stepper30 = FrameStepper(FrameRate.FPS_30, TimeUs.fromSeconds(10))

    @Test
    fun `avanzar y retroceder un fotograma desde el inicio exacto`() {
        val frame10 = FrameRate.FPS_30.frameToTime(10)
        assertEquals(FrameRate.FPS_30.frameToTime(11), stepper30.step(frame10, forward = true))
        assertEquals(FrameRate.FPS_30.frameToTime(9), stepper30.step(frame10, forward = false))
    }

    @Test
    fun `desde la mitad de un fotograma avanza al siguiente inicio`() {
        val mid = TimeUs(FrameRate.FPS_30.frameToTime(10).value + 10_000)
        assertEquals(FrameRate.FPS_30.frameToTime(11), stepper30.step(mid, forward = true))
    }

    @Test
    fun `no baja del primer fotograma`() {
        assertEquals(TimeUs.ZERO, stepper30.step(TimeUs.ZERO, forward = false))
    }

    @Test
    fun `no pasa del ultimo fotograma`() {
        val last = FrameRate.FPS_30.timeToFrame(TimeUs(TimeUs.fromSeconds(10).value - 1))
        assertEquals(299L, last)
        val lastStart = FrameRate.FPS_30.frameToTime(last)
        assertEquals(lastStart, stepper30.step(lastStart, forward = true))
        assertEquals(lastStart, stepper30.step(TimeUs.fromSeconds(10), forward = true))
    }

    @Test
    fun `con 29,97 cada paso cae en un fotograma distinto`() {
        val stepper = FrameStepper(FrameRate.FPS_29_97, TimeUs.fromSeconds(60))
        var position = TimeUs.ZERO
        repeat(100) { expected ->
            position = stepper.step(position, forward = true)
            assertEquals((expected + 1).toLong(), FrameRate.FPS_29_97.timeToFrame(position))
        }
    }

    @Test
    fun `una duracion cero no rompe el calculo`() {
        val stepper = FrameStepper(FrameRate.FPS_30, TimeUs.ZERO)
        assertEquals(TimeUs.ZERO, stepper.step(TimeUs.ZERO, forward = true))
        assertEquals(TimeUs.ZERO, stepper.step(TimeUs.ZERO, forward = false))
    }
}
