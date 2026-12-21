package com.nexus.studio.core.database

import com.nexus.studio.core.common.FrameRate
import com.nexus.studio.core.common.TimeUs
import com.nexus.studio.project.ProjectDocumentStore
import com.nexus.studio.project.ProjectSummary
import com.nexus.studio.project.Resolution
import com.nexus.studio.project.SnapshotKind
import com.nexus.studio.project.StoredDocument
import com.nexus.studio.project.StoredSnapshot

/** Almacén de proyectos sobre Room. No contiene lógica: solo traduce entre filas y documentos. */
class RoomProjectDocumentStore(private val dao: ProjectDao) : ProjectDocumentStore {

    override suspend fun put(document: StoredDocument) = dao.upsertProject(document.toRow())

    override suspend fun get(id: String): StoredDocument? = dao.project(id)?.toDocument()

    override suspend fun list(): List<ProjectSummary> = dao.summaries().map { it.toSummary() }

    override suspend fun delete(id: String) = dao.deleteProject(id)

    override suspend fun addSnapshot(snapshot: StoredSnapshot, keepLast: Int) =
        dao.addSnapshotAndTrim(snapshot.toRow(), keepLast.coerceAtLeast(1))

    override suspend fun snapshots(projectId: String): List<StoredSnapshot> =
        dao.snapshots(projectId).map { it.toSnapshot() }
}

internal fun StoredDocument.toRow() = ProjectRow(
    id = summary.id,
    name = summary.name,
    width = summary.resolution.width,
    height = summary.resolution.height,
    fpsNum = summary.frameRate.num,
    fpsDen = summary.frameRate.den,
    durationUs = summary.duration.value,
    assetCount = summary.assetCount,
    createdAtMillis = summary.createdAtMillis,
    updatedAtMillis = summary.updatedAtMillis,
    formatVersion = formatVersion,
    payload = payload,
    checksum = checksum,
)

internal fun ProjectRow.toDocument() = StoredDocument(
    summary = ProjectSummary(
        id = id,
        name = name,
        resolution = Resolution(width, height),
        frameRate = FrameRate(fpsNum, fpsDen),
        duration = TimeUs(durationUs),
        assetCount = assetCount,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis,
    ),
    formatVersion = formatVersion,
    payload = payload,
    checksum = checksum,
)

internal fun SummaryRow.toSummary() = ProjectSummary(
    id = id,
    name = name,
    resolution = Resolution(width, height),
    frameRate = FrameRate(fpsNum, fpsDen),
    duration = TimeUs(durationUs),
    assetCount = assetCount,
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis,
)

internal fun StoredSnapshot.toRow() = SnapshotRow(
    projectId = projectId,
    createdAtMillis = createdAtMillis,
    kind = kind.name,
    formatVersion = formatVersion,
    payload = payload,
    checksum = checksum,
)

internal fun SnapshotRow.toSnapshot() = StoredSnapshot(
    projectId = projectId,
    createdAtMillis = createdAtMillis,
    kind = SnapshotKind.entries.firstOrNull { it.name == kind } ?: SnapshotKind.AUTO,
    formatVersion = formatVersion,
    payload = payload,
    checksum = checksum,
)
