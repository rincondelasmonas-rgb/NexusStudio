package com.nexus.studio.core.design

import androidx.compose.ui.graphics.Color

/**
 * Paleta de NEXUS Studio: fondo casi negro, superficies planas con borde fino
 * y un único acento azul petróleo. Sin sombras pesadas para que el contenido
 * (el video) sea siempre lo más vistoso de la pantalla.
 */
object NexusColors {
    val Background = Color(0xFF0A0C0F)
    val Surface = Color(0xFF12161B)
    val SurfaceRaised = Color(0xFF1A2027)
    val Outline = Color(0xFF2A323B)

    val Accent = Color(0xFF2FA3B0)
    val AccentMuted = Color(0xFF1B6B75)

    val OnSurface = Color(0xFFE7ECF0)
    val OnSurfaceMuted = Color(0xFF8B97A3)

    val Success = Color(0xFF3FB27F)
    val Warning = Color(0xFFD9A441)
    val Error = Color(0xFFE5666D)
}
