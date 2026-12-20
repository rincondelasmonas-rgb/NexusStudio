package com.nexus.studio.playback

import com.nexus.studio.core.common.TimeUs
import com.nexus.studio.timeline.Timeline
import kotlinx.coroutines.flow.StateFlow

/** Calidad de la previsualización; permite adaptarse al hardware. */
enum class PreviewQuality { FULL, HALF, QUARTER }

data class PlaybackState(
    val isPlaying: Boolean = false,
    val position: TimeUs = TimeUs.ZERO,
    val speed: Float = 1f,
    val quality: PreviewQuality = PreviewQuality.FULL,
)

/**
 * Reproductor de la línea de tiempo. El reloj maestro es el audio; el video se
 * adapta a él para no perder la sincronía. La implementación llega en la Fase 2.
 */
interface PlaybackEngine {
    val state: StateFlow<PlaybackState>

    fun load(timeline: Timeline)
    fun play()
    fun pause()
    fun seek(position: TimeUs)
    fun stepFrame(forward: Boolean)
    fun setSpeed(speed: Float)
    fun setQuality(quality: PreviewQuality)

    /** Libera decodificadores, texturas y memoria. Se llama siempre al cerrar. */
    fun release()
}
