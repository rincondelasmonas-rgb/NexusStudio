package com.nexus.studio.playback

import android.view.Surface
import com.nexus.studio.core.common.TimeUs
import com.nexus.studio.timeline.Timeline
import kotlinx.coroutines.flow.StateFlow

/** Calidad de la previsualización; permite adaptarse al hardware. */
enum class PreviewQuality(val label: String, val scale: Float) {
    FULL("Completa", 1f),
    HALF("Media", 0.5f),
    QUARTER("Baja", 0.25f),
}

enum class PlaybackStatus { IDLE, BUFFERING, READY, ENDED, ERROR }

data class PlaybackState(
    val isPlaying: Boolean = false,
    val position: TimeUs = TimeUs.ZERO,
    val duration: TimeUs = TimeUs.ZERO,
    val speed: Float = 1f,
    val quality: PreviewQuality = PreviewQuality.FULL,
    val status: PlaybackStatus = PlaybackStatus.IDLE,
    /** Tamaño del video en pantalla; 0 mientras no se conoce. */
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    /** Mensaje para el usuario si la reproducción falló. */
    val error: String? = null,
    /** Aviso no fatal (por ejemplo, demasiadas capas para este teléfono). */
    val warning: String? = null,
    /** Capas de imagen que se están mostrando, de abajo hacia arriba. */
    val layers: List<VisibleLayer> = emptyList(),
)

/** Una capa visible y el tamaño real de su imagen (0 mientras no se conoce). */
data class VisibleLayer(val clipId: String, val sourceWidth: Int, val sourceHeight: Int)

/** Tamaño del lienzo sobre el que se componen las capas. */
data class CanvasSize(val width: Int, val height: Int)

/** Traduce el id de un medio a la dirección de su archivo; el motor no conoce proyectos. */
fun interface AssetResolver {
    fun uriFor(assetId: String): String?
}

/**
 * Reproductor de la línea de tiempo. Todas las funciones se llaman desde el
 * hilo principal.
 *
 * Compone todas las capas de video visibles y hace sonar las pistas no
 * silenciadas. El volumen y la mezcla fina llegan en la Fase 6.
 */
interface PlaybackEngine {
    val state: StateFlow<PlaybackState>

    /**
     * Abre otra composición: pausa y vuelve al principio.
     * @param canvas tamaño del lienzo; null = el del primer video.
     */
    fun load(timeline: Timeline, assets: AssetResolver, canvas: CanvasSize? = null)

    /** Aplica cambios a la composición abierta conservando la posición. */
    fun update(timeline: Timeline)

    /** Dónde se dibuja el video. Null al destruirse la superficie. */
    fun setVideoSurface(surface: Surface?)

    /** La superficie cambió de tamaño: hay que volver a dibujar. */
    fun onSurfaceChanged()

    fun play()
    fun pause()
    fun seek(position: TimeUs)

    /** Avanza o retrocede exactamente un fotograma (pausa antes). */
    fun stepFrame(forward: Boolean)
    fun setSpeed(speed: Float)
    fun setQuality(quality: PreviewQuality)

    /** Libera decodificadores y memoria. Se llama siempre al cerrar. */
    fun release()
}
