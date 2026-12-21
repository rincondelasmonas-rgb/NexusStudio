package com.nexus.studio.rendering

import android.view.Surface
import com.nexus.studio.timeline.ClipTransform

/** Una capa de un fotograma: de qué entrada sale la imagen y cómo se coloca. */
data class RenderLayer(
    val inputId: Int,
    val sourceWidth: Int,
    val sourceHeight: Int,
    val transform: ClipTransform,
)

/** Todo lo necesario para componer un fotograma; las capas van de abajo hacia arriba. */
data class FrameGraph(
    val canvasWidth: Int,
    val canvasHeight: Int,
    val backgroundColor: Int,
    val layers: List<RenderLayer>,
)

/** Entrada de imagen: un decodificador escribe en [surface] y el compositor la usa como textura. */
class CompositorInput(val id: Int, val surface: Surface)

/**
 * Compone varias entradas de video en una superficie. La interfaz no sabe si
 * detrás hay OpenGL ES o, en el futuro, Vulkan. Se llama desde el hilo principal.
 */
interface Compositor {
    /** Null si el hardware gráfico no está disponible. */
    fun createInput(): CompositorInput?

    fun releaseInput(id: Int)

    /** Olvida la última imagen de una entrada (cambia de archivo). */
    fun clearInput(id: Int)

    /** Dónde se dibuja. Al pasar null se espera a que la superficie quede libre. */
    fun setOutput(surface: Surface?)

    /** Guarda la descripción del fotograma actual y lo dibuja. */
    fun submit(graph: FrameGraph)

    /** Vuelve a dibujar (por ejemplo al cambiar el tamaño de la superficie). */
    fun redraw()

    fun release()
}
