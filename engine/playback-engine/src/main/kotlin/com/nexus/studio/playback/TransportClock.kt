package com.nexus.studio.playback

/**
 * Reloj de la línea de tiempo: la referencia que siguen todos los
 * reproductores. Avanza solo cuando se le pide, así que puede esperar a que
 * una capa termine de cargar.
 */
class TransportClock {
    var positionUs: Long = 0L
        private set
    private var lastNanos: Long? = null

    fun seek(position: Long) {
        positionUs = position.coerceAtLeast(0)
        lastNanos = null
    }

    /** Avanza hasta [nowNanos]. Con [hold] no avanza, pero recuerda la hora. */
    fun advance(nowNanos: Long, speed: Float, durationUs: Long, hold: Boolean = false): Long {
        val last = lastNanos
        lastNanos = nowNanos
        if (last != null && !hold) {
            val delta = ((nowNanos - last) / 1_000.0 * speed).toLong()
            positionUs = (positionUs + delta).coerceIn(0L, durationUs.coerceAtLeast(0))
        }
        return positionUs
    }

    fun stop() {
        lastNanos = null
    }
}
