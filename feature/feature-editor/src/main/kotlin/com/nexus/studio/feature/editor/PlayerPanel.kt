package com.nexus.studio.feature.editor

import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.nexus.studio.core.common.FrameRate
import com.nexus.studio.core.common.Formatters
import com.nexus.studio.core.common.TimeUs
import com.nexus.studio.core.design.NexusChoiceChip
import com.nexus.studio.core.design.NexusColors
import com.nexus.studio.core.design.NexusIcon
import com.nexus.studio.core.design.NexusIconButton
import com.nexus.studio.core.design.Spacing
import com.nexus.studio.playback.PlaybackState
import com.nexus.studio.playback.PlaybackStatus
import com.nexus.studio.playback.PreviewQuality
import kotlin.math.abs

private val speeds = listOf(0.25f to "0,25×", 0.5f to "0,5×", 1f to "1×", 1.5f to "1,5×", 2f to "2×")

/** Reproductor con sus controles: imagen, barra de posición, fotograma a fotograma, velocidad y calidad. */
@Composable
internal fun PlayerPanel(
    state: EditorUiState,
    playback: PlaybackState,
    controller: EditorController,
    modifier: Modifier = Modifier,
) {
    val selected = state.selectedAsset
    val frameRate = if (state.monitor == Monitor.TIMELINE) {
        state.project?.frameRate ?: FrameRate.FPS_30
    } else {
        selected?.frameRate ?: state.project?.frameRate ?: FrameRate.FPS_30
    }
    val hasMedia = playback.duration.value > 0

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Spacing.Small)) {
        VideoArea(state, playback, controller)
        playback.warning?.let {
            Text(text = it, style = MaterialTheme.typography.bodySmall, color = NexusColors.Warning)
        }

        SeekBar(playback = playback, enabled = hasMedia, onSeek = controller::seek)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = Formatters.clock(playback.position) + " / " + Formatters.clock(playback.duration),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = if (hasMedia) "Fotograma ${frameRate.timeToFrame(playback.position)}" else "",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NexusIconButton(
                icon = NexusIcon.StepBack,
                description = "Fotograma anterior",
                enabled = hasMedia,
                onClick = { controller.stepFrame(forward = false) },
                modifier = Modifier.size(56.dp),
                iconSize = 28.dp,
            )
            NexusIconButton(
                icon = if (playback.isPlaying) NexusIcon.Pause else NexusIcon.Play,
                description = if (playback.isPlaying) "Pausar" else "Reproducir",
                enabled = hasMedia,
                onClick = { if (playback.isPlaying) controller.pause() else controller.play() },
                modifier = Modifier.size(64.dp),
                tint = MaterialTheme.colorScheme.primary,
                iconSize = 40.dp,
            )
            NexusIconButton(
                icon = NexusIcon.StepForward,
                description = "Fotograma siguiente",
                enabled = hasMedia,
                onClick = { controller.stepFrame(forward = true) },
                modifier = Modifier.size(56.dp),
                iconSize = 28.dp,
            )
        }

        ChipRow("Velocidad") {
            speeds.forEach { (value, label) ->
                NexusChoiceChip(label, abs(playback.speed - value) < 0.01f, { controller.setSpeed(value) })
            }
        }
        ChipRow("Calidad de la vista previa") {
            PreviewQuality.entries.forEach { quality ->
                NexusChoiceChip(quality.label, playback.quality == quality, { controller.setQuality(quality) })
            }
        }
    }
}

