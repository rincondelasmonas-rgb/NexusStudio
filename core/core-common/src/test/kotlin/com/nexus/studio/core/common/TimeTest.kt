package com.nexus.studio.core.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TimeTest {

    @Test
    fun `suma y resta de microsegundos`() {
        assertEquals(TimeUs(1_500L), TimeUs(1_000L) + TimeUs(500L))
        assertEquals(TimeUs(500L), TimeUs(1_000L) - TimeUs(500L))
    }

    @Test
    fun `conversion a milisegundos redondea hacia abajo`() {
        assertEquals(1L, TimeUs(1_999L).toMillis())
        assertEquals(2_000_000L, TimeUs.fromSeconds(2).value)
    }

    @Test(expected = ArithmeticException::class)
    fun `un desbordamiento lanza excepcion en vez de dar un resultado falso`() {
        TimeUs(Long.MAX_VALUE) + TimeUs(1L)
    }

    @Test
    fun `el rango incluye el inicio y excluye el final`() {
        val range = TimeRange(TimeUs(10), TimeUs(20))
        assertTrue(TimeUs(10) in range)
        assertTrue(TimeUs(19) in range)
        assertFalse(TimeUs(20) in range)
        assertEquals(TimeUs(10), range.duration)
    }

    @Test
    fun `rangos contiguos no se solapan pero los que se cruzan si`() {
        val a = TimeRange(TimeUs(0), TimeUs(10))
        val b = TimeRange(TimeUs(10), TimeUs(20))
        val c = TimeRange(TimeUs(5), TimeUs(15))
        assertFalse(a.overlaps(b))
        assertTrue(a.overlaps(c))
        assertTrue(b.overlaps(c))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `un rango con final antes del inicio se rechaza`() {
        TimeRange(TimeUs(5), TimeUs(4))
    }
}
