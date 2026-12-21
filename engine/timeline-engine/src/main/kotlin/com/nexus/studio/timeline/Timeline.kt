package com.nexus.studio.timeline

import com.nexus.studio.core.common.FrameRate
import com.nexus.studio.core.common.TimeRange
import com.nexus.studio.core.common.TimeUs

const val BACKGROUND_BLACK: Int = -16777216 // 0xFF000000

enum class TrackType { VIDEO, AUDIO, TEXT, OVERLAY }

/**
 * Un clip es una referencia a un fragmento de un archivo original (no copia
 * nada). [timelineRange] dice dónde cae en la línea de tiempo y [sourceStart]
 * desde qué punto del archivo original se lee.
 */
data class Clip(
    val id: String,
    val assetId: String?,
    val timelineRange: TimeRange,
    val sourceStart: TimeUs = TimeUs.ZERO,
    /** Cómo se coloca la imagen en el lienzo (no afecta al audio). */
    val transform: ClipTransform = ClipTransform.DEFAULT,
)

data class Track(
    val id: String,
    val type: TrackType,
    val clips: List<Clip> = emptyList(),
    val locked: Boolean = false,
    val hidden: Boolean = false,
    val muted: Boolean = false,
)

/**
 * Estado completo de la edición. Es inmutable: cada operación produce una
 * línea de tiempo nueva. Eso hace trivial el deshacer/rehacer y evita errores
 * por modificar estado compartido desde varios hilos.
 */
data class Timeline(
    val frameRate: FrameRate,
    val tracks: List<Track> = emptyList(),
    /** Color de fondo del lienzo (ARGB). */
    val backgroundColor: Int = BACKGROUND_BLACK,
) {
    val duration: TimeUs
        get() = tracks.flatMap { it.clips }.maxOfOrNull { it.timelineRange.end } ?: TimeUs.ZERO
}
