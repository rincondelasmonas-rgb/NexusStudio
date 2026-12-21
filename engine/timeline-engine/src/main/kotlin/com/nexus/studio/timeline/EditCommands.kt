package com.nexus.studio.timeline

import com.nexus.studio.core.common.TimeRange
import com.nexus.studio.core.common.TimeUs

/**
 * La operación no se puede hacer (pista bloqueada, clips que se solaparían,
 * punto de corte fuera del clip...). El mensaje está pensado para mostrarse al usuario.
 */
class EditRejectedException(message: String) : RuntimeException(message)

private fun reject(message: String): Nothing = throw EditRejectedException(message)

private fun Timeline.requireTrack(id: String): Track =
    track(id) ?: reject("La pista ya no existe")

private fun Timeline.requireClip(id: String): ClipLocation =
    locate(id) ?: reject("El clip ya no existe")

private fun Track.requireEditable(): Track {
    if (locked) reject("La pista está bloqueada")
    return this
}

private fun Timeline.replaceTrack(updated: Track): Timeline =
    copy(tracks = tracks.map { if (it.id == updated.id) updated else it })

private fun Track.withClips(newClips: List<Clip>): Track =
    copy(clips = newClips.sortedBy { it.timelineRange.start.value })

class AddTrack(
    private val track: Track,
    private val index: Int? = null,
) : EditCommand {
    override val label = "Añadir pista"
    override fun apply(timeline: Timeline): Timeline {
        if (timeline.track(track.id) != null) reject("Ya existe una pista con ese id")
        val at = (index ?: timeline.tracks.size).coerceIn(0, timeline.tracks.size)
        val list = timeline.tracks.toMutableList().apply { add(at, track) }
        return timeline.copy(tracks = list)
    }
}

class RemoveTrack(private val trackId: String) : EditCommand {
    override val label = "Eliminar pista"
    override fun apply(timeline: Timeline): Timeline {
        timeline.requireTrack(trackId).requireEditable()
        return timeline.copy(tracks = timeline.tracks.filterNot { it.id == trackId })
    }
}

/** Cambia bloqueo, visibilidad o silencio de una pista. Solo cambia lo que no sea null. */
class SetTrackFlags(
    private val trackId: String,
    private val locked: Boolean? = null,
    private val hidden: Boolean? = null,
    private val muted: Boolean? = null,
) : EditCommand {
    override val label = "Ajustar pista"
    override fun apply(timeline: Timeline): Timeline {
        val t = timeline.requireTrack(trackId)
        return timeline.replaceTrack(
            t.copy(locked = locked ?: t.locked, hidden = hidden ?: t.hidden, muted = muted ?: t.muted),
        )
    }
}

class AddClip(
    private val trackId: String,
    private val clip: Clip,
) : EditCommand {
    override val label = "Añadir clip"
    override fun apply(timeline: Timeline): Timeline {
        val track = timeline.requireTrack(trackId).requireEditable()
        if (timeline.locate(clip.id) != null) reject("Ya existe un clip con ese id")
        if (clip.timelineRange.isEmpty) reject("El clip no tiene duración")
        if (clip.timelineRange.start < TimeUs.ZERO) reject("El clip empieza antes del inicio")
        if (track.firstOverlap(clip.timelineRange) != null) reject("Ahí ya hay otro clip")
        return timeline.replaceTrack(track.withClips(track.clips + clip))
    }
}

/**
 * Borra un clip. Con [ripple] los clips siguientes de la misma pista se
 * corren hacia atrás para cerrar el hueco.
 */
class DeleteClip(
    private val clipId: String,
    private val ripple: Boolean = false,
) : EditCommand {
    override val label = if (ripple) "Eliminar y cerrar hueco" else "Eliminar clip"
    override fun apply(timeline: Timeline): Timeline {
        val (track, clip) = timeline.requireClip(clipId)
        track.requireEditable()
        val gap = clip.timelineRange.duration
        val remaining = track.clips.filterNot { it.id == clipId }.map {
            if (ripple && it.timelineRange.start >= clip.timelineRange.end) {
                it.copy(timelineRange = it.timelineRange.shiftedBy(TimeUs(-gap.value)))
            } else {
                it
            }
        }
        return timeline.replaceTrack(track.withClips(remaining))
    }
}

/**
 * Corta un clip en dos en el instante [at] de la línea de tiempo. El clip de la
 * izquierda conserva su id; el de la derecha recibe [rightClipId]. No se pierde
 * ni un microsegundo: la parte derecha lee del original justo donde acaba la izquierda.
 */
class SplitClip(
    private val clipId: String,
    private val at: TimeUs,
    private val rightClipId: String,
) : EditCommand {
    override val label = "Dividir clip"
    override fun apply(timeline: Timeline): Timeline {
        val (track, clip) = timeline.requireClip(clipId)
        track.requireEditable()
        val r = clip.timelineRange
        if (at <= r.start || at >= r.end) reject("El corte debe estar dentro del clip")
        if (timeline.locate(rightClipId) != null) reject("Ya existe un clip con ese id")
        val left = clip.copy(timelineRange = TimeRange(r.start, at))
        val right = clip.copy(
            id = rightClipId,
            timelineRange = TimeRange(at, r.end),
            sourceStart = clip.sourceStart + (at - r.start),
        )
        return timeline.replaceTrack(track.withClips(track.clips.filterNot { it.id == clipId } + left + right))
    }
}

