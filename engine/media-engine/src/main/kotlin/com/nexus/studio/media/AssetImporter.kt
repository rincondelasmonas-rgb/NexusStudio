package com.nexus.studio.media

import com.nexus.studio.core.common.IdGenerator
import com.nexus.studio.core.files.FileAccess
import com.nexus.studio.core.files.MediaFileRules
import com.nexus.studio.project.Asset
import com.nexus.studio.project.AssetKind

sealed interface ImportOutcome {
    data class Imported(val asset: Asset, val warnings: List<String> = emptyList()) : ImportOutcome

    /** No se importó; [reason] se puede mostrar tal cual al usuario. */
    data class Rejected(val uri: String, val displayName: String?, val reason: String) : ImportOutcome
}

/**
 * Convierte un archivo elegido por el usuario en un [Asset] listo para el
 * proyecto: pide recordar el permiso, valida, lee los metadatos y calcula la
 * huella. No copia el archivo.
 */
class AssetImporter(
    private val files: FileAccess,
    private val probe: MediaProbe,
    private val ids: IdGenerator = IdGenerator.RANDOM,
) {

    /**
     * @param assetId si se indica, el medio conserva ese id (se usa al
     * relocalizar un archivo ausente, para que los clips sigan apuntando a él).
     */
    suspend fun import(uri: String, assetId: String? = null): ImportOutcome {
        val warnings = mutableListOf<String>()
        if (!files.takePersistablePermission(uri)) {
            warnings += "No se pudo recordar el permiso de este archivo; al reabrir el proyecto quizá haya que elegirlo de nuevo."
        }

        val file = files.describe(uri)
            ?: return ImportOutcome.Rejected(uri, null, "No se puede leer el archivo")

        when (val verdict = MediaFileRules.check(file)) {
            is MediaFileRules.Verdict.Rejected -> return ImportOutcome.Rejected(uri, file.displayName, verdict.reason)
            MediaFileRules.Verdict.Plausible -> Unit
        }

        val info = try {
            probe.probe(file)
        } catch (e: MediaProbeException) {
            return ImportOutcome.Rejected(uri, file.displayName, e.message ?: "No se pudo leer el archivo")
        }

        val fingerprint = files.fingerprint(uri)
        if (fingerprint == null) warnings += "No se pudo calcular la huella del archivo."

        val asset = Asset(
            id = assetId ?: ids.newId(),
            uri = uri,
            displayName = file.displayName ?: uri.substringAfterLast('/'),
            sizeBytes = file.sizeBytes ?: 0L,
            kind = if (info.hasVideo) AssetKind.VIDEO else AssetKind.AUDIO,
            duration = info.duration,
            width = info.videoWidth,
            height = info.videoHeight,
            frameRate = info.frameRate,
            videoMime = info.videoMime,
            audioMime = info.audioMime,
            audioSampleRate = info.audioSampleRate,
            fingerprint = fingerprint,
        )
        return ImportOutcome.Imported(asset, warnings)
    }
}
