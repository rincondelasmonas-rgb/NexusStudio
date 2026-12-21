package com.nexus.studio.project

import com.nexus.studio.core.common.FrameRate
import com.nexus.studio.core.common.IdGenerator
import com.nexus.studio.core.common.WallClock
import com.nexus.studio.timeline.Timeline
import com.nexus.studio.timeline.Track
import com.nexus.studio.timeline.TrackType

/** Resultado de abrir un proyecto. */
sealed interface OpenResult {
    /** Se abrió sin problemas. */
    data class Opened(val project: Project) : OpenResult

    /** El guardado principal estaba dañado y se restauró la copia de seguridad de [backupAtMillis]. */
    data class Recovered(val project: Project, val backupAtMillis: Long, val reason: String) : OpenResult

    data object NotFound : OpenResult

    /** Lo guardó una versión más nueva de la app. No se modifica nada. */
    data class Unsupported(val foundVersion: Int, val supportedVersion: Int) : OpenResult

    /** Está dañado y no hay ninguna copia de seguridad válida. */
    data class Unrecoverable(val reason: String) : OpenResult
}

interface ProjectRepository {
    suspend fun list(): List<ProjectSummary>
    suspend fun create(name: String, resolution: Resolution, frameRate: FrameRate): Project
    suspend fun open(id: String): OpenResult

    /**
     * Guarda el proyecto y devuelve la copia con la fecha de modificación
     * actualizada. Si [snapshot] no es null, además guarda una copia de seguridad.
     */
    suspend fun save(project: Project, snapshot: SnapshotKind? = null): Project

    suspend fun delete(id: String)
}

/**
 * Implementación del repositorio sobre cualquier [ProjectDocumentStore].
 * Aquí vive la lógica importante: codificar con suma de verificación, detectar
 * daños al abrir y recuperar desde las copias de seguridad.
 */
class DefaultProjectRepository(
    private val store: ProjectDocumentStore,
    private val codec: ProjectCodec = ProjectCodec(),
    private val clock: WallClock = WallClock.SYSTEM,
    private val ids: IdGenerator = IdGenerator.RANDOM,
    private val keepSnapshots: Int = 10,
) : ProjectRepository {

    override suspend fun list(): List<ProjectSummary> =
        store.list().sortedByDescending { it.updatedAtMillis }

    override suspend fun create(name: String, resolution: Resolution, frameRate: FrameRate): Project {
        val now = clock.nowMillis()
        val project = Project(
            id = ids.newId(),
            name = cleanName(name),
            resolution = resolution,
            frameRate = frameRate,
            timeline = Timeline(
                frameRate = frameRate,
                tracks = listOf(Track("v1", TrackType.VIDEO), Track("a1", TrackType.AUDIO)),
            ),
            createdAtMillis = now,
            updatedAtMillis = now,
        )
        store.put(toDocument(project))
        return project
    }

    override suspend fun open(id: String): OpenResult {
        val document = store.get(id) ?: return OpenResult.NotFound

        val failure: CorruptProjectException = try {
            return OpenResult.Opened(codec.decode(document.payload, document.checksum))
        } catch (e: UnsupportedFormatVersionException) {
            return OpenResult.Unsupported(e.found, e.supported)
        } catch (e: CorruptProjectException) {
            e
        }

        for (snapshot in store.snapshots(id)) {
            val recovered = try {
                codec.decode(snapshot.payload, snapshot.checksum)
            } catch (e: ProjectFormatException) {
                continue
            }
            // Se repara el guardado principal para que la próxima apertura sea normal.
            store.put(toDocument(recovered))
            return OpenResult.Recovered(recovered, snapshot.createdAtMillis, failure.message.orEmpty())
        }
        return OpenResult.Unrecoverable(failure.message ?: "Proyecto dañado")
    }

    override suspend fun save(project: Project, snapshot: SnapshotKind?): Project {
        val stamped = project.copy(name = cleanName(project.name), updatedAtMillis = clock.nowMillis())
        val document = toDocument(stamped)
        store.put(document)
        if (snapshot != null) {
            store.addSnapshot(
                StoredSnapshot(
                    projectId = stamped.id,
                    createdAtMillis = stamped.updatedAtMillis,
                    kind = snapshot,
                    formatVersion = document.formatVersion,
                    payload = document.payload,
                    checksum = document.checksum,
                ),
                keepSnapshots,
            )
        }
        return stamped
    }

    override suspend fun delete(id: String) = store.delete(id)

    private fun toDocument(project: Project): StoredDocument {
        val encoded = codec.encode(project)
        return StoredDocument(project.toSummary(), encoded.formatVersion, encoded.payload, encoded.checksum)
    }

    private fun cleanName(name: String): String =
        name.trim().take(MAX_NAME_LENGTH).ifBlank { DEFAULT_NAME }

    private companion object {
        const val MAX_NAME_LENGTH = 80
        const val DEFAULT_NAME = "Proyecto sin nombre"
    }
}
