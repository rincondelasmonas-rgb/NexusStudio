package com.nexus.studio.animation

import com.nexus.studio.core.common.TimeUs

/** Cómo se pasa de un keyframe al siguiente. */
enum class Interpolation { HOLD, LINEAR, EASE_IN, EASE_OUT, EASE_IN_OUT, BEZIER }

/** Un valor fijado en un instante. */
data class Keyframe<T>(
    val time: TimeUs,
    val value: T,
    val interpolation: Interpolation = Interpolation.LINEAR,
)

/**
 * Cualquier propiedad que cambia con el tiempo: posición, escala, rotación,
 * opacidad o un parámetro de un efecto. Nuevas propiedades animables se añaden
 * implementando esta interfaz, sin tocar el resto del motor.
 */
interface Animatable<T> {
    fun valueAt(time: TimeUs): T
}

/** Valor que no cambia; útil como valor por defecto de un parámetro. */
class Constant<T>(private val value: T) : Animatable<T> {
    override fun valueAt(time: TimeUs): T = value
}
