package com.nexus.studio.playback

import com.nexus.studio.core.common.FrameRate
import com.nexus.studio.core.common.TimeRange
import com.nexus.studio.core.common.TimeUs
import com.nexus.studio.timeline.Clip
import com.nexus.studio.timeline.Timeline
import com.nexus.studio.timeline.Track
import com.nexus.studio.timeline.TrackType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CompositionPlannerTest {

    private fun s(seconds: Long) = TimeUs.fromSeconds(seconds)

    private fun clip(id: String, from: Long, to: Long, asset: String = id, source: Long = 0) =
        Clip(id, asset, TimeRange(s(from), s(to)), s(source))

    private val assets = AssetResolver { "content://$it" }

    private fun plan(timeline: Timeline, at: Long, max: Int = 3) = CompositionPlanner.plan(timeline, assets, s(at), max)

    private fun timeline(vararg tracks: Track) = Timeline(FrameRate.FPS_30, tracks.toList())

    @Test
    fun `apila las capas y calcula el instante del original`() {
        val t = timeline(
            Track("v2", TrackType.VIDEO, listOf(clip("top", 2, 8))),
            Track("v1", TrackType.VIDEO, listOf(clip("bottom", 0, 10, source = 5))),
        )
        val cues = plan(t, 3).cues
        assertEquals(listOf("bottom", "top"), cues.map { it.clipId })
        assertEquals(s(8).value, cues[0].sourceUs)
        assertEquals(s(1).value, cues[1].sourceUs)
    }

    @Test
    fun `una pista oculta suena sin verse y una muda se ve sin sonar`() {
        val t = timeline(
            Track("v2", TrackType.VIDEO, listOf(clip("hidden", 0, 5)), hidden = true),
            Track("v1", TrackType.VIDEO, listOf(clip("muted", 0, 5)), muted = true),
            Track("a1", TrackType.AUDIO, listOf(clip("off", 0, 5)), muted = true),
        )
        val cues = plan(t, 1).cues
        assertEquals(setOf("muted", "hidden"), cues.map { it.clipId }.toSet())
        assertFalse(cues.first { it.clipId == "hidden" }.visual)
        assertFalse(cues.first { it.clipId == "muted" }.audible)
    }

    @Test
    fun `al pasar el limite se omiten las de abajo`() {
        val t = timeline(*(4 downTo 1).map { Track("v$it", TrackType.VIDEO, listOf(clip("c$it", 0, 5))) }.toTypedArray())
        val result = plan(t, 1, max = 3)
        assertEquals(1, result.droppedLayers)
        assertEquals(listOf("c2", "c3", "c4"), result.cues.map { it.clipId })
    }

    @Test
    fun `precarga lo que viene salvo que sea la continuacion del mismo archivo`() {
        val other = timeline(Track("v1", TrackType.VIDEO, listOf(clip("a", 0, 5), clip("b", 5, 9))))
        val cues = plan(other, 4).cues
        assertEquals(listOf("a", "b"), cues.map { it.clipId })
        assertFalse(cues[1].active)

        val split = timeline(Track("v1", TrackType.VIDEO, listOf(clip("a", 0, 5, "x"), clip("b", 5, 9, "x", source = 5))))
        assertEquals(listOf("a"), plan(split, 4).cues.map { it.clipId })
    }

    @Test
    fun `reutiliza el reproductor que ya tiene el archivo`() {
        val t = timeline(Track("v1", TrackType.VIDEO, listOf(clip("b", 5, 9, "x", source = 5))))
        val slots = listOf(
            SlotState("otro", "content://y", 0, visual = true),
            SlotState("a", "content://x", s(5).value, visual = true),
        )
        assertEquals(listOf(1), SlotAssigner.assign(slots, plan(t, 5).cues))
        assertTrue(SlotAssigner.assign(emptyList(), plan(t, 5).cues).single() == null)
    }

    @Test
    fun `el reloj avanza con la velocidad, espera y no pasa del final`() {
        val clock = TransportClock()
        clock.advance(0, 2f, 10_000_000)
        assertEquals(2_000_000L, clock.advance(1_000_000_000, 2f, 10_000_000))
        assertEquals(2_000_000L, clock.advance(2_000_000_000, 2f, 10_000_000, hold = true))
        assertEquals(10_000_000L, clock.advance(60_000_000_000, 2f, 10_000_000))
    }
}
