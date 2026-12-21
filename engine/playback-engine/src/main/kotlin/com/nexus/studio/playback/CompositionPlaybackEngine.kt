package com.nexus.studio.playback

import android.content.Context
import android.media.AudioAttributes as PlatformAudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.view.Surface
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import com.nexus.studio.core.common.FrameRate
import com.nexus.studio.core.common.TimeUs
import com.nexus.studio.rendering.Compositor
import com.nexus.studio.rendering.CompositorInput
import com.nexus.studio.rendering.FrameGraph
import com.nexus.studio.rendering.RenderLayer
import com.nexus.studio.timeline.Timeline
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * [PlaybackEngine] que compone varias capas: un ExoPlayer por capa visible (y
 * por pista de audio), todos siguiendo a un mismo [TransportClock], y el
 * [Compositor] dibujándolos juntos.
 */
class CompositionPlaybackEngine(
    context: Context,
    private val compositor: Compositor,
) : PlaybackEngine {

    private class Slot(val player: ExoPlayer, val input: CompositorInput?) {
        var clipId: String? = null
        var uri: String? = null
        /** Último instante del original que se le pidió. */
        var sourceUs: Long = 0
        var seekedMs: Long = -1
        var width = 0
        var height = 0
        var active = false
        var failed = false
        val visual: Boolean get() = input != null
    }

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(
            PlatformAudioAttributes.Builder()
                .setUsage(PlatformAudioAttributes.USAGE_MEDIA)
                .setContentType(PlatformAudioAttributes.CONTENT_TYPE_MOVIE)
                .build(),
        )
        .setOnAudioFocusChangeListener { change -> if (change < 0) pause() }
        .build()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var ticker: Job? = null

    private val slots = mutableListOf<Slot>()
    /** Tamaño ya conocido de cada archivo: el reproductor no siempre vuelve a avisarlo. */
    private val sizes = HashMap<String, CanvasSize>()
    private val clock = TransportClock()
    private var timeline = Timeline(FrameRate.FPS_30)
    private var assets = AssetResolver { null }
    private var requestedCanvas: CanvasSize? = null
    private var playing = false
    private var speed = 1f
    private var stalledSinceNanos: Long? = null
    private var maxVisual = MAX_VISUAL_LAYERS
    private var error: String? = null
    private var warning: String? = null
    private var released = false
    private var visibleLayers: List<VisibleLayer> = emptyList()
    private var canvas = CanvasSize(DEFAULT_WIDTH, DEFAULT_HEIGHT)

    private val _state = MutableStateFlow(PlaybackState())
    override val state: StateFlow<PlaybackState> = _state.asStateFlow()

    private val durationUs: Long get() = timeline.duration.value

    override fun load(timeline: Timeline, assets: AssetResolver, canvas: CanvasSize?) {
        if (released) return
        stopPlaying()
        this.timeline = timeline
        this.assets = assets
        requestedCanvas = canvas
        this.canvas = canvas ?: CanvasSize(DEFAULT_WIDTH, DEFAULT_HEIGHT)
        clock.seek(0)
        error = null
        warning = null
        maxVisual = MAX_VISUAL_LAYERS
        sync(forceSeek = true)
    }

    override fun update(timeline: Timeline) {
        if (released) return
        this.timeline = timeline
        error = null
        slots.forEach { slot ->
            if (slot.failed) {
                slot.failed = false
                slot.uri = null
            }
        }
        if (clock.positionUs > durationUs) clock.seek(durationUs)
        sync(forceSeek = false)
    }

    override fun setVideoSurface(surface: Surface?) {
        if (!released) compositor.setOutput(surface)
    }

    override fun onSurfaceChanged() {
        if (!released) compositor.redraw()
    }

    override fun play() {
        if (released || playing || durationUs <= 0) return
        if (audioManager.requestAudioFocus(focusRequest) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return
        if (clock.positionUs >= durationUs) clock.seek(0)
        playing = true
        error = null
        sync(forceSeek = true)
        ticker?.cancel()
        ticker = scope.launch {
            while (isActive) {
                tick()
                delay(TICK_MS)
            }
        }
    }

    override fun pause() {
        if (released || !playing) return
        stopPlaying()
        // Todas las capas se colocan exactamente en el instante en que se paró.
        sync(forceSeek = true)
    }

    override fun seek(position: TimeUs) {
        if (released) return
        clock.seek(position.value.coerceIn(0L, durationUs))
        sync(forceSeek = true)
    }

    override fun stepFrame(forward: Boolean) {
        if (released || durationUs <= 0) return
        pause()
        val target = FrameStepper(timeline.frameRate, TimeUs(durationUs)).step(TimeUs(clock.positionUs), forward)
        seek(target)
    }

    override fun setSpeed(speed: Float) {
        if (released) return
        this.speed = speed.coerceIn(MIN_SPEED, MAX_SPEED)
        slots.forEach { it.player.playbackParameters = PlaybackParameters(this.speed) }
        publish()
    }

    override fun setQuality(quality: PreviewQuality) {
        _state.update { it.copy(quality = quality) }
    }

    override fun release() {
        if (released) return
        stopPlaying()
        released = true
        scope.cancel()
        slots.toList().forEach { discard(it) }
        compositor.release()
        _state.update { it.copy(isPlaying = false, status = PlaybackStatus.IDLE, layers = emptyList()) }
    }

    // --- interno ---------------------------------------------------------------------------------

    private fun stopPlaying() {
        if (playing) audioManager.abandonAudioFocusRequest(focusRequest)
        playing = false
        ticker?.cancel()
        ticker = null
        clock.stop()
        stalledSinceNanos = null
        slots.forEach { it.player.pause() }
    }

    private fun isStalled(now: Long): Boolean {
        val waiting = slots.any { it.active && !it.failed && it.player.playbackState == Player.STATE_BUFFERING }
        if (!waiting) {
            stalledSinceNanos = null
            return false
        }
        val since = stalledSinceNanos ?: now.also { stalledSinceNanos = it }
        // Una capa que no arranca no puede congelar el montaje para siempre.
        return now - since < MAX_STALL_NANOS
    }

    private fun tick() {
        if (!playing) return
        val now = System.nanoTime()
        val hold = isStalled(now)
        clock.advance(now, speed, durationUs, hold)
        if (clock.positionUs >= durationUs) {
            stopPlaying()
            sync(forceSeek = true)
            return
        }
        sync(forceSeek = false, hold = hold)
    }

    /** Pone los reproductores de acuerdo con el instante del reloj y manda el fotograma a dibujar. */
    private fun sync(forceSeek: Boolean, hold: Boolean = false) {
        if (released) return
        // En el instante final se muestra el último fotograma, no un lienzo vacío.
        val at = if (durationUs > 0) clock.positionUs.coerceAtMost(durationUs - 1) else 0L
        val plan = CompositionPlanner.plan(timeline, assets, TimeUs(at), maxVisual)
        if (plan.droppedLayers > 0) {
            warning = "Este teléfono muestra hasta $maxVisual capas de video a la vez; se omiten las de abajo."
        }

        val before = slots.toList()
        val assigned = SlotAssigner.assign(
            before.map { SlotState(it.clipId, it.uri, it.sourceUs, it.visual) },
            plan.cues,
        )
        val used = HashSet<Slot>()
        val layers = mutableListOf<Pair<Slot, Cue>>()

        plan.cues.forEachIndexed { index, cue ->
            val slot = assigned[index]?.let { before[it] } ?: createSlot(cue.visual) ?: return@forEachIndexed
            used += slot
            apply(slot, cue, forceSeek, hold)
            if (cue.visual && cue.active && !slot.failed) layers += slot to cue
        }

        // Se conserva un reproductor libre de cada tipo para reutilizarlo; el resto libera su decodificador.
        var spareVisual = false
        var spareAudio = false
        slots.filter { it !in used }.forEach { slot ->
            slot.active = false
            slot.player.pause()
            val spare = if (slot.visual) !spareVisual && used.count { it.visual } < maxVisual else !spareAudio
            if (!spare || slot.failed) {
                discard(slot)
            } else if (slot.visual) {
                spareVisual = true
            } else {
                spareAudio = true
            }
        }

        if (requestedCanvas == null) {
            layers.firstOrNull { it.first.width > 0 }?.let { canvas = CanvasSize(it.first.width, it.first.height) }
        }
        visibleLayers = layers.map { (slot, cue) -> VisibleLayer(cue.clipId, slot.width, slot.height) }
        compositor.submit(
            FrameGraph(
                canvasWidth = canvas.width,
                canvasHeight = canvas.height,
                backgroundColor = timeline.backgroundColor,
                layers = layers.mapNotNull { (slot, cue) ->
                    slot.input?.takeIf { slot.width > 0 }?.let { RenderLayer(it.id, slot.width, slot.height, cue.transform) }
                },
            ),
        )
        publish()
    }

    private fun apply(slot: Slot, cue: Cue, forceSeek: Boolean, hold: Boolean) {
        val player = slot.player
        val targetMs = -Math.floorDiv(-cue.sourceUs, 1_000L) // hacia arriba: cae dentro del fotograma pedido
        val newFile = slot.uri != cue.uri
        val newClip = slot.clipId != cue.clipId
        val wasActive = slot.active
        val previousUs = slot.sourceUs

        slot.clipId = cue.clipId
        slot.uri = cue.uri
        slot.sourceUs = cue.sourceUs
        slot.active = cue.active

        if (newFile) {
            slot.input?.let { compositor.clearInput(it.id) }
            slot.failed = false
            slot.width = sizes[cue.uri]?.width ?: 0
            slot.height = sizes[cue.uri]?.height ?: 0
            player.setMediaItem(MediaItem.fromUri(cue.uri), targetMs)
            player.prepare()
            slot.seekedMs = targetMs
        }
        if (slot.failed) return
        player.volume = if (cue.audible) 1f else 0f

        val run = playing && cue.active && !hold
        if (!newFile) {
            val driftUs = player.currentPosition * 1_000L - cue.sourceUs
            val jump = when {
                !cue.active -> slot.seekedMs != targetMs
                // En pausa solo se busca si el instante pedido cambió (o se fuerza).
                !playing -> slot.seekedMs != targetMs || (forceSeek && player.currentPosition != targetMs)
                forceSeek -> true
                // Corte limpio: el reproductor ya está donde debe.
                newClip && abs(cue.sourceUs - previousUs) > JUMP_US -> true
                !wasActive -> abs(driftUs) > DRIFT_SEEK_US
                else -> abs(driftUs) > DRIFT_SEEK_US && player.playbackState == Player.STATE_READY
            }
            if (jump) {
                player.seekTo(targetMs)
                slot.seekedMs = targetMs
            }
        }

        // Pequeñas diferencias se corrigen acelerando o frenando un poco, sin saltos.
        val drift = player.currentPosition * 1_000L - cue.sourceUs
        val correction = when {
            !run || abs(drift) < DRIFT_NUDGE_US -> 1f
            drift > 0 -> 0.95f
            else -> 1.05f
        }
        val wanted = speed * correction
        if (abs(player.playbackParameters.speed - wanted) > 0.001f) {
            player.playbackParameters = PlaybackParameters(wanted)
        }
        if (player.playWhenReady != run) player.playWhenReady = run
    }

    private fun createSlot(visual: Boolean): Slot? {
        val input = if (visual) {
            compositor.createInput() ?: run {
                error = "No se pudo iniciar el motor gráfico de este teléfono."
                return null
            }
        } else {
            null
        }
        val player = ExoPlayer.Builder(appContext).build()
        player.setSeekParameters(SeekParameters.EXACT)
        player.setHandleAudioBecomingNoisy(true)
        if (input != null) {
            player.setVideoSurface(input.surface)
        } else {
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true)
                .build()
        }
        val slot = Slot(player, input)
        player.addListener(listenerFor(slot))
        slots += slot
        return slot
    }

    private fun discard(slot: Slot) {
        slots.remove(slot)
        slot.player.release()
        slot.input?.let { compositor.releaseInput(it.id) }
    }

    private fun listenerFor(slot: Slot) = object : Player.Listener {
        override fun onVideoSizeChanged(videoSize: VideoSize) = captureSize(slot)

        override fun onRenderedFirstFrame() = captureSize(slot)

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_READY) captureSize(slot)
            publish()
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY) scope.launch(Dispatchers.Main) { pause() }
        }

        override fun onPlayerError(error: PlaybackException) {
            scope.launch(Dispatchers.Main) { handleError(slot, error) }
        }
    }

    private fun captureSize(slot: Slot) {
        // Se hace fuera del aviso del reproductor para no modificarlo desde dentro.
        scope.launch(Dispatchers.Main) {
            if (released || !slot.visual || slot !in slots) return@launch
            val uri = slot.uri ?: return@launch
            val size = slot.player.videoSize
            if (size.width <= 0 || size.height <= 0) return@launch
            val width = (size.width * size.pixelWidthHeightRatio).roundToInt()
            if (width == slot.width && size.height == slot.height) return@launch
            slot.width = width
            slot.height = size.height
            sizes[uri] = CanvasSize(width, size.height)
            sync(forceSeek = false)
        }
    }

    private fun handleError(slot: Slot, failure: PlaybackException) {
        if (released || slot !in slots) return
        val decoder = failure.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
            failure.errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES
        val visualCount = slots.count { it.visual && it.clipId != null && !it.failed }
        if (decoder && slot.visual && visualCount > 1 && maxVisual > 1) {
            // El teléfono no da para tantos decodificadores a la vez: se baja el límite.
            maxVisual = (visualCount - 1).coerceAtLeast(1)
            discard(slot)
            sync(forceSeek = false)
        } else {
            slot.failed = true
            error = describe(failure)
            publish()
        }
    }

    private fun publish() {
        if (released) return
        val status = when {
            error != null -> PlaybackStatus.ERROR
            slots.any { it.active && !it.failed && it.player.playbackState == Player.STATE_BUFFERING } -> PlaybackStatus.BUFFERING
            durationUs > 0 && clock.positionUs >= durationUs -> PlaybackStatus.ENDED
            durationUs > 0 -> PlaybackStatus.READY
            else -> PlaybackStatus.IDLE
        }
        _state.update {
            it.copy(
                isPlaying = playing,
                position = TimeUs(clock.positionUs),
                duration = TimeUs(durationUs),
                speed = speed,
                status = status,
                videoWidth = canvas.width,
                videoHeight = canvas.height,
                error = error,
                warning = warning,
                layers = visibleLayers,
            )
        }
    }

    private fun describe(failure: PlaybackException): String = when (failure.errorCode) {
        PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND ->
            "No se encuentra el archivo. Puede que se haya movido o borrado."
        PlaybackException.ERROR_CODE_IO_NO_PERMISSION ->
            "No hay permiso para leer el archivo. Vuelve a elegirlo."
        PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES ->
            "Este dispositivo no puede reproducir este formato o esta resolución."
        else -> "No se pudo reproducir el archivo."
    }

    private companion object {
        const val MAX_VISUAL_LAYERS = 3
        const val TICK_MS = 16L
        const val DEFAULT_WIDTH = 1920
        const val DEFAULT_HEIGHT = 1080
        const val JUMP_US = 250_000L
        const val DRIFT_SEEK_US = 300_000L
        const val DRIFT_NUDGE_US = 70_000L
        const val MAX_STALL_NANOS = 4_000_000_000L
        const val MIN_SPEED = 0.25f
        const val MAX_SPEED = 4f
    }
}
