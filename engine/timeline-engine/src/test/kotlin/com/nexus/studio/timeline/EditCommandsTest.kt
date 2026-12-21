package com.nexus.studio.timeline

import com.nexus.studio.core.common.FrameRate
import com.nexus.studio.core.common.TimeRange
import com.nexus.studio.core.common.TimeUs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class EditCommandsTest {

    private fun s(seconds: Long) = TimeUs.fromSeconds(seconds)

    private fun clip(id: String, from: Long, to: Long, sourceStart: Long = 0) =
        Clip(id, "asset", TimeRange(s(from), s(to)), s(sourceStart))

    private fun base(vararg clips: Clip, locked: Boolean = false) = Timeline(
        FrameRate.FPS_30,
        listOf(
            Track("v1", TrackType.VIDEO, clips.toList(), locked = locked),
            Track("v2", TrackType.VIDEO),
            Track("a1", TrackType.AUDIO),
        ),
    )

    private fun rejected(block: () -> Unit) {
        try {
            block()
            fail("Debía rechazarse")
        } catch (e: EditRejectedException) {
            assertTrue(e.message!!.isNotBlank())
        }
    }

    private fun Timeline.clipById(id: String) = locate(id)!!.clip

    @Test
    fun `añadir clip lo ordena y respeta solapes`() {
        val t = base(clip("b", 5, 8))
        val r = AddClip("v1", clip("a", 0, 3)).apply(t)
        assertEquals(listOf("a", "b"), r.track("v1")!!.clips.map { it.id })
        assertTrue(r.validate().isEmpty())
        rejected { AddClip("v1", clip("c", 4, 6)).apply(t) }
        rejected { AddClip("v1", clip("b", 20, 22)).apply(t) }
        rejected { AddClip("zz", clip("c", 20, 22)).apply(t) }
        // Tocar el borde no es solapar.
        AddClip("v1", clip("c", 8, 9)).apply(t)
    }

    @Test
    fun `dividir conserva todo el material`() {
        val t = base(clip("a", 2, 10, sourceStart = 1))
        val r = SplitClip("a", s(5), "a2").apply(t)
        val left = r.clipById("a")
        val right = r.clipById("a2")
        assertEquals(TimeRange(s(2), s(5)), left.timelineRange)
        assertEquals(TimeRange(s(5), s(10)), right.timelineRange)
        assertEquals(s(1), left.sourceStart)
        // 1 s de origen + 3 s de la parte izquierda.
        assertEquals(s(4), right.sourceStart)
        assertEquals(s(8), left.timelineRange.duration + right.timelineRange.duration)
        assertTrue(r.validate().isEmpty())
    }

    @Test
    fun `dividir fuera del clip o en sus bordes se rechaza`() {
        val t = base(clip("a", 2, 10))
        rejected { SplitClip("a", s(2), "x").apply(t) }
        rejected { SplitClip("a", s(10), "x").apply(t) }
        rejected { SplitClip("a", s(11), "x").apply(t) }
        rejected { SplitClip("nope", s(5), "x").apply(t) }
    }

    @Test
    fun `borrar deja hueco y borrar con ripple lo cierra`() {
        val t = base(clip("a", 0, 2), clip("b", 2, 5), clip("c", 6, 8))
        val plain = DeleteClip("b").apply(t)
        assertEquals(s(6), plain.clipById("c").timelineRange.start)
        val ripple = DeleteClip("b", ripple = true).apply(t)
        assertEquals(TimeRange(s(3), s(5)), ripple.clipById("c").timelineRange)
        assertEquals(s(0), ripple.clipById("a").timelineRange.start)
        assertNull(ripple.locate("b"))
    }

    @Test
    fun `pista bloqueada rechaza cualquier edicion`() {
        val t = base(clip("a", 0, 4), locked = true)
        rejected { DeleteClip("a").apply(t) }
        rejected { SplitClip("a", s(2), "x").apply(t) }
        rejected { MoveClip("a", s(1)).apply(t) }
        rejected { TrimClip("a", TrimEdge.END, s(3)).apply(t) }
        rejected { AddClip("v1", clip("n", 5, 6)).apply(t) }
        rejected { RemoveTrack("v1").apply(t) }
    }

    @Test
    fun `mover dentro de la pista y entre pistas`() {
        val t = base(clip("a", 0, 2), clip("b", 4, 6))
        val moved = MoveClip("a", s(2)).apply(t)
        assertEquals(TimeRange(s(2), s(4)), moved.clipById("a").timelineRange)
        rejected { MoveClip("a", s(3)).apply(t) }
        rejected { MoveClip("a", TimeUs(-1)).apply(t) }
        val other = MoveClip("b", s(1), targetTrackId = "v2").apply(t)
        assertEquals("v2", other.locate("b")!!.track.id)
        assertEquals(listOf("a"), other.track("v1")!!.clips.map { it.id })
        // Un clip de vídeo no cabe en una pista de audio.
        rejected { MoveClip("a", s(0), targetTrackId = "a1").apply(t) }
    }

    @Test
    fun `mover a su propia posicion no cambia nada`() {
        val t = base(clip("a", 0, 2))
        assertEquals(t, MoveClip("a", s(0)).apply(t))
    }

    @Test
    fun `recortar el inicio avanza el punto de lectura`() {
        val t = base(clip("a", 2, 10, sourceStart = 0))
        val r = TrimClip("a", TrimEdge.START, s(4)).apply(t)
        val c = r.clipById("a")
        assertEquals(TimeRange(s(4), s(10)), c.timelineRange)
        assertEquals(s(2), c.sourceStart)
        // Lo que se ve en el instante 6 sigue siendo lo mismo: origen = 6 - 2 = 4 s antes y ahora.
        assertEquals(s(4), c.sourceStart + (s(6) - c.timelineRange.start))
        assertEquals(s(4), t.clipById("a").sourceStart + (s(6) - t.clipById("a").timelineRange.start))
    }

    @Test
    fun `recortar el inicio no puede pasar del material disponible`() {
        val t = base(clip("a", 5, 10, sourceStart = 1))
        // Alargar 2 s a la izquierda necesitaría origen -1 s.
        rejected { TrimClip("a", TrimEdge.START, s(3)).apply(t) }
        val ok = TrimClip("a", TrimEdge.START, s(4)).apply(t)
        assertEquals(TimeUs.ZERO, ok.clipById("a").sourceStart)
        rejected { TrimClip("a", TrimEdge.START, s(10)).apply(t) }
    }

    @Test
    fun `recortar el final respeta la duracion del original`() {
        val t = base(clip("a", 0, 4, sourceStart = 2))
        val shorter = TrimClip("a", TrimEdge.END, s(3), sourceDuration = s(10)).apply(t)
        assertEquals(s(3), shorter.clipById("a").timelineRange.end)
        // 2 s de origen + 8 s = 10 s: justo el límite.
        TrimClip("a", TrimEdge.END, s(8), sourceDuration = s(10)).apply(t)
        rejected { TrimClip("a", TrimEdge.END, s(9), sourceDuration = s(10)).apply(t) }
        rejected { TrimClip("a", TrimEdge.END, s(0), sourceDuration = s(10)).apply(t) }
    }

    @Test
    fun `recortar no puede invadir al vecino`() {
        val t = base(clip("a", 0, 2), clip("b", 3, 5))
        rejected { TrimClip("a", TrimEdge.END, s(4)).apply(t) }
        TrimClip("a", TrimEdge.END, s(3)).apply(t)
        rejected { TrimClip("b", TrimEdge.START, s(1)).apply(t) }
    }

    @Test
    fun `pistas se añaden quitan y ajustan`() {
        val t = base()
        val withNew = AddTrack(Track("v3", TrackType.VIDEO), index = 0).apply(t)
        assertEquals("v3", withNew.tracks.first().id)
        rejected { AddTrack(Track("v3", TrackType.VIDEO)).apply(withNew) }
        assertNull(RemoveTrack("v3").apply(withNew).track("v3"))
        val flags = SetTrackFlags("a1", muted = true).apply(t).track("a1")!!
        assertTrue(flags.muted)
        assertTrue(!flags.locked && !flags.hidden)
    }

    @Test
    fun `deshacer y rehacer una secuencia de ediciones`() {
        val history = LinearEditHistory(base(clip("a", 0, 10)))
        val original = history.timeline
        history.execute(SplitClip("a", s(4), "b"))
        history.execute(MoveClip("b", s(6)))
        history.execute(DeleteClip("a", ripple = false))
        assertEquals(listOf("b"), history.timeline.track("v1")!!.clips.map { it.id })
        history.undo()
        history.undo()
        history.undo()
        assertEquals(original, history.timeline)
        history.redo()
        history.redo()
        assertEquals(TimeRange(s(6), s(12)), history.timeline.clipById("b").timelineRange)
        assertTrue(history.timeline.validate().isEmpty())
    }

    @Test
    fun `una edicion rechazada no altera el historial`() {
        val history = LinearEditHistory(base(clip("a", 0, 4)))
        rejected { history.execute(SplitClip("a", s(9), "b")) }
        assertTrue(!history.canUndo)
    }

    @Test
    fun `validate detecta solapes e ids repetidos`() {
        val bad = Timeline(
            FrameRate.FPS_30,
            listOf(Track("v1", TrackType.VIDEO, listOf(clip("a", 0, 5), clip("a", 3, 8)))),
        )
        val problems = bad.validate()
        assertTrue(problems.any { "mismo id" in it })
        assertTrue(problems.any { "solapan" in it })
    }
}
