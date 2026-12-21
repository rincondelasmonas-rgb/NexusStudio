package com.nexus.studio.core.design

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Iconos propios, dibujados con trazos simples para no depender de librerías de iconos. */
enum class NexusIcon { Play, Pause, StepBack, StepForward, More, Add, Back }

@Composable
fun NexusIconView(icon: NexusIcon, modifier: Modifier = Modifier, tint: Color = LocalContentColor.current, size: Dp = 24.dp) {
    Canvas(modifier.size(size)) {
        val w = this.size.width
        fun p(x: Float, y: Float) = Offset(x * w, y * w)
        val stroke = Stroke(width = w * 0.09f, cap = StrokeCap.Round)

        when (icon) {
            NexusIcon.Play -> drawPath(
                Path().apply {
                    moveTo(p(0.30f, 0.18f).x, p(0.30f, 0.18f).y)
                    lineTo(p(0.30f, 0.82f).x, p(0.30f, 0.82f).y)
                    lineTo(p(0.82f, 0.50f).x, p(0.82f, 0.50f).y)
                    close()
                },
                tint,
            )
            NexusIcon.Pause -> {
                drawRect(tint, p(0.26f, 0.2f), Size(w * 0.17f, w * 0.6f))
                drawRect(tint, p(0.57f, 0.2f), Size(w * 0.17f, w * 0.6f))
            }
            NexusIcon.StepBack -> {
                drawRect(tint, p(0.20f, 0.22f), Size(w * 0.09f, w * 0.56f))
                drawPath(
                    Path().apply {
                        moveTo(p(0.82f, 0.22f).x, p(0.82f, 0.22f).y)
                        lineTo(p(0.82f, 0.78f).x, p(0.82f, 0.78f).y)
                        lineTo(p(0.38f, 0.50f).x, p(0.38f, 0.50f).y)
                        close()
                    },
                    tint,
                )
            }
            NexusIcon.StepForward -> {
                drawRect(tint, p(0.71f, 0.22f), Size(w * 0.09f, w * 0.56f))
                drawPath(
                    Path().apply {
                        moveTo(p(0.18f, 0.22f).x, p(0.18f, 0.22f).y)
                        lineTo(p(0.18f, 0.78f).x, p(0.18f, 0.78f).y)
                        lineTo(p(0.62f, 0.50f).x, p(0.62f, 0.50f).y)
                        close()
                    },
                    tint,
                )
            }
            NexusIcon.More -> {
                drawCircle(tint, w * 0.07f, p(0.5f, 0.2f))
                drawCircle(tint, w * 0.07f, p(0.5f, 0.5f))
                drawCircle(tint, w * 0.07f, p(0.5f, 0.8f))
            }
            NexusIcon.Add -> {
                drawLine(tint, p(0.5f, 0.2f), p(0.5f, 0.8f), stroke.width, StrokeCap.Round)
                drawLine(tint, p(0.2f, 0.5f), p(0.8f, 0.5f), stroke.width, StrokeCap.Round)
            }
            NexusIcon.Back -> {
                drawLine(tint, p(0.80f, 0.5f), p(0.22f, 0.5f), stroke.width, StrokeCap.Round)
                drawLine(tint, p(0.22f, 0.5f), p(0.48f, 0.24f), stroke.width, StrokeCap.Round)
                drawLine(tint, p(0.22f, 0.5f), p(0.48f, 0.76f), stroke.width, StrokeCap.Round)
            }
        }
    }
}

/** Botón táctil de 48 dp con un icono; [description] es lo que lee el lector de pantalla. */
@Composable
fun NexusIconButton(
    icon: NexusIcon,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = LocalContentColor.current,
    iconSize: Dp = 24.dp,
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.semantics { contentDescription = description },
    ) {
        NexusIconView(icon, tint = if (enabled) tint else tint.copy(alpha = 0.38f), size = iconSize)
    }
}
