package com.nexus.studio.playback

import com.nexus.studio.core.common.FrameRate
import com.nexus.studio.core.common.TimeRange
import com.nexus.studio.core.common.TimeUs
import com.nexus.studio.timeline.Clip
import com.nexus.studio.timeline.Timeline
import com.nexus.studio.timeline.Track
import com.nexus.studio.timeline.TrackType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistTest {

    private val resolver = AssetResolver { id -> if (id == "perdido") null else "content://media/$id" }

    private fun us(seconds: Double) = TimeUs((seconds * 1_000_000).toLong())

    private fun clip(id: String, asset: String?, start: Double, end: Double, sourceStart: Double = 0.0) =
        Clip(id, asset, TimeRange(us(start), us(end)), us(sourceStart))

    private fun timeline(vararg tracks: Track) = Timeline(FrameRate.FPS_30, tracks.toList())

    @Test
    fun `se reproduce la pista de video con los clips ordenados por inicio`() {
        val tl = timeline(
            Track("v1", TrackType.VIDEO, listOf(clip("b", "A2", 5.0, 8.0), clip("a", "A1", 0.0, 5.0))),
        )
        val playlist = PlaylistBuilder.build(tl, resolver)
        assertEquals(listOf("a", "b"), playlist.items.map { it.clipId })
        assertEquals(us(8.0), playlist.duration)
    }

    @Test
    fun `los clips sin archivo, vacios o solapados se omiten`() {
        val tl = timeline(
            Track(
                "v1", TrackType.VIDEO,
                listOf(
                    clip("ok", "A1", 0.0, 5.0),
                    clip("texto", null, 0.0, 5.0),
                    clip("perdido", "perdido", 5.0, 6.0),
                    clip("vacio", "A1", 6.0, 6.0),
                    clip("solapa", "A1", 4.0, 9.0),
                    clip("ok2", "A1", 5.0, 7.0),
                ),
            ),
        )
        assertEquals(listOf("ok", "ok2"), PlaylistBuilder.build(tl, resolver).items.map { it.clipId })
    }

    @Test
    fun `una pista oculta no se reproduce y se pasa a la siguiente`() {
        val tl = timeline(
            Track("v1", TrackType.VIDEO, listOf(clip("a", "A1", 0.0, 5.0)), hidden = true),
            Track("v2", TrackType.VIDEO, listOf(clip("b", "A2", 0.0, 3.0))),
        )
        assertEquals(listOf("b"), PlaylistBuilder.build(tl, resolver).items.map { it.clipId })
    }

    @Test
    fun `sin video se usa la primera pista de audio que no este silenciada`() {
        val tl = timeline(
            Track("v1", TrackType.VIDEO),
            Track("a1", TrackType.AUDIO, listOf(clip("m", "A1", 0.0, 5.0)), muted = true),
            Track("a2", TrackType.AUDIO, listOf(clip("n", "A2", 0.0, 4.0))),
        )
        assertEquals(listOf("n"), PlaylistBuilder.build(tl, resolver).items.map { it.clipId })
    }

    @Test
    fun `una linea de tiempo vacia da una lista vacia`() {
        val playlist = PlaylistBuilder.build(timeline(Track("v1", TrackType.VIDEO)), resolver)
        assertTrue(playlist.items.isEmpty())
        assertEquals(TimeUs.ZERO, playlist.duration)
        assertNull(playlist.locate(TimeUs.ZERO))
    }

    @Test
    fun `el recorte se redondea hacia fuera y guarda el sobrante`() {
        val item = PlaylistItem("c", "A1", "u", TimeUs(0), TimeUs(2_500_400), TimeUs(1_000_000))
        assertEquals(2_500L, item.startMs)
        assertEquals(3_501L, item.endMs)
        assertEquals(400L, item.leadUs)
        assertEquals(1_001L, item.windowMs)
    }

    @Test
    fun `ida y vuelta entre linea de tiempo y reproductor`() {
        val tl = timeline(
            Track("v1", TrackType.VIDEO, listOf(clip("a", "A1", 0.0, 5.0, sourceStart = 2.0), clip("b", "A2", 5.0, 8.0))),
        )
        val playlist = PlaylistBuilder.build(tl, resolver)

        // 3 s dentro del primer clip -> 3000 ms desde el inicio de su ventana.
        val location = playlist.locate(us(3.0))!!
        assertEquals(PlaylistLocation(0, 3_000), location)
        assertEquals(us(3.0), playlist.toTimelineTime(0, 3_000))

        // 1 s dentro del segundo clip.
        val second = playlist.locate(us(6.0))!!
        assertEquals(PlaylistLocation(1, 1_000), second)
        assertEquals(us(6.0), playlist.toTimelineTime(1, 1_000))
    }

    @Test
    fun `un hueco salta al inicio del siguiente clip`() {
        val tl = timeline(
            Track("v1", TrackType.VIDEO, listOf(clip("a", "A1", 0.0, 2.0), clip("b", "A2", 5.0, 7.0))),
        )
        val playlist = PlaylistBuilder.build(tl, resolver)
        assertEquals(PlaylistLocation(1, 0), playlist.locate(us(3.0)))
    }

    @Test
    fun `antes del inicio y despues del final se ajusta a los extremos`() {
        val tl = timeline(Track("v1", TrackType.VIDEO, listOf(clip("a", "A1", 1.0, 3.0))))
        val playlist = PlaylistBuilder.build(tl, resolver)
        assertEquals(PlaylistLocation(0, 0), playlist.locate(TimeUs.ZERO))
        assertEquals(PlaylistLocation(0, 2_000), playlist.locate(us(10.0)))
    }

    @Test
    fun `la posicion del reproductor nunca se sale del clip`() {
        val tl = timeline(Track("v1", TrackType.VIDEO, listOf(clip("a", "A1", 0.0, 2.0))))
        val playlist = PlaylistBuilder.build(tl, resolver)
        assertEquals(us(2.0), playlist.toTimelineTime(0, 99_999))
        assertEquals(TimeUs.ZERO, playlist.toTimelineTime(0, -5))
    }
}
