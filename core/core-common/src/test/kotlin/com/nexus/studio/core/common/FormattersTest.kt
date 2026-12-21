package com.nexus.studio.core.common

import org.junit.Assert.assertEquals
import org.junit.Test

class FormattersTest {

    @Test
    fun `duracion corta`() {
        assertEquals("0:00", Formatters.duration(TimeUs.ZERO))
        assertEquals("0:07", Formatters.duration(TimeUs.fromSeconds(7)))
        assertEquals("12:03", Formatters.duration(TimeUs.fromSeconds(12 * 60 + 3)))
        assertEquals("1:02:03", Formatters.duration(TimeUs.fromSeconds(3600 + 2 * 60 + 3)))
        assertEquals("0:00", Formatters.duration(TimeUs(-5)))
    }

    @Test
    fun `reloj con milisegundos`() {
        assertEquals("00:00.000", Formatters.clock(TimeUs.ZERO))
        assertEquals("00:03.456", Formatters.clock(TimeUs(3_456_789)))
        assertEquals("1:02:03.004", Formatters.clock(TimeUs(3_723_004_000)))
    }

    @Test
    fun `tamaños de archivo`() {
        assertEquals("512 B", Formatters.bytes(512))
        assertEquals("1,5 KB", Formatters.bytes(1536))
        assertEquals("12,3 MB", Formatters.bytes((12.3 * 1024 * 1024).toLong()))
        assertEquals("1,25 GB", Formatters.bytes((1.25 * 1024 * 1024 * 1024).toLong()))
    }

    @Test
    fun `tasa de fotogramas`() {
        assertEquals("30 fps", Formatters.frameRate(FrameRate.FPS_30))
        assertEquals("29,97 fps", Formatters.frameRate(FrameRate.FPS_29_97))
    }

    @Test
    fun `tiempo relativo`() {
        val now = 10_000_000_000L
        assertEquals("hace un momento", Formatters.relative(now - 30_000, now))
        assertEquals("hace 5 min", Formatters.relative(now - 5 * 60_000, now))
        assertEquals("hace 3 h", Formatters.relative(now - 3 * 3_600_000L, now))
        assertEquals("hace 2 d", Formatters.relative(now - 2 * 86_400_000L, now))
        assertEquals("hace 4 meses", Formatters.relative(now - 125 * 86_400_000L, now))
        assertEquals("hace un momento", Formatters.relative(now + 5_000, now))
    }
}