/** Mueve un clip a otro instante y, si se indica, a otra pista del mismo tipo. */
class MoveClip(
    private val clipId: String,
    private val newStart: TimeUs,
    private val targetTrackId: String? = null,
) : EditCommand {
    override val label = "Mover clip"
    override fun apply(timeline: Timeline): Timeline {
        val (track, clip) = timeline.requireClip(clipId)
        track.requireEditable()
        if (newStart < TimeUs.ZERO) reject("No se puede mover antes del inicio")
        val target = if (targetTrackId == null || targetTrackId == track.id) {
            track
        } else {
            timeline.requireTrack(targetTrackId).requireEditable()
        }
        if (target.type != track.type) reject("Ese clip no cabe en una pista de otro tipo")
        val moved = clip.copy(timelineRange = TimeRange(newStart, newStart + clip.timelineRange.duration))
        if (target.firstOverlap(moved.timelineRange, ignoring = clipId) != null) reject("Ahí ya hay otro clip")
        if (target.id == track.id) {
            return timeline.replaceTrack(track.withClips(track.clips.map { if (it.id == clipId) moved else it }))
        }
        return timeline
            .replaceTrack(track.withClips(track.clips.filterNot { it.id == clipId }))
            .replaceTrack(target.withClips(target.clips + moved))
    }
}

enum class TrimEdge { START, END }

/**
 * Recorta un borde del clip hasta [newTime] (instante de la línea de tiempo).
 * Al recortar el inicio, el punto de lectura del original avanza lo mismo, así
 * el contenido no se desplaza. [sourceDuration] es la duración del archivo
 * original (si se conoce) y limita cuánto se puede alargar el final; alargar el
 * inicio hacia la izquierda solo es posible mientras quede material antes.
 */
class TrimClip(
    private val clipId: String,
    private val edge: TrimEdge,
    private val newTime: TimeUs,
    private val sourceDuration: TimeUs? = null,
) : EditCommand {
    override val label = "Recortar clip"
    override fun apply(timeline: Timeline): Timeline {
        val (track, clip) = timeline.requireClip(clipId)
        track.requireEditable()
        val r = clip.timelineRange
        val updated = when (edge) {
            TrimEdge.START -> {
                if (newTime >= r.end) reject("El clip no puede quedar sin duración")
                if (newTime < TimeUs.ZERO) reject("No se puede pasar del inicio")
                val delta = newTime - r.start
                val newSource = clip.sourceStart + delta
                if (newSource < TimeUs.ZERO) reject("No queda más material al inicio de este clip")
                clip.copy(timelineRange = TimeRange(newTime, r.end), sourceStart = newSource)
            }
            TrimEdge.END -> {
                if (newTime <= r.start) reject("El clip no puede quedar sin duración")
                val newDuration = newTime - r.start
                if (sourceDuration != null && clip.sourceStart + newDuration > sourceDuration) {
                    reject("No queda más material al final de este clip")
                }
                clip.copy(timelineRange = TimeRange(r.start, newTime))
            }
        }
        if (track.firstOverlap(updated.timelineRange, ignoring = clipId) != null) reject("Ahí ya hay otro clip")
        return timeline.replaceTrack(track.withClips(track.clips.map { if (it.id == clipId) updated else it }))
    }
}

/** Cambia posición, escala, rotación, opacidad, recorte... de un clip de video. */
class SetClipTransform(
    private val clipId: String,
    private val transform: ClipTransform,
    override val label: String = "Ajustar imagen",
) : EditCommand {
    override fun apply(timeline: Timeline): Timeline {
        val (track, clip) = timeline.requireClip(clipId)
        track.requireEditable()
        if (track.type == TrackType.AUDIO) reject("Un clip de audio no tiene imagen")
        val updated = clip.copy(transform = transform.sanitized())
        return timeline.replaceTrack(track.withClips(track.clips.map { if (it.id == clipId) updated else it }))
    }
}

/** Color que se ve donde ninguna capa cubre el lienzo (ARGB). */
class SetBackgroundColor(private val color: Int) : EditCommand {
    override val label = "Cambiar fondo"
    override fun apply(timeline: Timeline): Timeline = timeline.copy(backgroundColor = color)
}

/** Sube o baja una pista cambiándola con la vecina de su mismo tipo (cambia qué capa queda encima). */
class ReorderTrack(private val trackId: String, private val up: Boolean) : EditCommand {
    override val label = if (up) "Subir pista" else "Bajar pista"
    override fun apply(timeline: Timeline): Timeline {
        val track = timeline.requireTrack(trackId)
        val from = timeline.tracks.indexOfFirst { it.id == trackId }
        val candidates = if (up) (from - 1 downTo 0) else (from + 1 until timeline.tracks.size)
        val to = candidates.firstOrNull { timeline.tracks[it].type == track.type }
            ?: reject(if (up) "Esta pista ya está arriba del todo" else "Esta pista ya está abajo del todo")
        val list = timeline.tracks.toMutableList()
        list[from] = list[to]
        list[to] = track
        return timeline.copy(tracks = list)
    }
}
