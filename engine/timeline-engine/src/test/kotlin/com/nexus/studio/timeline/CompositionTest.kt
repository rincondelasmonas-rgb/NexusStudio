package com.nexus.studio.timeline

import com.nexus.studio.core.common.FrameRate
import com.nexus.studio.core.common.TimeRange
import com.nexus.studio.core.common.TimeUs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class CompositionTest {

    private fun clip(id: String) = Clip(id, "asset", TimeRange(TimeUs.ZERO, TimeUs.fromSeconds(4)))

    private val base = Timeline(
        FrameRate.FPS_30,
        listOf(
            Track("v2", TrackType.VIDEO, listOf(clip("top"))),
            Track("v1", TrackType.VIDEO, listOf(clip("bottom"))),
            Track("a1", TrackType.AUDIO, listOf(clip("sound"))),
        ),
    )

    @Test
    fun `las capas van de abajo hacia arriba y se omiten las ocultas`() {
        assertEquals(listOf("bottom", "top"), base.videoLayersAt(TimeUs.ZERO).map { it.clip.id })
        val hidden = SetTrackFlags("v2", hidden = true).apply(base)
        assertEquals(listOf("bottom"), hidden.videoLayersAt(TimeUs.ZERO).map { it.clip.id })
        assertTrue(base.videoLayersAt(TimeUs.fromSeconds(4)).isEmpty())
    }

    @Test
    fun `ajustar rellenar y estirar en un lienzo horizontal`() {
        fun place(fit: FitMode) = LayerPlacement.of(1920f, 1080f, 1080, 1920, ClipTransform(fit = fit))
        assertEquals(540f, place(FitMode.FIT).halfHeight, 0.01f)
        assertEquals(303.75f, place(FitMode.FIT).halfWidth, 0.01f)
        assertEquals(960f, place(FitMode.FILL).halfWidth, 0.01f)
        assertEquals(960f, place(FitMode.STRETCH).halfWidth, 0.01f)
        assertEquals(540f, place(FitMode.STRETCH).halfHeight, 0.01f)
    }

    @Test
    fun `girar y tocar respetan el angulo`() {
        val p = LayerPlacement(100f, 100f, 50f, 10f, 90f)
        assertTrue(p.contains(100f, 145f))
        assertFalse(p.contains(145f, 100f))
        val corners = p.corners()
        assertEquals(110f, corners[0], 0.01f)
        assertEquals(50f, corners[1], 0.01f)
    }

    @Test
    fun `los valores fuera de rango se corrigen`() {
        val t = ClipTransform(scale = 100f, opacity = -1f, rotation = 540f, positionX = Float.NaN, crop = Crop(left = 0.8f, right = 0.8f))
            .sanitized()
        assertEquals(ClipTransform.MAX_SCALE, t.scale, 0f)
        assertEquals(0f, t.opacity, 0f)
        assertEquals(180f, t.rotation, 0f)
        assertEquals(0f, t.positionX, 0f)
        assertEquals(0.1f, t.crop.right, 0.001f)
    }

    @Test
    fun `transformar un clip se conserva al dividirlo`() {
        val transform = ClipTransform(scale = 0.5f)
        val edited = SetClipTransform("top", transform).apply(base)
        val split = SplitClip("top", TimeUs.fromSeconds(2), "right").apply(edited)
        assertEquals(transform, split.locate("right")!!.clip.transform)
    }

    @Test
    fun `no se transforma audio ni pistas bloqueadas`() {
        assertThrows(EditRejectedException::class.java) { SetClipTransform("sound", ClipTransform(scale = 2f)).apply(base) }
        val locked = SetTrackFlags("v2", locked = true).apply(base)
        assertThrows(EditRejectedException::class.java) { SetClipTransform("top", ClipTransform(scale = 2f)).apply(locked) }
    }

    @Test
    fun `reordenar pistas solo entre las del mismo tipo`() {
        val moved = ReorderTrack("v1", up = true).apply(base)
        assertEquals(listOf("v1", "v2", "a1"), moved.tracks.map { it.id })
        assertThrows(EditRejectedException::class.java) { ReorderTrack("v2", up = true).apply(base) }
        assertThrows(EditRejectedException::class.java) { ReorderTrack("v1", up = false).apply(base) }
    }

    @Test
    fun `los imanes centran y enderezan`() {
        assertEquals(0f, TransformSnapping.position(0.01f), 0f)
        assertEquals(0.1f, TransformSnapping.position(0.1f), 0f)
        assertEquals(90f, TransformSnapping.rotation(87f), 0f)
        assertEquals(45f, TransformSnapping.rotation(45f), 0f)
    }
}
