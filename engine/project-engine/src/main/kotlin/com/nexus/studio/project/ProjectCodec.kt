package com.nexus.studio.project

import com.nexus.studio.core.common.FrameRate
import com.nexus.studio.core.common.TimeRange
import com.nexus.studio.core.common.TimeUs
import com.nexus.studio.timeline.BACKGROUND_BLACK
import com.nexus.studio.timeline.BlendMode
import com.nexus.studio.timeline.Clip
import com.nexus.studio.timeline.ClipTransform
import com.nexus.studio.timeline.Crop
import com.nexus.studio.timeline.FitMode
import com.nexus.studio.timeline.Timeline
import com.nexus.studio.timeline.Track
import com.nexus.studio.timeline.TrackType
import java.util.zip.CRC32
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject

/** Problema al leer un proyecto guardado. */
sealed class ProjectFormatException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** Los datos están dañados o incompletos. */
class CorruptProjectException(message: String, cause: Throwable? = null) : ProjectFormatException(message, cause)

/** El proyecto lo guardó una versión más nueva de la app; no se toca para no estropearlo. */
class UnsupportedFormatVersionException(val found: Int, val supported: Int) :
    ProjectFormatException("El proyecto usa el formato $found y esta versión de la app solo entiende hasta el $supported")

/**
 * Paso de actualización de un formato antiguo al siguiente. Trabaja sobre el
 * JSON crudo, así que puede leer proyectos viejos aunque las clases actuales
 * ya no tengan esos campos.
 */
class ProjectMigration(val from: Int, val to: Int, val transform: (JsonObject) -> JsonObject) {
    init {
        require(to > from) { "Una migración debe subir la versión ($from -> $to)" }
    }
}

data class EncodedProject(val formatVersion: Int, val payload: String, val checksum: Long)

/**
 * Migraciones de fábrica. La versión 2 añadió la composición (transformación de
 * cada clip y color de fondo); los proyectos 1 usan los valores por defecto.
 */
val DEFAULT_MIGRATIONS: List<ProjectMigration> = listOf(ProjectMigration(1, 2) { it })

/**
 * Convierte proyectos a texto JSON versionado y de vuelta. Cada texto lleva su
 * versión de formato y una suma de verificación (CRC32) para detectar daños.
 * Lee proyectos antiguos aplicando las [migrations] en cadena.
 */
class ProjectCodec(
    private val migrations: List<ProjectMigration> = DEFAULT_MIGRATIONS,
    private val currentVersion: Int = CURRENT_FORMAT_VERSION,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(project: Project): EncodedProject {
        val payload = json.encodeToString(ProjectDto.serializer(), project.toDto(currentVersion))
        return EncodedProject(currentVersion, payload, checksumOf(payload))
    }

    /**
     * @param checksum suma guardada junto al texto; si es null no se comprueba.
     * @throws CorruptProjectException si los datos no son válidos.
     * @throws UnsupportedFormatVersionException si es de una versión más nueva.
     */
    fun decode(payload: String, checksum: Long?): Project {
        if (checksum != null && checksumOf(payload) != checksum) {
            throw CorruptProjectException("La suma de verificación no coincide")
        }
        var root: JsonObject = try {
            json.parseToJsonElement(payload).jsonObject
        } catch (e: IllegalArgumentException) {
            throw CorruptProjectException("El texto del proyecto no es un JSON válido", e)
        }

        var version = (root["formatVersion"] as? JsonPrimitive)?.intOrNull
            ?: throw CorruptProjectException("Falta la versión del formato")
        if (version > currentVersion) throw UnsupportedFormatVersionException(version, currentVersion)
        if (version < 1) throw CorruptProjectException("Versión de formato inválida: $version")

        while (version < currentVersion) {
            val migration = migrations.firstOrNull { it.from == version }
                ?: throw CorruptProjectException("No hay migración desde la versión $version")
            root = try {
                JsonObject(migration.transform(root) + ("formatVersion" to JsonPrimitive(migration.to)))
            } catch (e: Exception) {
                throw CorruptProjectException("Falló la migración desde la versión $version", e)
            }
            version = migration.to
        }

        return try {
            json.decodeFromJsonElement(ProjectDto.serializer(), root).toDomain()
        } catch (e: IllegalArgumentException) {
            throw CorruptProjectException("Los datos del proyecto no son válidos: ${e.message}", e)
        } catch (e: ArithmeticException) {
            throw CorruptProjectException("Los datos del proyecto no son válidos", e)
        }
    }

    private fun checksumOf(payload: String): Long =
        CRC32().also { it.update(payload.toByteArray(Charsets.UTF_8)) }.value
}

// --- Formato en disco, versión 2 --------------------------------------------------------------
// Son clases separadas del modelo de dominio a propósito: el formato guardado se mantiene
// estable aunque el modelo cambie, y los cambios pasan por una migración explícita.

@Serializable
internal data class ProjectDto(
    val formatVersion: Int,
    val id: String,
    val name: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val width: Int,
    val height: Int,
    val fpsNum: Int,
    val fpsDen: Int,
    val assets: List<AssetDto> = emptyList(),
    val tracks: List<TrackDto> = emptyList(),
    val backgroundColor: Int = BACKGROUND_BLACK,
)

