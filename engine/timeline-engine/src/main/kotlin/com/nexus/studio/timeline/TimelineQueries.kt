package com.nexus.studio.timeline

import com.nexus.studio.core.common.TimeRange
import com.nexus.studio.core.common.TimeUs

/** Un clip junto con la pista que lo contiene. */
data class ClipLocation(val track: Track, val clip: Clip)

fun Timeline.track(trackId: String): Track? = tracks.firstOrNull { it.id == trackId }

fun Timeline.locate(clipId: String): ClipLocation? {
    for (track in tracks) {
        val clip = track.clips.firstOrNull { it.id == clipId }
        if (clip != null) return ClipLocation(track, clip)
    }
    return null
}

/** Clip de la pista [trackId] que está sonando/visible en el instante [time], si lo hay. */
fun Timeline.clipAt(trackId: String, time: TimeUs): Clip? =
    track(trackId)?.clips?.firstOrNull { time in it.timelineRange }

/** Primer clip de [track] que se solapa con [range], ignorando el clip [ignoring]. */
fun Track.firstOverlap(range: TimeRange, ignoring: String? = null): Clip? =
    clips.firstOrNull { it.id != ignoring && it.timelineRange.overlaps(range) }

/**
 * Comprueba las reglas que toda línea de tiempo válida debe cumplir. Devuelve
 * la lista de problemas (vacía si todo está bien). Se usa en las pruebas y como
 * red de seguridad al abrir proyectos.
 */
fun Timeline.validate(): List<String> {
    val problems = mutableListOf<String>()
    val trackIds = tracks.map { it.id }
    if (trackIds.size != trackIds.toSet().size) problems += "Hay pistas con el mismo id"
    val clipIds = tracks.flatMap { t -> t.clips.map { it.id } }
    if (clipIds.size != clipIds.toSet().size) problems += "Hay clips con el mismo id"
    for (track in tracks) {
        val sorted = track.clips
        for (i in sorted.indices) {
            val clip = sorted[i]
            if (clip.timelineRange.isEmpty) problems += "Clip ${clip.id} sin duración"
            if (clip.timelineRange.start < TimeUs.ZERO) problems += "Clip ${clip.id} empieza antes de 0"
            if (clip.sourceStart < TimeUs.ZERO) problems += "Clip ${clip.id} con origen negativo"
            if (i > 0 && sorted[i - 1].timelineRange.end > clip.timelineRange.start) {
                problems += "Clips ${sorted[i - 1].id} y ${clip.id} se solapan en la pista ${track.id}"
            }
        }
    }
    return problems
}
