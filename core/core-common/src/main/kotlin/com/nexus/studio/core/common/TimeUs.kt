package com.nexus.studio.core.common

/**
 * Instante o duración en microsegundos, como entero de 64 bits.
 *
 * Todo el motor usa este tipo para el tiempo. Nunca se usa Float/Double para
 * sincronizar: los enteros no acumulan error. Las operaciones fallan con
 * excepción si hay desbordamiento, en vez de dar resultados silenciosamente
 * incorrectos.
 */
@JvmInline
value class TimeUs(val value: Long) : Comparable<TimeUs> {

    operator fun plus(other: TimeUs): TimeUs = TimeUs(Math.addExact(value, other.value))

    operator fun minus(other: TimeUs): TimeUs = TimeUs(Math.subtractExact(value, other.value))

    override fun compareTo(other: TimeUs): Int = value.compareTo(other.value)

    /** Milisegundos, redondeando hacia abajo. Solo para mostrar en la interfaz. */
    fun toMillis(): Long = Math.floorDiv(value, 1_000L)

    override fun toString(): String = "${value}us"

    companion object {
        val ZERO = TimeUs(0L)

        fun fromMillis(millis: Long): TimeUs = TimeUs(Math.multiplyExact(millis, 1_000L))

        fun fromSeconds(seconds: Long): TimeUs = TimeUs(Math.multiplyExact(seconds, 1_000_000L))
    }
}
