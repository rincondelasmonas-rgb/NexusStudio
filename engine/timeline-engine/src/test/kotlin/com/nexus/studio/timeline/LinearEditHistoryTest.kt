package com.nexus.studio.timeline

import com.nexus.studio.core.common.FrameRate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LinearEditHistoryTest {

    private class AddTrack(private val id: String) : EditCommand {
        override val label = "Añadir pista $id"
        override fun apply(timeline: Timeline): Timeline =
            timeline.copy(tracks = timeline.tracks + Track(id, TrackType.VIDEO))
    }

    private class DoNothing : EditCommand {
        override val label = "Nada"
        override fun apply(timeline: Timeline): Timeline = timeline
    }

    private fun newHistory(maxDepth: Int = 200) =
        LinearEditHistory(Timeline(FrameRate.FPS_30), maxDepth)

    @Test
    fun `ejecutar, deshacer y rehacer`() {
        val history = newHistory()
        history.execute(AddTrack("v1"))
        history.execute(AddTrack("v2"))
        assertEquals(2, history.timeline.tracks.size)

        history.undo()
        assertEquals(listOf("v1"), history.timeline.tracks.map { it.id })
        assertTrue(history.canRedo)

        history.redo()
        assertEquals(listOf("v1", "v2"), history.timeline.tracks.map { it.id })
        assertFalse(history.canRedo)
    }

    @Test
    fun `una edicion nueva despues de deshacer borra el rehacer`() {
        val history = newHistory()
        history.execute(AddTrack("v1"))
        history.undo()
        history.execute(AddTrack("v2"))
        assertFalse(history.canRedo)
    }

    @Test
    fun `un comando que no cambia nada no ensucia el historial`() {
        val history = newHistory()
        history.execute(DoNothing())
        assertFalse(history.canUndo)
    }

    @Test
    fun `una transaccion se deshace de una sola vez`() {
        val history = newHistory()
        history.execute(CompositeCommand("Dos pistas", listOf(AddTrack("a"), AddTrack("b"))))
        assertEquals(2, history.timeline.tracks.size)
        history.undo()
        assertEquals(0, history.timeline.tracks.size)
    }

    @Test
    fun `el historial respeta la profundidad maxima`() {
        val history = newHistory(maxDepth = 2)
        repeat(5) { history.execute(AddTrack("t$it")) }
        history.undo()
        history.undo()
        assertFalse(history.canUndo)
        assertEquals(3, history.timeline.tracks.size)
    }
}
