package com.nexus.studio.project

import com.nexus.studio.core.common.FrameRate
import com.nexus.studio.core.common.TimeUs

enum class AssetKind { VIDEO, AUDIO }

/**
 * Archivo original importado. Solo es una referencia: el contenido audiovisual
 * nunca se copia dentro del proyecto ni de la base de datos.
 *
 * [fingerprint] identifica el contenido (tamaño + hash de un bloque) para
 * detectar que el archivo fue reemplazado por otro distinto.
 */
data class Asset(
    val id: String,
    val uri: String,
    val displayName: String,
    val sizeBytes: Long,
    val kind: AssetKind,
    val duration: TimeUs,
    val width: Int? = null,
    val height: Int? = null,
    val frameRate: FrameRate? = null,
    val videoMime: String? = null,
    val audioMime: String? = null,
    val audioSampleRate: Int? = null,
    val fingerprint: String? = null,
) {
    val hasVideo: Boolean get() = videoMime != null
    val hasAudio: Boolean get() = audioMime != null
}
