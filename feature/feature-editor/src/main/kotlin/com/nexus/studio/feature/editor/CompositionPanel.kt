package com.nexus.studio.feature.editor

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.nexus.studio.core.design.NexusCard
import com.nexus.studio.core.design.NexusChoiceChip
import com.nexus.studio.core.design.NexusOutlinedButton
import com.nexus.studio.core.design.SectionTitle
import com.nexus.studio.core.design.Spacing
import com.nexus.studio.playback.PlaybackState
import com.nexus.studio.timeline.BlendMode
import com.nexus.studio.timeline.ClipTransform
import com.nexus.studio.timeline.Crop
import com.nexus.studio.timeline.FitMode
import com.nexus.studio.timeline.LayoutPreset
import com.nexus.studio.timeline.TrackType
import com.nexus.studio.timeline.locate
import kotlin.math.roundToInt

private val backgrounds = listOf(
    "Negro" to 0xFF000000.toInt(),
    "Blanco" to 0xFFFFFFFF.toInt(),
    "Gris" to 0xFF2A323B.toInt(),
    "Azul" to 0xFF12305C.toInt(),
    "Verde croma" to 0xFF00B140.toInt(),
)

/** Ajustes de imagen del clip seleccionado y fondo del lienzo. Solo en el montaje. */
@Composable
internal fun CompositionPanel(state: EditorUiState, playback: PlaybackState, controller: EditorController) {
    val timeline = state.timeline ?: return
    if (state.monitor != Monitor.TIMELINE) return

    val location = state.selectedClipId?.let { timeline.locate(it) }?.takeIf { it.track.type == TrackType.VIDEO }

    NexusCard {
        SectionTitle("Imagen del clip")
        if (location == null) {
            Hint("Toca un clip de video (en la línea o en la vista previa) para moverlo, escalarlo, girarlo o recortarlo.")
        } else if (location.track.locked) {
            Hint("La pista está bloqueada. Desbloquéala para ajustar la imagen.")
        } else {
            val clipId = location.clip.id
            val t = state.transformOf(clipId) ?: ClipTransform.DEFAULT
            if (playback.layers.none { it.clipId == clipId }) {
                Hint("Este clip no se está viendo ahora.")
                NexusOutlinedButton(text = "Ir al clip", onClick = { controller.seekTimeline(location.clip.timelineRange.start) })
            }
            ClipControls(
                t = t,
                onPreview = { controller.previewTransform(clipId, it) },
                onCommit = controller::commitTransform,
                onSet = { controller.setTransform(clipId, it) },
            )
        }

        SectionTitle("Fondo del lienzo")
        Chips {
            backgrounds.forEach { (label, color) ->
                NexusChoiceChip(label, timeline.backgroundColor == color, { controller.setBackground(color) })
            }
        }
    }
}

@Composable
private fun ClipControls(
    t: ClipTransform,
    onPreview: (ClipTransform) -> Unit,
    onCommit: () -> Unit,
    onSet: (ClipTransform) -> Unit,
) {
    var showCrop by rememberSaveable { mutableStateOf(false) }

    Label("Posiciones rápidas")
    Chips {
        LayoutPreset.entries.forEach { preset ->
            NexusChoiceChip(preset.label, preset.applyTo(t) == t, { onSet(preset.applyTo(t)) })
        }
    }

    Control("Escala", "${percent(t.scale)} %", t.scale, ClipTransform.MIN_SCALE..4f, { onPreview(t.copy(scale = it)) }, onCommit)
    Control("Horizontal", "${percent(t.positionX)} %", t.positionX, -1f..1f, { onPreview(t.copy(positionX = it)) }, onCommit)
    Control("Vertical", "${percent(t.positionY)} %", t.positionY, -1f..1f, { onPreview(t.copy(positionY = it)) }, onCommit)
    Control("Rotación", "${t.rotation.roundToInt()}°", t.rotation, -180f..180f, { onPreview(t.copy(rotation = it)) }, onCommit)
    Control("Opacidad", "${percent(t.opacity)} %", t.opacity, 0f..1f, { onPreview(t.copy(opacity = it)) }, onCommit)

    Label("Encaje en el lienzo")
    Chips {
        FitMode.entries.forEach { mode -> NexusChoiceChip(mode.label, t.fit == mode, { onSet(t.copy(fit = mode)) }) }
    }
    Label("Mezcla con las capas de abajo")
    Chips {
        BlendMode.entries.forEach { mode -> NexusChoiceChip(mode.label, t.blend == mode, { onSet(t.copy(blend = mode)) }) }
    }
    Chips {
        NexusChoiceChip("Voltear horizontal", t.flipHorizontal, { onSet(t.copy(flipHorizontal = !t.flipHorizontal)) })
        NexusChoiceChip("Voltear vertical", t.flipVertical, { onSet(t.copy(flipVertical = !t.flipVertical)) })
        NexusOutlinedButton(text = "Girar 90°", onClick = { onSet(t.copy(rotation = t.rotation + 90f)) })
        NexusChoiceChip("Recorte", showCrop, { showCrop = !showCrop })
    }

    if (showCrop) {
        val c = t.crop
        fun crop(label: String, value: Float, change: (Float) -> Crop): @Composable () -> Unit = {
            Control(label, "${percent(value)} %", value, 0f..Crop.MAX, { onPreview(t.copy(crop = change(it))) }, onCommit)
        }
        crop("Recorte izquierdo", c.left) { c.copy(left = it) }()
        crop("Recorte derecho", c.right) { c.copy(right = it) }()
        crop("Recorte arriba", c.top) { c.copy(top = it) }()
        crop("Recorte abajo", c.bottom) { c.copy(bottom = it) }()
    }

    NexusOutlinedButton(text = "Restablecer imagen", onClick = { onSet(ClipTransform.DEFAULT) }, enabled = t != ClipTransform.DEFAULT)
}

private fun percent(value: Float) = (value * 100).roundToInt()

@Composable
private fun Control(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    onFinished: () -> Unit,
) {
    Column {
        Label("$label · $valueText")
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            onValueChangeFinished = onFinished,
            valueRange = range,
        )
    }
}

@Composable
private fun Label(text: String) {
    Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Chips(content: @Composable () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(Spacing.Small),
    ) {
        content()
    }
}
