package com.nexus.studio.playback

import com.nexus.studio.core.common.TimeUs
import com.nexus.studio.timeline.Clip
import com.nexus.studio.timeline.ClipTransform
import com.nexus.studio.timeline.Timeline
import com.nexus.studio.timeline.Track
import com.nexus.studio.timeline.TrackType

/** Lo que un reproductor debe hacer ahora mismo (o preparar para dentro de poco). */
data class Cue(
    val clipId: String,
    val assetId: String,
    val uri: String,
    /** Instante del archivo original que toca mostrar. */
    val sourceUs: Long,
    /** True si se muestra su imagen; false si solo aporta sonido. */
    val visual: Boolean,
    val audible: Boolean,
    /** False = todavía no empieza, solo se precarga. */
    val active: Boolean,
    val transform: ClipTransform,
)

/**
 * @property cues los visuales activos van de abajo hacia arriba.
 * @property droppedLayers capas que no caben en el límite del teléfono.
 */
data class CompositionPlan(val cues: List<Cue>, val droppedLayers: Int)

/** Decide, sin tocar nada de Android, qué clips necesita reproductor en cada instante. */
object CompositionPlanner {

    fun plan(
        timeline: Timeline,
        assets: AssetResolver,
        time: TimeUs,
        maxVisual: Int,
        maxAudio: Int = 4,
        prerollUs: Long = 1_200_000,
    ): CompositionPlan {
        val visual = mutableListOf<Cue>()
        val audio = mutableListOf<Cue>()
        val upcoming = mutableListOf<Cue>()

        // De abajo hacia arriba: la primera pista de la lista es la capa superior.
        for (track in timeline.tracks.asReversed()) {
            if (track.type != TrackType.VIDEO && track.type != TrackType.AUDIO) continue
            val shows = track.type == TrackType.VIDEO && !track.hidden
            val sounds = !track.muted
            if (!shows && !sounds) continue

            val current = track.clips.firstOrNull { time in it.timelineRange }
            if (current != null) {
                val cue = cueFor(current, track, assets, time.value, active = true)
                if (cue != null) (if (cue.visual) visual else audio) += cue
            }

            val next = track.clips
                .filter { it.timelineRange.start > time && it.timelineRange.start.value - time.value <= prerollUs }
                .minByOrNull { it.timelineRange.start.value }
            if (next != null && !(current != null && continues(current, next))) {
                cueFor(next, track, assets, next.timelineRange.start.value, active = false)?.let { upcoming += it }
            }
        }

        val dropped = (visual.size - maxVisual).coerceAtLeast(0)
        val shown = visual.takeLast(maxVisual)
        var visualBudget = maxVisual - shown.size
        var audioBudget = maxAudio - audio.size.coerceAtMost(maxAudio)
        val preload = upcoming.filter { cue ->
            if (cue.visual) visualBudget-- > 0 else audioBudget-- > 0
        }
        return CompositionPlan(shown + audio.take(maxAudio) + preload, dropped)
    }

    /** True si [next] sigue leyendo el mismo archivo justo donde acaba [current] (un corte limpio). */
    private fun continues(current: Clip, next: Clip): Boolean =
        next.assetId == current.assetId &&
            next.timelineRange.start == current.timelineRange.end &&
            next.sourceStart == current.sourceStart + current.timelineRange.duration

    private fun cueFor(clip: Clip, track: Track, assets: AssetResolver, atUs: Long, active: Boolean): Cue? {
        val assetId = clip.assetId ?: return null
        val uri = assets.uriFor(assetId) ?: return null
        return Cue(
            clipId = clip.id,
            assetId = assetId,
            uri = uri,
            sourceUs = clip.sourceStart.value + (atUs - clip.timelineRange.start.value),
            visual = track.type == TrackType.VIDEO && !track.hidden,
            audible = !track.muted,
            active = active,
            transform = clip.transform,
        )
    }
}

/** Qué tiene cargado un reproductor. */
data class SlotState(val clipId: String?, val uri: String?, val sourceUs: Long, val visual: Boolean)

/** Reparte los reproductores ya creados para recargar y saltar lo menos posible. */
object SlotAssigner {

    private const val CONTINUITY_US = 250_000L

    /** Por cada cue, el índice del reproductor que debe usar, o null si hace falta uno nuevo. */
    fun assign(slots: List<SlotState>, cues: List<Cue>): List<Int?> {
        val result = arrayOfNulls<Int>(cues.size)
        val used = BooleanArray(slots.size)

        fun pass(matches: (SlotState, Cue) -> Boolean) {
            cues.forEachIndexed { c, cue ->
                if (result[c] != null) return@forEachIndexed
                val s = slots.indices.firstOrNull { !used[it] && slots[it].visual == cue.visual && matches(slots[it], cue) }
                if (s != null) {
                    result[c] = s
                    used[s] = true
                }
            }
        }

        pass { s, c -> s.clipId == c.clipId && s.uri == c.uri }
        pass { s, c -> s.uri == c.uri && kotlin.math.abs(s.sourceUs - c.sourceUs) <= CONTINUITY_US }
        pass { s, c -> s.uri == c.uri }
        pass { _, _ -> true }
        return result.toList()
    }
}
