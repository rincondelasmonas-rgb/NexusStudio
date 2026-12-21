package com.nexus.studio.media

import com.nexus.studio.core.common.FrameRate
import com.nexus.studio.core.common.TimeUs
import com.nexus.studio.core.files.FileRef

/** Datos técnicos de un archivo multimedia, leídos del propio archivo. */
data class MediaInfo(
    val duration: TimeUs,
    val videoWidth: Int?,
    val videoHeight: Int?,
    val frameRate: FrameRate?,
    val videoMime: String?,
    val audioMime: String?,
    val audioSampleRate: Int?,
) {
    val hasVideo: Boolean get() = videoMime != null
    val hasAudio: Boolean get() = audioMime != null
}

/** El archivo no se pudo leer como multimedia. [message] está pensado para mostrarse al usuario. */
class MediaProbeException(val reason: Reason, message: String, cause: Throwable? = null) : Exception(message, cause) {
    enum class Reason { UNREADABLE, NO_MEDIA_TRACKS, NO_DURATION }
}

/** Lee los metadatos de un archivo y comprueba que realmente se pueda editar. */
interface MediaProbe {
    /** @throws MediaProbeException si el archivo no es multimedia utilizable. */
    suspend fun probe(file: FileRef): MediaInfo
}
