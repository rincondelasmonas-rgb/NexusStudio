package com.nexus.studio.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert

@Dao
abstract class ProjectDao {

    // Upsert (insertar o actualizar) y NO "reemplazar": reemplazar borraría la fila vieja
    // y, por la clave foránea, también todas las copias de seguridad del proyecto.
    @Upsert
    abstract suspend fun upsertProject(row: ProjectRow)

    @Query("SELECT * FROM projects WHERE id = :id")
    abstract suspend fun project(id: String): ProjectRow?

    @Query(
        "SELECT id, name, width, height, fpsNum, fpsDen, durationUs, assetCount, createdAtMillis, updatedAtMillis " +
            "FROM projects ORDER BY updatedAtMillis DESC",
    )
    abstract suspend fun summaries(): List<SummaryRow>

    @Query("DELETE FROM projects WHERE id = :id")
    abstract suspend fun deleteProject(id: String)

    @Insert
    abstract suspend fun insertSnapshot(row: SnapshotRow): Long

    @Query(
        "DELETE FROM project_snapshots WHERE projectId = :projectId AND rowId NOT IN (" +
            "SELECT rowId FROM project_snapshots WHERE projectId = :projectId " +
            "ORDER BY createdAtMillis DESC, rowId DESC LIMIT :keep)",
    )
    abstract suspend fun trimSnapshots(projectId: String, keep: Int)

    @Query("SELECT * FROM project_snapshots WHERE projectId = :projectId ORDER BY createdAtMillis DESC, rowId DESC")
    abstract suspend fun snapshots(projectId: String): List<SnapshotRow>

    /** Guardar la copia y recortar las antiguas es una sola operación: o se hace todo o nada. */
    @Transaction
    open suspend fun addSnapshotAndTrim(row: SnapshotRow, keep: Int) {
        insertSnapshot(row)
        trimSnapshots(row.projectId, keep)
    }
}
