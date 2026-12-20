package com.nexus.studio.media

import com.nexus.studio.core.common.FrameRate
import com.nexus.studio.core.common.TimeUs
import com.nexus.studio.core.files.FileRef

/** Datos técnicos de un archivo multimedia importado. */
data class MediaInfo(
    val file: FileRef,
    val duration: TimeUs,
    val videoWidth: Int?,
    val videoHeight: Int?,
    val frameRate: FrameRate?,
    val videoMime: String?,
    val audioMime: String?,
    val audioSampleRate: Int?,
)

/** Lee los metadatos de un archivo y valida que se pueda editar. */
interface MediaProbe {
    suspend fun probe(file: FileRef): MediaInfo
}
