package com.nexus.studio.feature.editor

import android.view.Surface
import com.nexus.studio.core.common.FileAvailability
import com.nexus.studio.core.common.FrameRate
import com.nexus.studio.core.common.IdGenerator
import com.nexus.studio.core.common.Formatters
import com.nexus.studio.core.common.TimeRange
import com.nexus.studio.core.common.TimeUs
import com.nexus.studio.core.files.FileAccess
import com.nexus.studio.media.AssetImporter
import com.nexus.studio.media.ImportOutcome
import com.nexus.studio.media.ThumbnailProvider
import com.nexus.studio.playback.CanvasSize
import com.nexus.studio.playback.PlaybackEngine
import com.nexus.studio.playback.PlaybackState
import com.nexus.studio.playback.PreviewQuality
import com.nexus.studio.project.Asset
import com.nexus.studio.project.OpenResult
import com.nexus.studio.project.Project
import com.nexus.studio.project.ProjectRepository
import com.nexus.studio.project.ProjectSession
import com.nexus.studio.project.SaveState
import com.nexus.studio.timeline.AddClip
import com.nexus.studio.timeline.AddTrack
import com.nexus.studio.timeline.Clip
import com.nexus.studio.timeline.ClipTransform
import com.nexus.studio.timeline.CompositeCommand
import com.nexus.studio.timeline.ReorderTrack
import com.nexus.studio.timeline.SetBackgroundColor
import com.nexus.studio.timeline.SetClipTransform
import com.nexus.studio.timeline.firstOverlap
import com.nexus.studio.timeline.DeleteClip
import com.nexus.studio.timeline.EditCommand
import com.nexus.studio.timeline.EditRejectedException
import com.nexus.studio.timeline.LinearEditHistory
import com.nexus.studio.timeline.MoveClip
import com.nexus.studio.timeline.RemoveTrack
import com.nexus.studio.timeline.SetTrackFlags
import com.nexus.studio.timeline.SplitClip
import com.nexus.studio.timeline.TrimClip
import com.nexus.studio.timeline.TrimEdge
import com.nexus.studio.timeline.clipAt
import com.nexus.studio.timeline.locate
import com.nexus.studio.timeline.track
import com.nexus.studio.timeline.Timeline
import com.nexus.studio.timeline.Track
import com.nexus.studio.timeline.TrackType
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Aviso para el usuario; el [id] sirve para cerrar uno concreto. */
data class Notice(val id: Long, val text: String, val isError: Boolean)

/** Qué muestra el reproductor: un medio suelto (origen) o el montaje completo (línea de tiempo). */
enum class Monitor { SOURCE, TIMELINE }

data class EditorUiState(
    val loading: Boolean = true,
    /** Si no es null, el proyecto no se pudo abrir y este es el motivo. */
    val fatalError: String? = null,
    val project: Project? = null,
    val saveState: SaveState = SaveState.Saved,
    val availability: Map<String, FileAvailability> = emptyMap(),
    val selectedAssetId: String? = null,
    val importing: Boolean = false,
    val notices: List<Notice> = emptyList(),
    val monitor: Monitor = Monitor.SOURCE,
    val selectedClipId: String? = null,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val undoLabel: String? = null,
    val redoLabel: String? = null,
    /** Zoom de la línea de tiempo: píxeles (dp) por segundo. */
    val pixelsPerSecond: Float = DEFAULT_ZOOM,
    /** Ajuste de imagen que se está probando con el dedo y aún no está en el historial. */
    val draft: TransformDraft? = null,
) {
    /** Transformación que se está viendo de un clip (la de prueba si la hay). */
    fun transformOf(clipId: String): ClipTransform? =
        draft?.takeIf { it.clipId == clipId }?.transform ?: timeline?.locate(clipId)?.clip?.transform

    val selectedAsset: Asset? get() = project?.asset(selectedAssetId ?: return null)
    val timeline: Timeline? get() = project?.timeline
    val hasClips: Boolean get() = timeline?.tracks?.any { it.clips.isNotEmpty() } == true
}

data class TransformDraft(val clipId: String, val transform: ClipTransform)

const val MIN_ZOOM = 10f
const val MAX_ZOOM = 600f
const val DEFAULT_ZOOM = 80f

/**
 * Lógica del editor: abre el proyecto, guarda solo, importa y relocaliza
 * medios y controla el reproductor. Debe crearse y usarse desde el hilo principal.
 *
 * @param appScope ámbito de toda la app, para terminar de guardar aunque la pantalla ya se haya cerrado.
 */
