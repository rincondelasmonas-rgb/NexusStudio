package com.nexus.studio.project

/** Por qué se creó una copia de seguridad. */
enum class SnapshotKind {
    /** Periódica, mientras se edita. */
    AUTO,

    /** Al abrir o cerrar el proyecto. */
    BACKUP,
}

/** El proyecto tal como se guarda: texto ya codificado, con su suma de verificación. */
data class StoredDocument(
    val summary: ProjectSummary,
    val formatVersion: Int,
    val payload: String,
    val checksum: Long,
)

/** Copia de seguridad de un proyecto en un momento dado. */
data class StoredSnapshot(
    val projectId: String,
    val createdAtMillis: Long,
    val kind: SnapshotKind,
    val formatVersion: Int,
    val payload: String,
    val checksum: Long,
)

/**
 * Almacén de bajo nivel (puerto). La implementación con Room vive en
 * core-database; las pruebas usan uno en memoria. No sabe nada del contenido
 * del proyecto: solo guarda texto y datos de resumen.
 */
interface ProjectDocumentStore {
    suspend fun put(document: StoredDocument)
    suspend fun get(id: String): StoredDocument?
    suspend fun list(): List<ProjectSummary>
    suspend fun delete(id: String)

    /** Guarda la copia y conserva solo las [keepLast] más recientes de ese proyecto. */
    suspend fun addSnapshot(snapshot: StoredSnapshot, keepLast: Int)

    /** Copias de un proyecto, de la más reciente a la más antigua. */
    suspend fun snapshots(projectId: String): List<StoredSnapshot>
}
