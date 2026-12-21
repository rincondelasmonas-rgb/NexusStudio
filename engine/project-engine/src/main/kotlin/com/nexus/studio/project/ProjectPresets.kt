package com.nexus.studio.project

import com.nexus.studio.core.common.FrameRate

/** Opciones que se ofrecen al crear un proyecto. */
object ProjectPresets {

    enum class Orientation(val label: String) {
        HORIZONTAL("Horizontal"),
        VERTICAL("Vertical"),
        SQUARE("Cuadrado"),
    }

    /** Lado corto de la imagen: 720p, 1080p, 1440p y 4K. */
    val shortSides: List<Int> = listOf(720, 1080, 1440, 2160)

    val frameRates: List<FrameRate> = listOf(
        FrameRate.FPS_24,
        FrameRate.FPS_25,
        FrameRate.FPS_30,
        FrameRate.FPS_50,
        FrameRate.FPS_60,
    )

    val defaultShortSide = 1080
    val defaultFrameRate = FrameRate.FPS_30

    /** Resolución para un lado corto y una orientación (el lado largo es 16:9 del corto). */
    fun resolution(shortSide: Int, orientation: Orientation): Resolution {
        require(shortSide > 0) { "Lado corto inválido: $shortSide" }
        val long = (shortSide.toLong() * 16 / 9).toInt()
        return when (orientation) {
            Orientation.HORIZONTAL -> Resolution(long, shortSide)
            Orientation.VERTICAL -> Resolution(shortSide, long)
            Orientation.SQUARE -> Resolution(shortSide, shortSide)
        }
    }

    /** Nombre corto del tamaño: "720p", "1080p", "1440p", "4K". */
    fun shortSideLabel(shortSide: Int): String = if (shortSide == 2160) "4K" else "${shortSide}p"
}
