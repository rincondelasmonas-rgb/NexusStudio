package com.nexus.studio.project

import com.nexus.studio.core.common.WallClock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

sealed interface SaveState {
    /** Todo está guardado. */
    data object Saved : SaveState

    /** Hay cambios que aún no se guardaron (se guardarán solos en un momento). */
    data object Pending : SaveState

    data object Saving : SaveState

    /** El último intento falló; se reintenta con el siguiente cambio o con [ProjectSession.flush]. */
    data class Failed(val message: String) : SaveState
}

/**
 * Proyecto abierto para editar, con autoguardado.
 *
 * Cada cambio ([update]) se guarda solo tras [debounceMillis] sin más cambios,
 * así que nunca se escribe en disco a cada gesto pero tampoco se pierde más de
 * un par de segundos de trabajo. Cada [autoSnapshotEveryMillis] se guarda
 * además una copia de seguridad.
 *
 * Llamar siempre a [flush] al salir de la pantalla o enviar la app a segundo plano.
 */
class ProjectSession(
    initial: Project,
    private val repository: ProjectRepository,
    private val scope: CoroutineScope,
    private val clock: WallClock = WallClock.SYSTEM,
    private val debounceMillis: Long = 1_500,
    private val autoSnapshotEveryMillis: Long = 5 * 60_000,
) {
    private val _project = MutableStateFlow(initial)
    val project: StateFlow<Project> = _project.asStateFlow()

    private val _saveState = MutableStateFlow<SaveState>(SaveState.Saved)
    val saveState: StateFlow<SaveState> = _saveState.asStateFlow()

    private val saveMutex = Mutex()
    private var pendingJob: Job? = null
    private var revision = 0L
    private var savedRevision = 0L
    private var lastSnapshotAt = clock.nowMillis()

    /** Aplica un cambio al proyecto y programa el guardado. */
    fun update(transform: (Project) -> Project) {
        synchronized(this) {
            _project.update(transform)
            revision++
            _saveState.value = SaveState.Pending
            pendingJob?.cancel()
            pendingJob = scope.launch {
                delay(debounceMillis)
                saveNow(forceSnapshot = null)
            }
        }
    }

    /** Guarda ya mismo si hay cambios pendientes. Devuelve true si todo quedó guardado. */
    suspend fun flush(): Boolean {
        synchronized(this) { pendingJob?.cancel() }
        return saveNow(forceSnapshot = null)
    }

    /**
     * Al cerrar el proyecto: si se cambió algo en esta sesión, guarda ya mismo y
     * crea una copia de seguridad. Si no se tocó nada no escribe nada, para que
     * solo abrir un proyecto no cambie su fecha de modificación.
     */
    suspend fun backup(): Boolean {
        val changed = synchronized(this) {
            pendingJob?.cancel()
            revision > 0L
        }
        if (!changed) return true
        return saveNow(forceSnapshot = SnapshotKind.BACKUP)
    }

    private suspend fun saveNow(forceSnapshot: SnapshotKind?): Boolean = saveMutex.withLock {
        val (snapshotProject, snapshotRevision) = synchronized(this) { _project.value to revision }
        if (snapshotRevision == savedRevision && forceSnapshot == null) return@withLock true

        val now = clock.nowMillis()
        val kind = forceSnapshot ?: if (now - lastSnapshotAt >= autoSnapshotEveryMillis) SnapshotKind.AUTO else null

        _saveState.value = SaveState.Saving
        try {
            // Una escritura en curso no se cancela a medias: se deja terminar.
            val saved = withContext(NonCancellable) { repository.save(snapshotProject, kind) }
            if (kind != null) lastSnapshotAt = now
            synchronized(this) {
                savedRevision = snapshotRevision
                _project.update { it.copy(updatedAtMillis = saved.updatedAtMillis) }
                _saveState.value = if (revision == savedRevision) SaveState.Saved else SaveState.Pending
            }
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _saveState.value = SaveState.Failed(e.message ?: "No se pudo guardar")
            false
        }
    }
}
