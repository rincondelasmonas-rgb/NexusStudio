package com.nexus.studio.project

import com.nexus.studio.core.common.FrameRate
import com.nexus.studio.timeline.Timeline

/** Versión del formato de proyecto guardado. Sube cuando el formato cambia. */
const val CURRENT_FORMAT_VERSION = 1

data class Resolution(val width: Int, val height: Int) {
    init {
        require(width > 0 && height > 0) { "Resolución inválida: ${width}x$height" }
    }
}

/**
 * Proyecto no destructivo: guarda la descripción de la edición y referencias a
 * los archivos originales (identificadas por assetId), nunca el contenido
 * audiovisual.
 */
data class Project(
    val id: String,
    val name: String,
    val formatVersion: Int = CURRENT_FORMAT_VERSION,
    val resolution: Resolution,
    val frameRate: FrameRate,
    val timeline: Timeline,
)

data class ProjectSummary(
    val id: String,
    val name: String,
    val updatedAtMillis: Long,
)

interface ProjectRepository {
    suspend fun list(): List<ProjectSummary>
    suspend fun load(id: String): Project
    suspend fun save(project: Project)
    suspend fun delete(id: String)
}
