package com.nexus.studio.core.common

/**
 * Tasa de fotogramas como fracción exacta (num/den) para evitar errores de
 * redondeo. 29,97 fps es 30000/1001, no 29.97.
 */
data class FrameRate(val num: Int, val den: Int) {

    init {
        require(num > 0 && den > 0) { "FrameRate inválido: $num/$den" }
    }

    /** Valor aproximado solo para mostrar en pantalla. */
    val asDouble: Double get() = num.toDouble() / den.toDouble()

    /**
     * Tiempo en que EMPIEZA el fotograma [frame]. Se redondea hacia arriba, de
     * modo que [timeToFrame] de este resultado devuelve siempre el mismo
     * fotograma (ida y vuelta exactos).
     */
    fun frameToTime(frame: Long): TimeUs {
        val numerator = Math.multiplyExact(Math.multiplyExact(frame, den.toLong()), MICROS_PER_SECOND)
        return TimeUs(ceilDiv(numerator, num.toLong()))
    }

    /** Índice del fotograma que se está mostrando en el instante [time]. */
    fun timeToFrame(time: TimeUs): Long {
        val numerator = Math.multiplyExact(time.value, num.toLong())
        return Math.floorDiv(numerator, den.toLong() * MICROS_PER_SECOND)
    }

    /** Duración de un fotograma (aproximada al microsegundo). */
    fun frameDuration(): TimeUs = TimeUs(ceilDiv(den.toLong() * MICROS_PER_SECOND, num.toLong()))

    private fun ceilDiv(a: Long, b: Long): Long = -Math.floorDiv(-a, b)

    override fun toString(): String = if (den == 1) "$num fps" else "$num/$den fps"

    companion object {
        private const val MICROS_PER_SECOND = 1_000_000L

        /**
         * Convierte una tasa aproximada (la que informan los archivos: 29.97,
         * 23.976, 59.94...) a la fracción exacta más cercana. Los valores NTSC
         * se reconocen por separado; el resto se redondea al entero más cercano.
         * Devuelve null si el valor no es utilizable (cero, negativo, NaN o
         * absurdo): quien llama decide el valor por defecto.
         */
        fun fromApproximate(fps: Double): FrameRate? {
            if (fps.isNaN() || fps.isInfinite() || fps < 1.0 || fps > 1000.0) return null
            val ntsc = listOf(
                FrameRate(24000, 1001),
                FPS_29_97,
                FrameRate(48000, 1001),
                FPS_59_94,
                FrameRate(120000, 1001),
            )
            ntsc.firstOrNull { kotlin.math.abs(it.asDouble - fps) < 0.01 }?.let { return it }
            val rounded = Math.round(fps).toInt()
            return FrameRate(rounded, 1)
        }

        val FPS_24 = FrameRate(24, 1)
        val FPS_25 = FrameRate(25, 1)
        val FPS_30 = FrameRate(30, 1)
        val FPS_50 = FrameRate(50, 1)
        val FPS_60 = FrameRate(60, 1)
        val FPS_29_97 = FrameRate(30000, 1001)
        val FPS_59_94 = FrameRate(60000, 1001)
    }
}
