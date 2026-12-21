package com.nexus.studio.timeline

import com.nexus.studio.core.common.TimeUs
import kotlin.math.abs

/** Resultado de imantar un instante: a qué punto se pegó (o null si no hubo ninguno cerca). */
data class SnapResult(val time: TimeUs, val snappedTo: TimeUs?)

object Snapping {

    /**
     * Puntos a los que conviene pegarse: el inicio (0), los bordes de todos los
     * clips (menos [excludingClipId], que es el que se está arrastrando) y los
     * puntos extra, como la posición del cabezal.
     */
    fun points(timeline: Timeline, excludingClipId: String? = null, extra: List<TimeUs> = emptyList()): List<TimeUs> {
        val set = sortedSetOf(TimeUs.ZERO)
        for (track in timeline.tracks) for (clip in track.clips) {
            if (clip.id == excludingClipId) continue
            set += clip.timelineRange.start
            set += clip.timelineRange.end
        }
        set += extra
        return set.toList()
    }

    /** Pega [time] al punto más cercano si está a menos de [threshold] microsegundos. */
    fun snap(time: TimeUs, points: List<TimeUs>, threshold: TimeUs): SnapResult {
        var best: TimeUs? = null
        var bestDistance = Long.MAX_VALUE
        for (p in points) {
            val d = abs(p.value - time.value)
            if (d <= threshold.value && d < bestDistance) {
                best = p
                bestDistance = d
            }
        }
        return if (best == null) SnapResult(time, null) else SnapResult(best, best)
    }

    /**
     * Imanta un clip que se arrastra: prueba pegar su inicio y su final y se
     * queda con el ajuste más cercano. Devuelve el nuevo inicio del clip.
     */
    fun snapMove(start: TimeUs, duration: TimeUs, points: List<TimeUs>, threshold: TimeUs): SnapResult {
        val a = snap(start, points, threshold)
        val endSnap = snap(start + duration, points, threshold)
        val da = if (a.snappedTo != null) abs(a.time.value - start.value) else Long.MAX_VALUE
        val db = if (endSnap.snappedTo != null) abs(endSnap.time.value - (start + duration).value) else Long.MAX_VALUE
        return when {
            da == Long.MAX_VALUE && db == Long.MAX_VALUE -> SnapResult(start, null)
            da <= db -> a
            else -> SnapResult(endSnap.time - duration, endSnap.snappedTo)
        }
    }
}