class EditorController(
    private val projectId: String,
    private val repository: ProjectRepository,
    private val importer: AssetImporter,
    private val files: FileAccess,
    val thumbnails: ThumbnailProvider,
    private val engine: PlaybackEngine,
    private val appScope: CoroutineScope,
    private val workDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val ids: IdGenerator = IdGenerator.RANDOM,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val sessionScope = CoroutineScope(SupervisorJob() + workDispatcher)

    private val _state = MutableStateFlow(EditorUiState())
    val state: StateFlow<EditorUiState> = _state.asStateFlow()
    val playback: StateFlow<PlaybackState> get() = engine.state

    private var session: ProjectSession? = null
    private var history: LinearEditHistory? = null
    private val undoLabels = ArrayDeque<String>()
    private val redoLabels = ArrayDeque<String>()
    private var nextNoticeId = 1L
    /** True mientras el reproductor tiene abierto el montaje (y no un medio suelto). */
    private var timelineLoaded = false

    init {
        openProject()
    }

    // --- apertura ---------------------------------------------------------------------------------

    private fun openProject() {
        scope.launch {
            val result = withContext(workDispatcher) {
                try {
                    repository.open(projectId)
                } catch (e: Exception) {
                    null
                }
            }
            when (result) {
                null -> fail("No se pudo abrir el proyecto.")
                is OpenResult.Opened -> start(result.project, null)
                is OpenResult.Recovered -> start(
                    result.project,
                    "El guardado principal estaba dañado. Se recuperó la copia de seguridad de " +
                        Formatters.relative(result.backupAtMillis, System.currentTimeMillis()) + ".",
                )
                OpenResult.NotFound -> fail("Este proyecto ya no existe.")
                is OpenResult.Unsupported -> fail(
                    "Este proyecto se guardó con una versión más nueva de la app (formato ${result.foundVersion}). " +
                        "Actualiza la app para abrirlo; no se ha modificado.",
                )
                is OpenResult.Unrecoverable -> fail(
                    "El proyecto está dañado y no hay ninguna copia de seguridad válida. (${result.reason})",
                )
            }
        }
    }

    private fun fail(message: String) = _state.update { it.copy(loading = false, fatalError = message) }

    private fun start(project: Project, notice: String?) {
        val s = ProjectSession(project, repository, sessionScope)
        session = s
        history = LinearEditHistory(project.timeline)
        _state.update { it.copy(loading = false, project = project) }
        scope.launch { s.project.collect { p -> _state.update { it.copy(project = p) } } }
        scope.launch { s.saveState.collect { st -> _state.update { it.copy(saveState = st) } } }
        if (notice != null) addNotice(notice, isError = false)
        refreshAvailability()
        if (project.timeline.tracks.any { it.clips.isNotEmpty() }) showTimeline()
    }

    // --- archivos ausentes ------------------------------------------------------------------------

    /** Vuelve a comprobar que los archivos originales siguen ahí. Se llama al abrir y al volver a la app. */
    fun refreshAvailability() {
        val project = session?.project?.value ?: return
        scope.launch {
            val map = withContext(workDispatcher) {
                project.assets.associate { it.id to files.availability(it.uri) }
            }
            _state.update { it.copy(availability = map) }
        }
    }

    // --- importar, elegir, quitar, relocalizar ----------------------------------------------------

    fun importFiles(uris: List<String>) {
        val s = session ?: return
        if (uris.isEmpty()) return
        scope.launch {
            _state.update { it.copy(importing = true) }
            var imported = 0
            var first: Asset? = null
            for (uri in uris) {
                if (s.project.value.assets.any { it.uri == uri }) {
                    addNotice("Ese archivo ya está en el proyecto.", isError = false)
                    continue
                }
                val outcome = withContext(workDispatcher) { importer.import(uri) }
                when (outcome) {
                    is ImportOutcome.Rejected -> addNotice(
                        "No se importó ${outcome.displayName ?: "el archivo"}: ${outcome.reason}.",
                        isError = true,
                    )
                    is ImportOutcome.Imported -> {
                        val asset = outcome.asset
                        val twin = s.project.value.assets.firstOrNull {
                            it.fingerprint != null && it.fingerprint == asset.fingerprint
                        }
                        if (twin != null) {
                            addNotice("${asset.displayName} es el mismo archivo que ${twin.displayName}; ya estaba importado.", isError = false)
                            continue
                        }
                        s.update { it.withAsset(asset) }
                        setAvailability(asset.id, FileAvailability.AVAILABLE)
                        outcome.warnings.forEach { addNotice("${asset.displayName}: $it", isError = false) }
                        imported++
                        if (first == null) first = asset
                    }
                }
            }
            _state.update { it.copy(importing = false) }
            if (imported > 0) addNotice(if (imported == 1) "Se importó 1 archivo." else "Se importaron $imported archivos.", isError = false)
            first?.let { select(it.id) }
        }
    }

    /** Muestra el medio en el reproductor (monitor de origen). */
    fun select(assetId: String) {
        val project = session?.project?.value ?: return
        val asset = project.asset(assetId) ?: return
        scope.launch {
            val availability = withContext(workDispatcher) { files.availability(asset.uri) }
            setAvailability(asset.id, availability)
            if (availability != FileAvailability.AVAILABLE) {
                addNotice(
                    "No se puede abrir ${asset.displayName}: " +
                        if (availability == FileAvailability.MISSING) "el archivo no está." else "falta el permiso.",
                    isError = true,
                )
                return@launch
            }
            _state.update { it.copy(selectedAssetId = asset.id, monitor = Monitor.SOURCE) }
            loadInViewer(asset)
        }
    }

    fun removeAsset(assetId: String) {
        val s = session ?: return
        val inSource = _state.value.monitor == Monitor.SOURCE
        if (inSource && _state.value.selectedAssetId == assetId) {
            engine.pause()
            timelineLoaded = false
            engine.load(Timeline(s.project.value.frameRate, emptyList()), { null })
        }
        thumbnails.forget(assetId)
        s.update { it.withoutAsset(assetId) }
        // Quitar un medio también quita sus clips: ese cambio no es deshacible, así que se empieza un historial nuevo.
        history = LinearEditHistory(s.project.value.timeline)
        undoLabels.clear()
        redoLabels.clear()
        _state.update {
            it.copy(
                availability = it.availability - assetId,
                selectedAssetId = it.selectedAssetId.takeIf { id -> id != assetId },
                selectedClipId = it.selectedClipId?.takeIf { id -> s.project.value.timeline.locate(id) != null },
                canUndo = false,
                canRedo = false,
                undoLabel = null,
                redoLabel = null,
            )
        }
        if (!inSource) refreshTimeline()
    }

    /** Apunta un medio ausente a otro archivo, conservando su identidad para que los clips sigan funcionando. */
    fun relink(assetId: String, newUri: String) {
        val s = session ?: return
        val old = s.project.value.asset(assetId) ?: return
        scope.launch {
            when (val outcome = withContext(workDispatcher) { importer.import(newUri, assetId) }) {
                is ImportOutcome.Rejected -> addNotice(
                    "No se pudo usar ${outcome.displayName ?: "ese archivo"}: ${outcome.reason}.",
                    isError = true,
                )
                is ImportOutcome.Imported -> {
                    val asset = outcome.asset
                    val different = old.fingerprint != null && asset.fingerprint != null && old.fingerprint != asset.fingerprint
                    thumbnails.forget(assetId)
                    s.update { it.withAsset(asset) }
                    setAvailability(assetId, FileAvailability.AVAILABLE)
                    outcome.warnings.forEach { addNotice(it, isError = false) }
                    addNotice(
                        if (different) {
                            "Archivo relocalizado, pero parece distinto al original. Comprueba que sea el correcto."
                        } else {
                            "Archivo relocalizado: ${asset.displayName}."
                        },
                        isError = different,
                    )
                    if (_state.value.monitor == Monitor.SOURCE && _state.value.selectedAssetId == assetId) {
                        loadInViewer(asset)
                    } else if (_state.value.monitor == Monitor.TIMELINE) {
                        refreshTimeline()
                    }
                }
            }
        }
    }

    fun rename(name: String) {
        val clean = name.trim().take(80)
        if (clean.isNotEmpty()) session?.update { it.copy(name = clean) }
    }

    private fun loadInViewer(asset: Asset) {
        val rate = asset.frameRate ?: session?.project?.value?.frameRate ?: FrameRate.FPS_30
        val track = Track(
            id = "viewer",
            type = if (asset.hasVideo) TrackType.VIDEO else TrackType.AUDIO,
            clips = listOf(Clip("viewer-clip", asset.id, TimeRange(TimeUs.ZERO, asset.duration))),
        )
        timelineLoaded = false
        engine.load(Timeline(rate, listOf(track)), { id -> session?.project?.value?.asset(id)?.uri })
    }

    // --- línea de tiempo ------------------------------------------------------------------------------

    /** Cambia el reproductor al montaje completo. */
    fun showTimeline() {
        if (_state.value.monitor == Monitor.TIMELINE && !_state.value.loading && timelineLoaded) return
        _state.update { it.copy(monitor = Monitor.TIMELINE) }
        loadTimeline()
    }

    private fun loadTimeline() {
        val project = session?.project?.value ?: return
        engine.load(
            project.timeline,
            { id -> session?.project?.value?.asset(id)?.uri },
            CanvasSize(project.resolution.width, project.resolution.height),
        )
        timelineLoaded = true
    }

    /** Refleja en la vista previa los cambios del montaje sin perder la posición. */
    private fun refreshTimeline() {
        if (!timelineLoaded) return loadTimeline()
        val timeline = session?.project?.value?.timeline ?: return
        engine.update(timeline)
    }

    /** Aplica una edición: la registra en el historial, guarda el proyecto y actualiza la vista previa. */
    private fun edit(command: EditCommand): Boolean {
        val h = history ?: return false
        val before = h.timeline
        try {
            h.execute(command)
        } catch (e: EditRejectedException) {
            addNotice(e.message ?: "No se pudo hacer esa edición.", isError = true)
            return false
        }
        if (h.timeline == before) return true // no cambió nada: no ensucia el historial
        undoLabels.addLast(command.label)
        if (undoLabels.size > MAX_HISTORY) undoLabels.removeFirst()
        redoLabels.clear()
        commitTimeline()
        return true
    }

    private fun commitTimeline() {
        val h = history ?: return
        val s = session ?: return
        val timeline = h.timeline
        if (s.project.value.timeline != timeline) s.update { it.copy(timeline = timeline) }
        _state.update {
            it.copy(
                monitor = Monitor.TIMELINE,
                draft = null,
                selectedClipId = it.selectedClipId?.takeIf { id -> timeline.locate(id) != null },
                canUndo = h.canUndo,
                canRedo = h.canRedo,
                undoLabel = undoLabels.lastOrNull(),
                redoLabel = redoLabels.lastOrNull(),
            )
        }
        refreshTimeline()
    }

    fun undo() {
        val h = history ?: return
        if (!h.canUndo) return
        h.undo()
        undoLabels.removeLastOrNull()?.let { redoLabels.addLast(it) }
        commitTimeline()
    }

    fun redo() {
        val h = history ?: return
        if (!h.canRedo) return
        h.redo()
        redoLabels.removeLastOrNull()?.let { undoLabels.addLast(it) }
        commitTimeline()
    }

    fun selectClip(clipId: String?) {
        if (_state.value.draft?.clipId != clipId) commitTransform()
        _state.update { it.copy(selectedClipId = clipId) }
    }

    // --- composición ----------------------------------------------------------------------------------

    /** Muestra un ajuste sin guardarlo todavía (mientras se arrastra un control). */
    fun previewTransform(clipId: String, transform: ClipTransform) {
        val h = history ?: return
        if (_state.value.monitor != Monitor.TIMELINE) return
        val clean = transform.sanitized()
        val preview = try {
            SetClipTransform(clipId, clean).apply(h.timeline)
        } catch (e: EditRejectedException) {
            addNotice(e.message ?: "No se pudo ajustar.", isError = true)
            return
        }
        engine.pause()
        _state.update { it.copy(draft = TransformDraft(clipId, clean)) }
        engine.update(preview)
    }

    /** Guarda el ajuste que se estaba probando como un solo paso de deshacer. */
    fun commitTransform() {
        val draft = _state.value.draft ?: return
        _state.update { it.copy(draft = null) }
        edit(SetClipTransform(draft.clipId, draft.transform))
    }

    fun setTransform(clipId: String, transform: ClipTransform) {
        _state.update { it.copy(draft = null) }
        edit(SetClipTransform(clipId, transform))
    }

    fun setBackground(color: Int) { edit(SetBackgroundColor(color)) }

    fun moveTrack(trackId: String, up: Boolean) { edit(ReorderTrack(trackId, up)) }

    /**
     * Pone el video como capa encima de lo que haya en el cabezal, a media
     * escala. Usa una pista libre que quede por encima o crea una nueva.
     */
    fun addAsLayer(assetId: String) {
        val h = history ?: return
        val project = session?.project?.value ?: return
        val asset = project.asset(assetId) ?: return
        if (!asset.hasVideo || asset.duration.value <= 0) {
            addNotice("Solo un video puede ser una capa.", isError = true)
            return
        }
        val rate = project.frameRate
        val start = if (_state.value.monitor == Monitor.TIMELINE) {
            rate.frameToTime(rate.timeToFrame(engine.state.value.position))
        } else {
            TimeUs.ZERO
        }
        val range = TimeRange(start, start + asset.duration)
        val video = h.timeline.tracks.filter { it.type == TrackType.VIDEO }
        // La lista va de arriba abajo: solo sirven las pistas por encima de todo lo que ocupa ese tramo.
        val free = video.takeWhile { it.firstOverlap(range) == null }.lastOrNull { !it.locked && !it.hidden }
        val base = video.any { it.firstOverlap(range) != null }
        val clip = Clip(
            id = ids.newId(),
            assetId = asset.id,
            timelineRange = range,
            transform = if (base) ClipTransform(scale = 0.5f) else ClipTransform.DEFAULT,
        )
        val command = if (free != null) {
            AddClip(free.id, clip)
        } else {
            if (video.size >= MAX_TRACKS_PER_TYPE) {
                addNotice("Ya hay $MAX_TRACKS_PER_TYPE pistas de video, que es el máximo.", isError = true)
                return
            }
            val track = Track(ids.newId(), TrackType.VIDEO)
            CompositeCommand("Añadir capa", listOf(AddTrack(track, 0), AddClip(track.id, clip)))
        }
        if (edit(command)) {
            _state.update { it.copy(selectedClipId = clip.id) }
            engine.seek(start)
        }
    }

    fun setZoom(pixelsPerSecond: Float) =
        _state.update { it.copy(pixelsPerSecond = pixelsPerSecond.coerceIn(MIN_ZOOM, MAX_ZOOM)) }

    /** Mueve el cabezal por la línea de tiempo (cambiando antes al montaje si se estaba viendo un medio). */
    fun seekTimeline(position: TimeUs) {
        if (_state.value.monitor != Monitor.TIMELINE) showTimeline()
        engine.pause()
        engine.seek(position)
    }

    /** Pone el medio al final de la pista que le corresponde (video, o audio si no tiene imagen). */
    fun addToTimeline(assetId: String) {
        val h = history ?: return
        val project = session?.project?.value ?: return
        val asset = project.asset(assetId) ?: return
        if (asset.duration.value <= 0) {
            addNotice("${asset.displayName} no tiene duración y no se puede añadir.", isError = true)
            return
        }
        val type = if (asset.hasVideo) TrackType.VIDEO else TrackType.AUDIO
        // La pista principal es la de abajo (V1); las de encima son capas.
        val candidates = h.timeline.tracks.filter { it.type == type && !it.locked }
        val track = if (type == TrackType.VIDEO) candidates.lastOrNull() else candidates.firstOrNull()
        if (track == null) {
            addNotice(
                if (type == TrackType.VIDEO) "No hay ninguna pista de video libre. Añade una o desbloquéala." else "No hay ninguna pista de audio libre. Añade una o desbloquéala.",
                isError = true,
            )
            return
        }
        val start = track.clips.maxOfOrNull { it.timelineRange.end } ?: TimeUs.ZERO
        val clip = Clip(ids.newId(), asset.id, TimeRange(start, start + asset.duration))
        if (edit(AddClip(track.id, clip))) {
            _state.update { it.copy(selectedClipId = clip.id) }
            engine.seek(start)
        }
    }

    /** Corta en el cabezal el clip seleccionado, o el que haya bajo el cabezal si no hay ninguno seleccionado. */
    fun splitAtPlayhead() {
        val h = history ?: return
        val project = session?.project?.value ?: return
        if (_state.value.monitor != Monitor.TIMELINE) {
            addNotice("Para cortar, mira primero la línea de tiempo.", isError = false)
            return
        }
        val timeline = h.timeline
        // El corte cae exactamente en un fotograma.
        val rate = project.frameRate
        val at = rate.frameToTime(rate.timeToFrame(engine.state.value.position))
        val selected = _state.value.selectedClipId?.let { timeline.locate(it) }
        val target = if (selected != null && at in selected.clip.timelineRange) {
            selected.clip
        } else {
            timeline.tracks.firstNotNullOfOrNull { t -> timeline.clipAt(t.id, at) }
        }
        if (target == null) {
            addNotice("Pon el cabezal sobre el clip que quieres cortar.", isError = true)
            return
        }
        val rightId = ids.newId()
        if (edit(SplitClip(target.id, at, rightId))) _state.update { it.copy(selectedClipId = rightId) }
    }

    fun deleteSelected(closeGap: Boolean) {
        val id = _state.value.selectedClipId
        if (id == null) {
            addNotice("Toca un clip para seleccionarlo.", isError = false)
            return
        }
        if (edit(DeleteClip(id, ripple = closeGap))) _state.update { it.copy(selectedClipId = null) }
    }

    fun moveClip(clipId: String, newStart: TimeUs, targetTrackId: String?) {
        edit(MoveClip(clipId, newStart, targetTrackId))
    }

    fun trimClip(clipId: String, edge: TrimEdge, newTime: TimeUs) {
        val timeline = history?.timeline ?: return
        val assetId = timeline.locate(clipId)?.clip?.assetId
        val sourceDuration = assetId?.let { session?.project?.value?.asset(it)?.duration }
        edit(TrimClip(clipId, edge, newTime, sourceDuration))
    }

    fun addTrack(type: TrackType) {
        val h = history ?: return
        val count = h.timeline.tracks.count { it.type == type }
        if (count >= MAX_TRACKS_PER_TYPE) {
            addNotice("Ya hay $MAX_TRACKS_PER_TYPE pistas de ese tipo, que es el máximo.", isError = true)
            return
        }
        // Las pistas de video nuevas van arriba (capa superior); las de audio, abajo.
        val index = if (type == TrackType.VIDEO) 0 else null
        edit(AddTrack(Track(ids.newId(), type), index))
    }

    fun removeTrack(trackId: String) {
        val track = history?.timeline?.track(trackId) ?: return
        if (track.clips.isNotEmpty()) {
            addNotice("Vacía la pista antes de eliminarla (tiene ${track.clips.size} clips).", isError = true)
            return
        }
        edit(RemoveTrack(trackId))
    }

    fun setTrackLocked(trackId: String, locked: Boolean) { edit(SetTrackFlags(trackId, locked = locked)) }
    fun setTrackHidden(trackId: String, hidden: Boolean) { edit(SetTrackFlags(trackId, hidden = hidden)) }
    fun setTrackMuted(trackId: String, muted: Boolean) { edit(SetTrackFlags(trackId, muted = muted)) }

    // --- reproductor --------------------------------------------------------------------------------

    fun setSurface(surface: Surface?) = engine.setVideoSurface(surface)
    fun onSurfaceChanged() = engine.onSurfaceChanged()
    fun play() = engine.play()
    fun pause() = engine.pause()
    fun seek(position: TimeUs) = engine.seek(position)
    fun stepFrame(forward: Boolean) = engine.stepFrame(forward)
    fun setSpeed(speed: Float) = engine.setSpeed(speed)
    fun setQuality(quality: PreviewQuality) = engine.setQuality(quality)

    // --- guardado y avisos --------------------------------------------------------------------------

    /** Reintenta un guardado que falló. */
    fun retrySave() {
        val s = session ?: return
        scope.launch { withContext(workDispatcher) { s.flush() } }
    }

    fun dismissNotice(id: Long) = _state.update { st -> st.copy(notices = st.notices.filterNot { it.id == id }) }

    /** La app pasa a segundo plano: pausa y guarda ya, por si el sistema cierra el proceso. */
    fun onBackground() {
        engine.pause()
        val s = session ?: return
        appScope.launch { s.flush() }
    }

    /** Se sale del editor: libera el reproductor y termina de guardar con una copia de seguridad. */
    fun close() {
        val s = session
        engine.release()
        scope.cancel()
        sessionScope.cancel()
        if (s != null) appScope.launch { s.backup() }
    }

    private fun setAvailability(assetId: String, availability: FileAvailability) =
        _state.update { it.copy(availability = it.availability + (assetId to availability)) }

    private fun addNotice(text: String, isError: Boolean) =
        _state.update { it.copy(notices = (it.notices + Notice(nextNoticeId++, text, isError)).takeLast(MAX_NOTICES)) }

    private companion object {
        const val MAX_NOTICES = 4
        const val MAX_TRACKS_PER_TYPE = 8
        const val MAX_HISTORY = 200
    }
}
