package com.nexus.studio.effects

import com.nexus.studio.animation.Animatable

/**
 * Un efecto visual aplicado a un clip. Cada parámetro es animable, así que
 * cualquier efecto puede cambiar con el tiempo mediante keyframes.
 */
interface Effect {
    val id: String
    val displayName: String
    val params: Map<String, Animatable<Float>>
}
