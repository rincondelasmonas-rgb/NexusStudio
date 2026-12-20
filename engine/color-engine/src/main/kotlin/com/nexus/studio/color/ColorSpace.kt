package com.nexus.studio.color

/** Espacios de color que el motor sabrá convertir entre sí. */
enum class ColorSpace { SRGB, LINEAR_SRGB, REC709, DISPLAY_P3, REC2020 }

/**
 * Transformación de color no destructiva: nunca modifica el archivo original,
 * solo describe cómo se ve el resultado. Los ajustes concretos (exposición,
 * curvas, LUT...) llegan en la Fase 7.
 */
interface ColorTransform {
    val inputSpace: ColorSpace
    val outputSpace: ColorSpace

    /** Aplica la transformación a un píxel RGB en el rango 0..1. */
    fun apply(r: Float, g: Float, b: Float): FloatArray
}
