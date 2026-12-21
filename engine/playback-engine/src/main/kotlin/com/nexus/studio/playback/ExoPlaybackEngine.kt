package com.nexus.studio.playback

import android.content.Context
import android.view.Surface
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import com.nexus.studio.core.common.FrameRate
import com.nexus.studio.core.common.TimeUs
import com.nexus.studio.timeline.Timeline
import kotlin.math.abs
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
 * [PlaybackEngine] sobre Media3 ExoPlayer. Usa búsqueda exacta para que
 * adelantar o retroceder fotograma a fotograma caiga siempre en el fotograma
 * pedido.
 *
 * Detalle importante: ExoPlayer informa la posición en milisegundos
 * (truncados), pero un fotograma a 30 fps dura 33,3 ms. Si se calculara el
 * siguiente fotograma desde esa posición truncada, a veces el paso no cambiaría
 * nada. Por eso, tras buscar o dar un paso, el motor recuerda el instante exacto
 * pedido ([anchorUs]) y lo usa mientras el reproductor siga ahí.
 */
class ExoPlaybackEngine(context: Context) : PlaybackEngine {

    private val player: ExoPlayer = ExoPlayer.Builder(context.applicationContext).build().apply {
        setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build(),
            /* handleAudioFocus = */ true,
        )
        setSeekParameters(SeekParameters.EXACT)
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var ticker: Job? = null

    private var playlist = Playlist(emptyList())
    private var frameRate: FrameRate = FrameRate.FPS_30
    private var anchorUs: Long? = null
    private var lastError: String? = null
    private var released = false

    private val _state = MutableStateFlow(PlaybackState())
    override val state: StateFlow<PlaybackState> = _state.asStateFlow()

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) startTicker() else stopTicker()
            publish()
        }

        override fun onPlaybackStateChanged(playbackState: Int) = publish()

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int,
        ) = publish()

        override fun onVideoSizeChanged(videoSize: VideoSize) = publish()

        override fun onPlayerError(error: PlaybackException) {
            lastError = describe(error)
            publish()
        }
    }

    init {
        player.addListener(listener)
    }

    override fun load(timeline: Timeline, assets: AssetResolver) {
        if (released) return
        player.pause()
        frameRate = timeline.frameRate
        playlist = PlaylistBuilder.build(timeline, assets)
        anchorUs = null
        lastError = null

        if (playlist.items.isEmpty()) {
            player.clearMediaItems()
        } else {
            player.setMediaItems(playlist.items.map { it.toMediaItem() }, /* resetPosition = */ true)
            player.prepare()
        }
        publish()
    }

    override fun setVideoSurface(surface: Surface?) {
        if (released) return
        if (surface == null) player.clearVideoSurface() else player.setVideoSurface(surface)
    }

    override fun play() {
        if (released || playlist.items.isEmpty()) return
        anchorUs = null
        lastError = null
        if (player.playbackState == Player.STATE_ENDED) player.seekTo(0, 0)
        if (player.playerError != null) player.prepare()
        player.play()
    }

    override fun pause() {
        if (released) return
        player.pause()
        publish()
    }

    override fun seek(position: TimeUs) {
        if (released) return
        val target = TimeUs(position.value.coerceIn(0L, playlist.duration.value))
        val location = playlist.locate(target) ?: return
        player.seekTo(location.index, location.positionMs)
        anchorUs = target.value
        publish()
    }

    override fun stepFrame(forward: Boolean) {
        if (released || playlist.items.isEmpty()) return
        player.pause()
        val current = effectivePositionUs()
        // Sin instante recordado, la posición viene truncada a milisegundos: se compensa a medias.
        val base = if (anchorUs != null) current else TimeUs(current.value + HALF_MILLISECOND_US)
        seek(FrameStepper(frameRate, playlist.duration).step(base, forward))
    }

    override fun setSpeed(speed: Float) {
        if (released) return
        player.setPlaybackSpeed(speed.coerceIn(MIN_SPEED, MAX_SPEED))
        _state.update { it.copy(speed = player.playbackParameters.speed) }
    }

    override fun setQuality(quality: PreviewQuality) {
        _state.update { it.copy(quality = quality) }
    }

    override fun release() {
        if (released) return
        released = true
        stopTicker()
        scope.cancel()
        player.removeListener(listener)
        player.release()
        _state.update { it.copy(isPlaying = false, status = PlaybackStatus.IDLE) }
    }

    // --- interno ---------------------------------------------------------------------------------

    private fun startTicker() {
        if (ticker?.isActive == true) return
        ticker = scope.launch {
            while (isActive) {
                publish()
                delay(TICK_MS)
            }
        }
    }

    private fun stopTicker() {
        ticker?.cancel()
        ticker = null
    }

    private fun reportedPositionUs(): Long {
        val index = player.currentMediaItemIndex
        if (playlist.items.isEmpty() || index !in playlist.items.indices) return 0L
        return playlist.toTimelineTime(index, player.currentPosition).value
    }

    private fun effectivePositionUs(): TimeUs {
        val reported = reportedPositionUs()
        val anchor = anchorUs
        if (anchor != null && !player.isPlaying && abs(reported - anchor) <= ANCHOR_TOLERANCE_US) {
            return TimeUs(anchor)
        }
        anchorUs = null
        return TimeUs(reported)
    }

    private fun publish() {
        if (released) return
        val size = player.videoSize
        val status = when {
            lastError != null -> PlaybackStatus.ERROR
            else -> when (player.playbackState) {
                Player.STATE_BUFFERING -> PlaybackStatus.BUFFERING
                Player.STATE_READY -> PlaybackStatus.READY
                Player.STATE_ENDED -> PlaybackStatus.ENDED
                else -> PlaybackStatus.IDLE
            }
        }
        _state.update {
            it.copy(
                isPlaying = player.isPlaying,
                position = effectivePositionUs(),
                duration = playlist.duration,
                status = status,
                videoWidth = size.width,
                videoHeight = size.height,
                error = lastError,
            )
        }
    }

    private fun PlaylistItem.toMediaItem(): MediaItem =
        MediaItem.Builder()
            .setUri(uri)
            .setMediaId(clipId)
            .setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(startMs)
                    .setEndPositionMs(endMs)
                    .build(),
            )
            .build()

    private fun describe(error: PlaybackException): String = when (error.errorCode) {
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
        const val TICK_MS = 33L
        const val HALF_MILLISECOND_US = 500L
        const val ANCHOR_TOLERANCE_US = 1_500L
        const val MIN_SPEED = 0.25f
        const val MAX_SPEED = 4f
    }
}
