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
)

/** Traduce el id de un medio a la dirección de su archivo; el motor no conoce proyectos. */
fun interface AssetResolver {
    fun uriFor(assetId: String): String?
}

/**
 * Reproductor de la línea de tiempo. Todas las funciones se llaman desde el
 * hilo principal.
 *
 * Fase 2: reproduce la pista principal (clips uno tras otro). La composición
 * de varias capas y efectos llega con el motor gráfico en la Fase 4.
 */
interface PlaybackEngine {
    val state: StateFlow<PlaybackState>

    fun load(timeline: Timeline, assets: AssetResolver)

    /** Dónde se dibuja el video. Null al destruirse la superficie. */
    fun setVideoSurface(surface: Surface?)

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
