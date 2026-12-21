package com.nexus.studio.timeline

import com.nexus.studio.core.common.FrameRate
import com.nexus.studio.core.common.TimeRange
import com.nexus.studio.core.common.TimeUs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SnappingTest {

    private fun ms(v: Long) = TimeUs.fromMillis(v)

    private val timeline = Timeline(
        FrameRate.FPS_30,
        listOf(
            Track(
                "v1",
                TrackType.VIDEO,
                listOf(
                    Clip("a", "x", TimeRange(ms(1000), ms(3000))),
                    Clip("b", "x", TimeRange(ms(5000), ms(7000))),
                ),
            ),
        ),
    )

    @Test
    fun `los puntos incluyen cero bordes y extras sin el clip excluido`() {
        val all = Snapping.points(timeline, extra = listOf(ms(4000)))
        assertEquals(listOf(0L, 1000L, 3000L, 4000L, 5000L, 7000L), all.map { it.toMillis() })
        val without = Snapping.points(timeline, excludingClipId = "a")
        assertEquals(listOf(0L, 5000L, 7000L), without.map { it.toMillis() })
    }

    @Test
    fun `se pega al punto mas cercano dentro del umbral`() {
        val pts = Snapping.points(timeline)
        val r = Snapping.snap(ms(3040), pts, ms(100))
        assertEquals(ms(3000), r.time)
        assertEquals(ms(3000), r.snappedTo)
        val far = Snapping.snap(ms(4000), pts, ms(100))
        assertEquals(ms(4000), far.time)
        assertNull(far.snappedTo)
    }

    @Test
    fun `al arrastrar un clip tambien se pega su final`() {
        val pts = Snapping.points(timeline, excludingClipId = "a")
        // Clip de 2 s: su final (3050 + ... ) quedaría en 5030 -> se pega a 5000, inicio 3000.
        val r = Snapping.snapMove(ms(3030), ms(2000), pts, ms(100))
        assertEquals(ms(3000), r.time)
        assertEquals(ms(5000), r.snappedTo)
        val none = Snapping.snapMove(ms(3500), ms(500), pts, ms(100))
        assertEquals(ms(3500), none.time)
        assertNull(none.snappedTo)
    }
}