@Composable
private fun VideoArea(state: EditorUiState, playback: PlaybackState, controller: EditorController) {
    val inTimeline = state.monitor == Monitor.TIMELINE
    val selected = if (inTimeline) null else state.selectedAsset
    val projectSize = state.project?.resolution
    val assetWidth = if (inTimeline) projectSize?.width else selected?.width
    val assetHeight = if (inTimeline) projectSize?.height else selected?.height
    val ratio = when {
        playback.videoWidth > 0 && playback.videoHeight > 0 -> playback.videoWidth.toFloat() / playback.videoHeight
        assetWidth != null && assetHeight != null && assetHeight > 0 -> assetWidth.toFloat() / assetHeight
        else -> 16f / 9f
    }

    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Surface(
            modifier = Modifier
                .heightIn(max = 340.dp)
                .aspectRatio(ratio),
            shape = MaterialTheme.shapes.medium,
            color = Color.Black,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) {
            Box(contentAlignment = Alignment.Center) {
                val quality = playback.quality
                val videoWidth = playback.videoWidth
                val videoHeight = playback.videoHeight
                AndroidView(
                    modifier = Modifier.matchParentSize(),
                    factory = { context ->
                        SurfaceView(context).also { view ->
                            view.holder.addCallback(object : SurfaceHolder.Callback {
                                override fun surfaceCreated(holder: SurfaceHolder) = controller.setSurface(holder.surface)
                                override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) =
                                    controller.onSurfaceChanged()
                                override fun surfaceDestroyed(holder: SurfaceHolder) = controller.setSurface(null)
                            })
                        }
                    },
                    update = { view -> applyQuality(view, quality, videoWidth, videoHeight) },
                )

                if (inTimeline) PreviewOverlay(state, playback, controller, Modifier.matchParentSize())

                val message = when {
                    playback.error != null -> playback.error
                    inTimeline -> if (playback.duration.value <= 0) "La línea de tiempo está vacía" else null
                    selected == null -> "Importa o elige un medio para verlo aquí"
                    !selected.hasVideo -> "Solo audio · ${selected.displayName}"
                    else -> null
                }
                if (message != null) {
                    Text(
                        text = message,
                        modifier = Modifier.padding(Spacing.Card),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (playback.error != null) MaterialTheme.colorScheme.error else Color.White.copy(alpha = 0.7f),
                        textAlign = TextAlign.Center,
                    )
                }
                if (playback.status == PlaybackStatus.BUFFERING) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.dp)
                }
            }
        }
    }
}

/**
 * La calidad baja reduce el tamaño al que se dibuja la imagen (el sistema la
 * escala por hardware), lo que alivia a la GPU en teléfonos modestos. El
 * decodificador sigue leyendo el video completo; los proxies llegan en la Fase 11.
 */
private fun applyQuality(view: SurfaceView, quality: PreviewQuality, videoWidth: Int, videoHeight: Int) {
    if (quality == PreviewQuality.FULL || videoWidth <= 0 || videoHeight <= 0) {
        view.holder.setSizeFromLayout()
    } else {
        view.holder.setFixedSize(
            (videoWidth * quality.scale).toInt().coerceAtLeast(2),
            (videoHeight * quality.scale).toInt().coerceAtLeast(2),
        )
    }
}

@Composable
private fun SeekBar(playback: PlaybackState, enabled: Boolean, onSeek: (TimeUs) -> Unit) {
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    val duration = playback.duration.value
    // Se usa una fracción 0..1 porque un Float no guarda con precisión microsegundos de videos largos.
    val playingFraction = if (duration > 0) (playback.position.value.toDouble() / duration).toFloat().coerceIn(0f, 1f) else 0f

    Slider(
        value = if (dragging) dragFraction else playingFraction,
        onValueChange = { fraction ->
            dragging = true
            dragFraction = fraction
            onSeek(TimeUs((fraction.toDouble() * duration).toLong()))
        },
        onValueChangeFinished = { dragging = false },
        enabled = enabled,
        colors = SliderDefaults.colors(
            thumbColor = MaterialTheme.colorScheme.primary,
            activeTrackColor = MaterialTheme.colorScheme.primary,
            inactiveTrackColor = MaterialTheme.colorScheme.outline,
        ),
    )
}

@Composable
private fun ChipRow(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(Spacing.Small),
        ) {
            content()
        }
    }
}
