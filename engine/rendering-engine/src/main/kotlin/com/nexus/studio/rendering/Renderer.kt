package com.nexus.studio.rendering

import android.view.Surface
import com.nexus.studio.core.common.TimeUs
import com.nexus.studio.effects.Effect

/** Una capa visible en un instante dado, ya resuelta (sin keyframes pendientes). */
data class RenderLayer(
    val clipId: String,
    val opacity: Float = 1f,
    val effects: List<Effect> = emptyList(),
)

/** Lista ordenada de capas (de abajo hacia arriba) que forman un fotograma. */
data class FrameGraph(val layers: List<RenderLayer>)

/**
 * Compone y dibuja fotogramas. La interfaz no sabe si detrás hay OpenGL ES o,
 * en el futuro, Vulkan: se puede cambiar el motor sin tocar la interfaz de usuario.
 */
interface Renderer {
    fun renderFrame(graph: FrameGraph, time: TimeUs, target: Surface)
    fun release()
}
