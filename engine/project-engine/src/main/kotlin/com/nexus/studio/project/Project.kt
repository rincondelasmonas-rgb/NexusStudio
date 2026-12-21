package com.nexus.studio.project

import com.nexus.studio.core.common.FrameRate
import com.nexus.studio.core.common.TimeUs
import com.nexus.studio.timeline.Timeline

/** Versión del formato de proyecto guardado. Sube cuando el formato cambia. */
const val CURRENT_FORMAT_VERSION = 1

data class Resolution(val width: Int, val height: Int) {
    init {
        require(width > 0 && height > 0) { "Resolución inválida: ${width}x$height" }
    }

    override fun toString(): String = "${width}x$height"
}

/**
 * Proyecto no destructivo: guarda la descripción de la edición y referencias a
 * los archivos originales ([assets]), nunca el contenido audiovisual.
 */
data class Project(
    val id: String,
    val name: String,
    val resolution: Resolution,
    val frameRate: FrameRate,
    val timeline: Timeline,
    val assets: List<Asset> = emptyList(),
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
) {
    fun asset(id: String): Asset? = assets.firstOrNull { it.id == id }

    /** Añade el medio, o lo reemplaza si ya existe uno con el mismo id (por ejemplo al relocalizarlo). */
    fun withAsset(asset: Asset): Project {
        val exists = assets.any { it.id == asset.id }
        val newAssets = if (exists) assets.map { if (it.id == asset.id) asset else it } else assets + asset
        return copy(assets = newAssets)
    }

    /** Quita el medio y también los clips que lo usaban, para no dejar referencias rotas. */
    fun withoutAsset(assetId: String): Project = copy(
        assets = assets.filterNot { it.id == assetId },
        timeline = timeline.copy(
            tracks = timeline.tracks.map { track ->
                track.copy(clips = track.clips.filterNot { it.assetId == assetId })
            },
        ),
    )

    /** Cuántos clips usan este medio. */
    fun clipCountFor(assetId: String): Int =
        timeline.tracks.sumOf { track -> track.clips.count { it.assetId == assetId } }

    fun toSummary(): ProjectSummary = ProjectSummary(
        id = id,
        name = name,
        resolution = resolution,
        frameRate = frameRate,
        duration = timeline.duration,
        assetCount = assets.size,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis,
    )
}

/** Datos ligeros de un proyecto para la biblioteca; no hace falta cargar todo el proyecto. */
data class ProjectSummary(
    val id: String,
    val name: String,
    val resolution: Resolution,
    val frameRate: FrameRate,
    val duration: TimeUs,
    val assetCount: Int,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
)
