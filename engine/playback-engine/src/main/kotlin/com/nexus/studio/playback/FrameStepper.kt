package com.nexus.studio.playback

import com.nexus.studio.core.common.FrameRate
import com.nexus.studio.core.common.TimeUs

/**
 * Calcula a qué instante hay que ir para avanzar o retroceder un fotograma.
 * Siempre devuelve el inicio exacto de un fotograma, dentro de [0, duración).
 */
class FrameStepper(private val rate: FrameRate, private val duration: TimeUs) {

    fun step(from: TimeUs, forward: Boolean): TimeUs {
        val lastFrame = if (duration.value > 0) rate.timeToFrame(TimeUs(duration.value - 1)) else 0L
        val current = rate.timeToFrame(TimeUs(from.value.coerceAtLeast(0))).coerceIn(0L, lastFrame)
        val target = if (forward) current + 1 else current - 1
        return rate.frameToTime(target.coerceIn(0L, lastFrame))
    }
}
