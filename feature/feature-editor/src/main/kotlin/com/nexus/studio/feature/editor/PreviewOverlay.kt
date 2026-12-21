package com.nexus.studio.feature.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.nexus.studio.core.design.NexusColors
import com.nexus.studio.playback.PlaybackState
import com.nexus.studio.playback.VisibleLayer
import com.nexus.studio.timeline.ClipTransform
import com.nexus.studio.timeline.LayerPlacement
import com.nexus.studio.timeline.TransformSnapping
import com.nexus.studio.timeline.locate
import kotlin.math.abs
import kotlin.math.min

/** Dónde queda el lienzo dentro de la vista (igual que lo centra el compositor). */
private class CanvasMapping(viewWidth: Float, viewHeight: Float, val width: Float, val height: Float) {
    val scale = min(viewWidth / width, viewHeight / height)
    val left = (viewWidth - width * scale) / 2f
    val top = (viewHeight - height * scale) / 2f

    fun toCanvas(p: Offset) = Offset((p.x - left) / scale, (p.y - top) / scale)
    fun toView(x: Float, y: Float) = Offset(left + x * scale, top + y * scale)
}

/**
 * Capa táctil sobre la vista previa: tocar una imagen la selecciona; arrastrar
 * la seleccionada la mueve y con dos dedos se escala y gira. Muestra su marco
 * y las guías cuando queda centrada.
 */
@Composable
internal fun PreviewOverlay(
    state: EditorUiState,
    playback: PlaybackState,
    controller: EditorController,
    modifier: Modifier = Modifier,
) {
    val currentState by rememberUpdatedState(state)
    val currentPlayback by rememberUpdatedState(playback)

    fun placement(layer: VisibleLayer, mapping: CanvasMapping): LayerPlacement? {
        val transform = currentState.transformOf(layer.clipId) ?: return null
        return LayerPlacement.of(mapping.width, mapping.height, layer.sourceWidth, layer.sourceHeight, transform)
    }

    Canvas(
        modifier = modifier.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val canvasW = currentPlayback.videoWidth
                val canvasH = currentPlayback.videoHeight
                if (canvasW <= 0 || canvasH <= 0) return@awaitEachGesture
                val mapping = CanvasMapping(size.width.toFloat(), size.height.toFloat(), canvasW.toFloat(), canvasH.toFloat())
                val point = mapping.toCanvas(down.position)
                fun topmost() = currentPlayback.layers.lastOrNull { placement(it, mapping)?.contains(point.x, point.y) == true }

                val selected = currentPlayback.layers.firstOrNull { it.clipId == currentState.selectedClipId }
                val timeline = currentState.timeline
                val locked = selected != null && timeline?.locate(selected.clipId)?.track?.locked == true
                val grabbing = selected != null && !locked && placement(selected, mapping)?.contains(point.x, point.y) == true

                if (!grabbing) {
                    // Solo un toque: si se arrastra, la pantalla se desplaza como siempre.
                    if (waitForUpOrCancellation() != null) controller.selectClip(topmost()?.clipId)
                    return@awaitEachGesture
                }

                down.consume()
                val clipId = selected!!.clipId
                val start: ClipTransform = currentState.transformOf(clipId) ?: return@awaitEachGesture
                var pan = Offset.Zero
                var zoom = 1f
                var turn = 0f
                var moved = false
                do {
                    val event = awaitPointerEvent()
                    pan += event.calculatePan()
                    zoom *= event.calculateZoom()
                    turn += event.calculateRotation()
                    if (!moved) {
                        moved = pan.getDistance() > viewConfiguration.touchSlop || abs(zoom - 1f) > 0.03f || abs(turn) > 3f
                    }
                    if (moved) {
                        controller.previewTransform(
                            clipId,
                            start.copy(
                                positionX = TransformSnapping.position(start.positionX + pan.x / mapping.scale / mapping.width),
                                positionY = TransformSnapping.position(start.positionY + pan.y / mapping.scale / mapping.height),
                                scale = start.scale * zoom,
                                rotation = TransformSnapping.rotation(start.rotation + turn),
                            ),
                        )
                    }
                    event.changes.forEach { it.consume() }
                } while (event.changes.any { it.pressed })

                if (moved) controller.commitTransform() else controller.selectClip(topmost()?.clipId)
            }
        },
    ) {
        val canvasW = playback.videoWidth
        val canvasH = playback.videoHeight
        if (canvasW <= 0 || canvasH <= 0) return@Canvas
        val mapping = CanvasMapping(size.width, size.height, canvasW.toFloat(), canvasH.toFloat())
        val layer = playback.layers.firstOrNull { it.clipId == state.selectedClipId } ?: return@Canvas
        val transform = state.transformOf(layer.clipId) ?: return@Canvas
        val c = LayerPlacement.of(mapping.width, mapping.height, layer.sourceWidth, layer.sourceHeight, transform).corners()
        val points = List(4) { mapping.toView(c[it * 2], c[it * 2 + 1]) }
        val stroke = 2.dp.toPx()
        // Orden: arriba-izq, arriba-der, abajo-der, abajo-izq.
        listOf(0 to 1, 1 to 3, 3 to 2, 2 to 0).forEach { (a, b) ->
            drawLine(NexusColors.Accent, points[a], points[b], stroke)
        }
        points.forEach { drawCircle(NexusColors.OnSurface, 4.dp.toPx(), it) }

        if (state.draft != null) {
            if (transform.positionX == 0f) {
                drawLine(NexusColors.Warning, mapping.toView(mapping.width / 2, 0f), mapping.toView(mapping.width / 2, mapping.height), 1.dp.toPx())
            }
            if (transform.positionY == 0f) {
                drawLine(NexusColors.Warning, mapping.toView(0f, mapping.height / 2), mapping.toView(mapping.width, mapping.height / 2), 1.dp.toPx())
            }
        }
    }
}
