package com.nexus.studio.feature.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.nexus.studio.core.common.FileAvailability
import com.nexus.studio.core.common.Formatters
import com.nexus.studio.core.common.TimeUs
import com.nexus.studio.core.design.NexusChoiceChip
import com.nexus.studio.core.design.NexusColors
import com.nexus.studio.core.design.NexusOutlinedButton
import com.nexus.studio.core.design.Spacing
import com.nexus.studio.playback.PlaybackState
import com.nexus.studio.timeline.Clip
import com.nexus.studio.timeline.Snapping
import com.nexus.studio.timeline.Timeline
import com.nexus.studio.timeline.Track
import com.nexus.studio.timeline.TrackType
import com.nexus.studio.timeline.TrimEdge
import com.nexus.studio.timeline.locate
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

private val RulerHeight = 28.dp
private val TrackHeight = 56.dp
private val TrackGap = 4.dp
private val HeaderWidth = 64.dp
private val HandleWidth = 22.dp
private val MinClipWidth = 6.dp
private val SnapDistance = 10.dp
private val VideoClipColor = NexusColors.AccentMuted
private val AudioClipColor = Color(0xFF2B5E4B)

private fun usToSeconds(time: TimeUs): Double = time.value / 1_000_000.0
private fun secondsToUs(seconds: Double): TimeUs = TimeUs((seconds * 1_000_000.0).toLong())

/**
 * Línea de tiempo: regla, pistas con sus clips y cabezal.
 *
 * Gestos: tocar un clip lo selecciona; mantenerlo pulsado y arrastrar lo mueve
 * (con imán a los bordes y al cabezal, y a otra pista del mismo tipo si se
 * arrastra en vertical); con el clip seleccionado, sus dos extremos se arrastran
 * para recortar. Tocar o arrastrar la regla mueve el cabezal.
 */
