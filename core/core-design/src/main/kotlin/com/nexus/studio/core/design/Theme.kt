package com.nexus.studio.core.design

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

private val NexusDarkColors = darkColorScheme(
    primary = NexusColors.Accent,
    onPrimary = NexusColors.Background,
    secondary = NexusColors.AccentMuted,
    onSecondary = NexusColors.OnSurface,
    background = NexusColors.Background,
    onBackground = NexusColors.OnSurface,
    surface = NexusColors.Surface,
    onSurface = NexusColors.OnSurface,
    surfaceVariant = NexusColors.SurfaceRaised,
    onSurfaceVariant = NexusColors.OnSurfaceMuted,
    outline = NexusColors.Outline,
    outlineVariant = NexusColors.Outline,
    error = NexusColors.Error,
)

/** Esquinas de 4 y 8 dp en todo; sin formas redondas decorativas. */
private val NexusShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(4.dp),
    medium = RoundedCornerShape(8.dp),
    large = RoundedCornerShape(8.dp),
    extraLarge = RoundedCornerShape(8.dp),
)

private val NexusTypography = Typography().let { base ->
    base.copy(
        headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
        titleLarge = base.titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = base.titleMedium.copy(fontWeight = FontWeight.Medium),
    )
}

/** Medidas de separación comunes, para que todas las pantallas respiren igual. */
object Spacing {
    val Small = 8.dp
    val Card = 16.dp
    val Page = 20.dp
    val Section = 24.dp
}

@Composable
fun NexusTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = NexusDarkColors,
        shapes = NexusShapes,
        typography = NexusTypography,
        content = content,
    )
}
