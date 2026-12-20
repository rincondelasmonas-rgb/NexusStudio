package com.nexus.studio.timeline

import com.nexus.studio.core.common.FrameRate
import com.nexus.studio.core.common.TimeRange
import com.nexus.studio.core.common.TimeUs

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
) {
    val duration: TimeUs
        get() = tracks.flatMap { it.clips }.maxOfOrNull { it.timelineRange.end } ?: TimeUs.ZERO
}