@Composable
internal fun TimelinePanel(
    state: EditorUiState,
    playback: PlaybackState,
    controller: EditorController,
    modifier: Modifier = Modifier,
) {
    val project = state.project ?: return
    val timeline = project.timeline
    val pps = state.pixelsPerSecond
    val density = LocalDensity.current
    val scroll = rememberScrollState()
    var viewportPx by remember { mutableIntStateOf(0) }
    val inTimeline = state.monitor == Monitor.TIMELINE
    val playhead = if (inTimeline) playback.position else TimeUs.ZERO

    val totalSeconds = max(usToSeconds(timeline.duration) + 6.0, 12.0)
    val contentWidth = (totalSeconds * pps).dp
    val lanesHeight = (TrackHeight + TrackGap) * timeline.tracks.size
    val bodyHeight = RulerHeight + lanesHeight

    // Si se está reproduciendo, la vista sigue al cabezal.
    LaunchedEffect(playback.position, playback.isPlaying, inTimeline) {
        if (inTimeline && playback.isPlaying && viewportPx > 0) {
            val headPx = with(density) { (usToSeconds(playback.position) * pps).dp.toPx() }
            val left = scroll.value.toFloat()
            if (headPx > left + viewportPx * 0.9f || headPx < left) {
                scroll.scrollTo((headPx - viewportPx * 0.15f).toInt().coerceAtLeast(0))
            }
        }
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Spacing.Small)) {
        Text(
            text = "Línea de tiempo",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        TimelineToolbar(state, controller, viewportDp = with(density) { viewportPx.toDp().value }, duration = timeline.duration)

        if (!state.hasClips) {
            Text(
                text = "Vacía por ahora. En la lista de medios usa \"Añadir a la línea\" para poner clips aquí.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        SelectedClipInfo(state, timeline)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surface)
                .border(BorderStroke(1.dp, MaterialTheme.colorScheme.outline), MaterialTheme.shapes.medium),
        ) {
            // Cabeceras de pista (fijas; no se desplazan en horizontal).
            Column(modifier = Modifier.width(HeaderWidth)) {
                Spacer(Modifier.height(RulerHeight))
                timeline.tracks.forEachIndexed { index, track ->
                    TrackHeader(track, trackLabel(timeline, index), controller)
                    Spacer(Modifier.height(TrackGap))
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .onSizeChanged { viewportPx = it.width }
                    .horizontalScroll(scroll),
            ) {
                Box(modifier = Modifier.width(contentWidth).height(bodyHeight)) {
                    // Fondo de las pistas.
                    Column(modifier = Modifier.padding(top = RulerHeight)) {
                        timeline.tracks.forEach { track ->
                            Box(
                                modifier = Modifier
                                    .width(contentWidth)
                                    .height(TrackHeight)
                                    .background(if (track.locked) NexusColors.Background else NexusColors.SurfaceRaised)
                                    .pointerInput(Unit) { detectTapGestures { controller.selectClip(null) } },
                            )
                            Spacer(Modifier.height(TrackGap))
                        }
                    }

                    Ruler(contentWidth, totalSeconds, pps, timeline.duration, controller)

                    // Clips.
                    Column(modifier = Modifier.padding(top = RulerHeight)) {
                        timeline.tracks.forEach { track ->
                            Box(modifier = Modifier.width(contentWidth).height(TrackHeight)) {
                                track.clips.forEach { clip ->
                                    key(clip.id) {
                                        ClipView(
                                            clip = clip,
                                            track = track,
                                            timeline = timeline,
                                            state = state,
                                            pps = pps,
                                            playhead = playhead,
                                            controller = controller,
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(TrackGap))
                        }
                    }

                    // Cabezal.
                    if (inTimeline) {
                        Box(
                            modifier = Modifier
                                .offset(x = (usToSeconds(playhead) * pps).dp - 1.dp)
                                .width(2.dp)
                                .height(bodyHeight)
                                .zIndex(5f)
                                .background(MaterialTheme.colorScheme.primary),
                        )
                    }
                }
            }
        }
    }
}

private fun trackLabel(timeline: Timeline, index: Int): String {
    val track = timeline.tracks[index]
    val sameType = timeline.tracks.filter { it.type == track.type }
    val position = sameType.indexOfFirst { it.id == track.id }
    return when (track.type) {
        // Arriba va la capa más alta: V2 encima de V1.
        TrackType.VIDEO -> "V${sameType.size - position}"
        TrackType.AUDIO -> "A${position + 1}"
        TrackType.TEXT -> "T${position + 1}"
        TrackType.OVERLAY -> "S${position + 1}"
    }
}

@Composable
private fun TimelineToolbar(state: EditorUiState, controller: EditorController, viewportDp: Float, duration: TimeUs) {
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(Spacing.Small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NexusChoiceChip(
            label = "Origen",
            selected = state.monitor == Monitor.SOURCE,
            enabled = state.selectedAssetId != null,
            onClick = { state.selectedAssetId?.let(controller::select) },
        )
        NexusChoiceChip(
            label = "Montaje",
            selected = state.monitor == Monitor.TIMELINE,
            onClick = controller::showTimeline,
        )
        NexusOutlinedButton(text = "Deshacer", onClick = controller::undo, enabled = state.canUndo)
        NexusOutlinedButton(text = "Rehacer", onClick = controller::redo, enabled = state.canRedo)
        NexusOutlinedButton(text = "Dividir", onClick = controller::splitAtPlayhead, enabled = state.hasClips)
        NexusOutlinedButton(
            text = "Eliminar",
            onClick = { controller.deleteSelected(closeGap = false) },
            enabled = state.selectedClipId != null,
        )
        NexusOutlinedButton(
            text = "Eliminar y cerrar hueco",
            onClick = { controller.deleteSelected(closeGap = true) },
            enabled = state.selectedClipId != null,
        )
        NexusOutlinedButton(text = "Zoom −", onClick = { controller.setZoom(state.pixelsPerSecond / 1.5f) })
        NexusOutlinedButton(text = "Zoom +", onClick = { controller.setZoom(state.pixelsPerSecond * 1.5f) })
        NexusOutlinedButton(
            text = "Ajustar",
            enabled = state.hasClips && viewportDp > 0f,
            onClick = { controller.setZoom(viewportDp / (usToSeconds(duration).toFloat() + 1f)) },
        )
        NexusOutlinedButton(text = "+ Pista de video", onClick = { controller.addTrack(TrackType.VIDEO) })
        NexusOutlinedButton(text = "+ Pista de audio", onClick = { controller.addTrack(TrackType.AUDIO) })
    }
    val hint = listOfNotNull(
        state.undoLabel?.let { "Deshacer: $it" },
        state.redoLabel?.let { "Rehacer: $it" },
    ).joinToString("  ·  ")
    if (hint.isNotEmpty()) {
        Text(
            text = hint,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SelectedClipInfo(state: EditorUiState, timeline: Timeline) {
    val location = state.selectedClipId?.let { timeline.locate(it) }
    val text = if (location == null) {
        "Toca un clip para seleccionarlo. Mantenlo pulsado para moverlo; arrastra sus extremos para recortar."
    } else {
        val clip = location.clip
        val name = clip.assetId?.let { state.project?.asset(it)?.displayName } ?: "Clip"
        "$name · ${Formatters.clock(clip.timelineRange.start)} – ${Formatters.clock(clip.timelineRange.end)} " +
            "(${Formatters.clock(clip.timelineRange.duration)})"
    }
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun TrackHeader(track: Track, label: String, controller: EditorController) {
    var menuOpen by remember { mutableStateOf(false) }
    val status = listOfNotNull(
        "Bloq.".takeIf { track.locked },
        "Oculta".takeIf { track.hidden },
        "Muda".takeIf { track.muted },
    ).joinToString(" ")
    Box(
        modifier = Modifier
            .width(HeaderWidth)
            .height(TrackHeight)
            .clickable { menuOpen = true }
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Column {
            Text(label, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            if (status.isNotEmpty()) {
                Text(
                    status,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            DropdownMenuItem(
                text = { Text(if (track.locked) "Desbloquear pista" else "Bloquear pista") },
                onClick = {
                    menuOpen = false
                    controller.setTrackLocked(track.id, !track.locked)
                },
            )
            if (track.type == TrackType.VIDEO) {
                DropdownMenuItem(
                    text = { Text("Subir capa") },
                    onClick = {
                        menuOpen = false
                        controller.moveTrack(track.id, up = true)
                    },
                )
                DropdownMenuItem(
                    text = { Text("Bajar capa") },
                    onClick = {
                        menuOpen = false
                        controller.moveTrack(track.id, up = false)
                    },
                )
                DropdownMenuItem(
                    text = { Text(if (track.hidden) "Mostrar pista" else "Ocultar pista") },
                    onClick = {
                        menuOpen = false
                        controller.setTrackHidden(track.id, !track.hidden)
                    },
                )
            }
            DropdownMenuItem(
                text = { Text(if (track.muted) "Activar sonido" else "Silenciar pista") },
                onClick = {
                    menuOpen = false
                    controller.setTrackMuted(track.id, !track.muted)
                },
            )
            DropdownMenuItem(
                text = { Text("Eliminar pista", color = MaterialTheme.colorScheme.error) },
                onClick = {
                    menuOpen = false
                    controller.removeTrack(track.id)
                },
            )
        }
    }
}

/** Regla de tiempo: marcas y etiquetas; tocar o arrastrar sobre ella mueve el cabezal. */
@Composable
private fun Ruler(width: Dp, totalSeconds: Double, pps: Float, duration: TimeUs, controller: EditorController) {
    val density = LocalDensity.current
    val pxPerSecond = with(density) { pps.dp.toPx() }
    val currentPx by rememberUpdatedState(pxPerSecond)
    val currentDuration by rememberUpdatedState(duration)
    val seek = { xPx: Float ->
        val seconds = (xPx / currentPx).toDouble().coerceAtLeast(0.0)
        val time = secondsToUs(seconds)
        controller.seekTimeline(if (time > currentDuration) currentDuration else time)
    }
    val step = remember(pps) {
        listOf(0.5, 1.0, 2.0, 5.0, 10.0, 15.0, 30.0, 60.0, 120.0, 300.0, 600.0)
            .firstOrNull { it * pps >= 56.0 } ?: 1200.0
    }
    val lineColor = MaterialTheme.colorScheme.outline

    Box(
        modifier = Modifier
            .width(width)
            .height(RulerHeight)
            .pointerInput(Unit) { detectTapGestures { seek(it.x) } }
            .pointerInput(Unit) { detectHorizontalDragGestures { change, _ -> change.consume(); seek(change.position.x) } },
    ) {
        Canvas(modifier = Modifier.width(width).height(RulerHeight)) {
            var t = 0.0
            while (t <= totalSeconds) {
                val x = (t * pxPerSecond).toFloat()
                drawLine(lineColor, Offset(x, size.height * 0.55f), Offset(x, size.height), strokeWidth = 1f)
                t += step
            }
        }
        var t = 0.0
        while (t <= totalSeconds) {
            Text(
                text = Formatters.duration(secondsToUs(t)),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.offset(x = (t * pps).dp + 3.dp, y = 2.dp),
                maxLines = 1,
            )
            t += step
        }
    }
}

@Composable
private fun ClipView(
    clip: Clip,
    track: Track,
    timeline: Timeline,
    state: EditorUiState,
    pps: Float,
    playhead: TimeUs,
    controller: EditorController,
) {
    val density = LocalDensity.current
    val pxPerSecond = with(density) { pps.dp.toPx() }
    val minWidthPx = with(density) { MinClipWidth.toPx() }
    val selected = clip.id == state.selectedClipId
    val asset = clip.assetId?.let { state.project?.asset(it) }
    val problem = clip.assetId?.let { state.availability[it] }?.let { it != FileAvailability.AVAILABLE } == true

    val currentClip by rememberUpdatedState(clip)
    val currentTimeline by rememberUpdatedState(timeline)
    val currentTrack by rememberUpdatedState(track)
    val currentPx by rememberUpdatedState(pxPerSecond)
    val currentPlayhead by rememberUpdatedState(playhead)

    var dragX by remember { mutableFloatStateOf(0f) }
    var dragY by remember { mutableFloatStateOf(0f) }
    var trimStart by remember { mutableFloatStateOf(0f) }
    var trimEnd by remember { mutableFloatStateOf(0f) }
    val dragging = dragX != 0f || dragY != 0f

    fun snapPoints() = Snapping.points(currentTimeline, excludingClipId = currentClip.id, extra = listOf(currentPlayhead))
    fun snapThreshold(): TimeUs = secondsToUs(with(density) { SnapDistance.toPx() } / currentPx.toDouble())

    fun commitMove() {
        val c = currentClip
        val tl = currentTimeline
        val rawStart = secondsToUs(usToSeconds(c.timelineRange.start) + dragX / currentPx.toDouble())
        val snapped = Snapping.snapMove(rawStart, c.timelineRange.duration, snapPoints(), snapThreshold()).time
        val newStart = if (snapped < TimeUs.ZERO) TimeUs.ZERO else snapped
        val stride = with(density) { (TrackHeight + TrackGap).toPx() }
        val index = tl.tracks.indexOfFirst { it.id == currentTrack.id }
        val shift = (dragY / stride).roundToInt()
        val target = tl.tracks.getOrNull(index + shift)
            ?.takeIf { it.id != currentTrack.id && it.type == currentTrack.type }
            ?.id
        dragX = 0f
        dragY = 0f
        controller.moveClip(c.id, newStart, target)
    }

    fun commitTrim(edge: TrimEdge) {
        val c = currentClip
        val base = if (edge == TrimEdge.START) c.timelineRange.start else c.timelineRange.end
        val delta = if (edge == TrimEdge.START) trimStart else trimEnd
        val raw = secondsToUs(usToSeconds(base) + delta / currentPx.toDouble())
        val snapped = Snapping.snap(raw, snapPoints(), snapThreshold()).time
        trimStart = 0f
        trimEnd = 0f
        controller.trimClip(c.id, edge, if (snapped < TimeUs.ZERO) TimeUs.ZERO else snapped)
    }

    val leftPx = (usToSeconds(clip.timelineRange.start) * pxPerSecond).toFloat() + dragX + trimStart
    val widthPx = max(
        (usToSeconds(clip.timelineRange.duration) * pxPerSecond).toFloat() - trimStart + trimEnd,
        minWidthPx,
    )
    val shape = RoundedCornerShape(4.dp)

    Box(
        modifier = Modifier
            .offset { IntOffset(leftPx.roundToInt(), dragY.roundToInt()) }
            .width(with(density) { widthPx.toDp() })
            .height(TrackHeight)
            .zIndex(if (dragging) 4f else if (selected) 2f else 1f)
            .padding(vertical = 2.dp)
            .clip(shape)
            .background(if (track.type == TrackType.AUDIO) AudioClipColor else VideoClipColor)
            .border(
                BorderStroke(
                    width = if (selected || problem) 2.dp else 1.dp,
                    color = when {
                        problem -> MaterialTheme.colorScheme.error
                        selected -> NexusColors.OnSurface
                        else -> NexusColors.Outline
                    },
                ),
                shape,
            )
            .pointerInput(clip.id) { detectTapGestures(onTap = { controller.selectClip(currentClip.id) }) }
            .pointerInput(clip.id) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { controller.selectClip(currentClip.id) },
                    onDragEnd = { commitMove() },
                    onDragCancel = {
                        dragX = 0f
                        dragY = 0f
                    },
                    onDrag = { change, amount ->
                        change.consume()
                        dragX += amount.x
                        dragY += amount.y
                    },
                )
            },
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = if (selected) HandleWidth + 2.dp else 6.dp, end = if (selected) HandleWidth else 6.dp),
        ) {
            Text(
                text = asset?.displayName ?: "Clip",
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = Formatters.duration(clip.timelineRange.duration),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.75f),
                fontSize = 10.sp,
                maxLines = 1,
            )
        }

        if (selected) {
            TrimHandle(
                modifier = Modifier.align(Alignment.CenterStart),
                onDrag = { trimStart += it },
                onEnd = { commitTrim(TrimEdge.START) },
                onCancel = { trimStart = 0f },
            )
            TrimHandle(
                modifier = Modifier.align(Alignment.CenterEnd),
                onDrag = { trimEnd += it },
                onEnd = { commitTrim(TrimEdge.END) },
                onCancel = { trimEnd = 0f },
            )
        }
    }
}

@Composable
private fun TrimHandle(
    modifier: Modifier,
    onDrag: (Float) -> Unit,
    onEnd: () -> Unit,
    onCancel: () -> Unit,
) {
    val drag by rememberUpdatedState(onDrag)
    val end by rememberUpdatedState(onEnd)
    val cancel by rememberUpdatedState(onCancel)
    Box(
        modifier = modifier
            .width(HandleWidth)
            .fillMaxHeight()
            .background(NexusColors.OnSurface.copy(alpha = 0.85f))
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragEnd = { end() },
                    onDragCancel = { cancel() },
                    onHorizontalDrag = { change, amount ->
                        change.consume()
                        drag(amount)
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .width(3.dp)
                .height(20.dp)
                .background(NexusColors.Background.copy(alpha = 0.6f)),
        )
    }
}
