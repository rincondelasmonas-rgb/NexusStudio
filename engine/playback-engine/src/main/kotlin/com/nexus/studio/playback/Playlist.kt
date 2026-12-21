package com.nexus.studio.playback

import com.nexus.studio.core.common.TimeUs
import com.nexus.studio.timeline.Timeline
import com.nexus.studio.timeline.TrackType

/**
 * Un clip listo para reproducir. El reproductor trabaja en milisegundos, así
 * que el recorte se redondea hacia fuera ([startMs] hacia abajo, [endMs] hacia
 * arriba) y [leadUs] guarda cuántos microsegundos sobran al principio, para
 * que la posición en la línea de tiempo siga siendo exacta.
 */
data class PlaylistItem(
    val clipId: String,
    val assetId: String,
    val uri: String,
    val timelineStart: TimeUs,
    val sourceStart: TimeUs,
    val duration: TimeUs,
) {
    val timelineEnd: TimeUs get() = timelineStart + duration
    val startMs: Long get() = Math.floorDiv(sourceStart.value, 1_000L)
    val endMs: Long get() = ceilDiv(sourceStart.value + duration.value, 1_000L)
    val leadUs: Long get() = sourceStart.value - startMs * 1_000L

    /** Duración de la ventana que ve el reproductor, en milisegundos. */
    val windowMs: Long get() = endMs - startMs
}

private fun ceilDiv(a: Long, b: Long): Long = -Math.floorDiv(-a, b)

/** Un punto del reproductor: qué clip y a cuántos milisegundos de su inicio. */
data class PlaylistLocation(val index: Int, val positionMs: Long)

class Playlist(val items: List<PlaylistItem>) {

    val duration: TimeUs get() = items.lastOrNull()?.timelineEnd ?: TimeUs.ZERO

    /** Posición en la línea de tiempo de un punto del reproductor. */
    fun toTimelineTime(index: Int, positionMs: Long): TimeUs {
        val item = items[index]
        val relative = (positionMs * 1_000L - item.leadUs).coerceIn(0L, item.duration.value)
        return TimeUs(item.timelineStart.value + relative)
    }

    /**
     * Punto del reproductor para un instante de la línea de tiempo. Si cae en un
     * hueco se va al inicio del siguiente clip; si pasa del final, al final.
     */
    fun locate(time: TimeUs): PlaylistLocation? {
        if (items.isEmpty()) return null
        if (time <= items.first().timelineStart) return PlaylistLocation(0, 0)
        for ((index, item) in items.withIndex()) {
            if (time < item.timelineEnd) {
                if (time < item.timelineStart) return PlaylistLocation(index, 0)
                val offsetUs = time.value - item.timelineStart.value + item.leadUs
                return PlaylistLocation(index, ceilDiv(offsetUs, 1_000L).coerceIn(0L, item.windowMs))
            }
        }
        val last = items.last()
        return PlaylistLocation(items.lastIndex, last.windowMs)
    }
}

object PlaylistBuilder {

    /**
     * Elige la pista principal: la primera pista de video visible con clips
     * reproducibles; si no hay, la primera de audio que no esté silenciada.
     * Los clips se ordenan por inicio; los que no tienen archivo, duran cero o
     * se solapan con el anterior se omiten.
     */
    fun build(timeline: Timeline, assets: AssetResolver): Playlist {
        fun itemsOf(type: TrackType, skip: (com.nexus.studio.timeline.Track) -> Boolean): List<PlaylistItem> {
            for (track in timeline.tracks) {
                if (track.type != type || skip(track)) continue
                val items = mutableListOf<PlaylistItem>()
                var previousEnd = TimeUs.ZERO
                for (clip in track.clips.sortedBy { it.timelineRange.start }) {
                    val assetId = clip.assetId ?: continue
                    val uri = assets.uriFor(assetId) ?: continue
                    val range = clip.timelineRange
                    if (range.isEmpty || range.start < previousEnd) continue
                    items += PlaylistItem(clip.id, assetId, uri, range.start, clip.sourceStart, range.duration)
                    previousEnd = range.end
                }
                if (items.isNotEmpty()) return items
            }
            return emptyList()
        }

        val video = itemsOf(TrackType.VIDEO) { it.hidden }
        return Playlist(if (video.isNotEmpty()) video else itemsOf(TrackType.AUDIO) { it.muted })
    }
}