@Serializable
internal data class AssetDto(
    val id: String,
    val uri: String,
    val displayName: String,
    val sizeBytes: Long,
    val kind: String,
    val durationUs: Long,
    val width: Int? = null,
    val height: Int? = null,
    val fpsNum: Int? = null,
    val fpsDen: Int? = null,
    val videoMime: String? = null,
    val audioMime: String? = null,
    val audioSampleRate: Int? = null,
    val fingerprint: String? = null,
)

@Serializable
internal data class TrackDto(
    val id: String,
    val type: String,
    val locked: Boolean = false,
    val hidden: Boolean = false,
    val muted: Boolean = false,
    val clips: List<ClipDto> = emptyList(),
)

@Serializable
internal data class ClipDto(
    val id: String,
    val assetId: String? = null,
    val startUs: Long,
    val endUs: Long,
    val sourceStartUs: Long = 0,
    val transform: TransformDto? = null,
)

@Serializable
internal data class TransformDto(
    val x: Float = 0f,
    val y: Float = 0f,
    val scale: Float = 1f,
    val rotation: Float = 0f,
    val opacity: Float = 1f,
    val fit: String = "FIT",
    val blend: String = "NORMAL",
    val flipH: Boolean = false,
    val flipV: Boolean = false,
    val cropLeft: Float = 0f,
    val cropTop: Float = 0f,
    val cropRight: Float = 0f,
    val cropBottom: Float = 0f,
)

private fun ClipTransform.toDto() = TransformDto(
    positionX, positionY, scale, rotation, opacity, fit.name, blend.name,
    flipHorizontal, flipVertical, crop.left, crop.top, crop.right, crop.bottom,
)

private fun TransformDto.toDomain() = ClipTransform(
    x, y, scale, rotation, opacity, FitMode.valueOf(fit), BlendMode.valueOf(blend),
    flipH, flipV, Crop(cropLeft, cropTop, cropRight, cropBottom),
).sanitized()

private fun Project.toDto(version: Int) = ProjectDto(
    formatVersion = version,
    id = id,
    name = name,
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis,
    width = resolution.width,
    height = resolution.height,
    fpsNum = frameRate.num,
    fpsDen = frameRate.den,
    assets = assets.map { it.toDto() },
    tracks = timeline.tracks.map { it.toDto() },
    backgroundColor = timeline.backgroundColor,
)

private fun Asset.toDto() = AssetDto(
    id = id,
    uri = uri,
    displayName = displayName,
    sizeBytes = sizeBytes,
    kind = kind.name,
    durationUs = duration.value,
    width = width,
    height = height,
    fpsNum = frameRate?.num,
    fpsDen = frameRate?.den,
    videoMime = videoMime,
    audioMime = audioMime,
    audioSampleRate = audioSampleRate,
    fingerprint = fingerprint,
)

private fun Track.toDto() = TrackDto(
    id = id,
    type = type.name,
    locked = locked,
    hidden = hidden,
    muted = muted,
    clips = clips.map {
        ClipDto(
            id = it.id,
            assetId = it.assetId,
            startUs = it.timelineRange.start.value,
            endUs = it.timelineRange.end.value,
            sourceStartUs = it.sourceStart.value,
            transform = it.transform.takeIf { t -> t != ClipTransform.DEFAULT }?.toDto(),
        )
    },
)

private fun ProjectDto.toDomain(): Project {
    val assetList = assets.map { it.toDomain() }
    val assetIds = assetList.map { it.id }.toSet()
    require(assetIds.size == assetList.size) { "Hay medios con el mismo id" }

    val trackList = tracks.map { it.toDomain() }
    require(trackList.map { it.id }.toSet().size == trackList.size) { "Hay pistas con el mismo id" }
    trackList.flatMap { it.clips }.forEach { clip ->
        require(clip.assetId == null || clip.assetId in assetIds) { "El clip ${clip.id} usa un medio que no existe" }
    }

    val rate = FrameRate(fpsNum, fpsDen)
    return Project(
        id = id,
        name = name,
        resolution = Resolution(width, height),
        frameRate = rate,
        timeline = Timeline(rate, trackList, backgroundColor),
        assets = assetList,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis,
    )
}

private fun AssetDto.toDomain(): Asset {
    require(durationUs >= 0) { "Duración negativa en el medio $id" }
    val rate = if (fpsNum != null && fpsDen != null) FrameRate(fpsNum, fpsDen) else null
    return Asset(
        id = id,
        uri = uri,
        displayName = displayName,
        sizeBytes = sizeBytes,
        kind = AssetKind.valueOf(kind),
        duration = TimeUs(durationUs),
        width = width,
        height = height,
        frameRate = rate,
        videoMime = videoMime,
        audioMime = audioMime,
        audioSampleRate = audioSampleRate,
        fingerprint = fingerprint,
    )
}

private fun TrackDto.toDomain() = Track(
    id = id,
    type = TrackType.valueOf(type),
    clips = clips.map {
        Clip(
            id = it.id,
            assetId = it.assetId,
            timelineRange = TimeRange(TimeUs(it.startUs), TimeUs(it.endUs)),
            sourceStart = TimeUs(it.sourceStartUs),
            transform = it.transform?.toDomain() ?: ClipTransform.DEFAULT,
        )
    },
    locked = locked,
    hidden = hidden,
    muted = muted,
)
