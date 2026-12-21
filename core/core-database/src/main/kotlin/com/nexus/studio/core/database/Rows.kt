package com.nexus.studio.core.database

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Un proyecto guardado. Las columnas sueltas (nombre, resolución...) existen
 * para mostrar la biblioteca sin leer el texto completo; el proyecto de verdad
 * está en [payload].
 */
@Entity(tableName = "projects")
data class ProjectRow(
    @PrimaryKey val id: String,
    val name: String,
    val width: Int,
    val height: Int,
    val fpsNum: Int,
    val fpsDen: Int,
    val durationUs: Long,
    val assetCount: Int,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val formatVersion: Int,
    val payload: String,
    val checksum: Long,
)

/** Copia de seguridad de un proyecto. Se borra sola si se borra el proyecto. */
@Entity(
    tableName = "project_snapshots",
    foreignKeys = [
        ForeignKey(
            entity = ProjectRow::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("projectId")],
)
data class SnapshotRow(
    @PrimaryKey(autoGenerate = true) val rowId: Long = 0,
    val projectId: String,
    val createdAtMillis: Long,
    val kind: String,
    val formatVersion: Int,
    val payload: String,
    val checksum: Long,
)

/** Solo las columnas ligeras, para listar proyectos sin cargar el texto completo. */
data class SummaryRow(
    val id: String,
    val name: String,
    val width: Int,
    val height: Int,
    val fpsNum: Int,
    val fpsDen: Int,
    val durationUs: Long,
    val assetCount: Int,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
)
