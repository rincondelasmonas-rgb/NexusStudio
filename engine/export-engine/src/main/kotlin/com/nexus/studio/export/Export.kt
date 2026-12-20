package com.nexus.studio.export

import com.nexus.studio.core.common.FrameRate
import kotlinx.coroutines.flow.Flow

enum class VideoCodec(val mime: String, val label: String) {
    H264("video/avc", "H.264"),
    H265("video/hevc", "H.265"),
}

enum class ExportResolution(val label: String, val width: Int, val height: Int) {
    P720("720p", 1280, 720),
    P1080("1080p", 1920, 1080),
    P1440("1440p", 2560, 1440),
    P2160("4K", 3840, 2160),
}

/** Lo que el dispositivo puede codificar por hardware para un códec. */
data class EncoderSupport(
    val codec: VideoCodec,
    val encoderName: String?,
    val resolutions: List<ExportResolution>,
) {
    val isAvailable: Boolean get() = resolutions.isNotEmpty()
}

/** Detecta qué ofrecer al exportar según el hardware real, sin suponer nada. */
interface CapabilityProbe {
    fun probe(): List<EncoderSupport>
}

data class ExportProfile(
    val codec: VideoCodec,
    val resolution: ExportResolution,
    val frameRate: FrameRate,
    val videoBitrate: Int,
    val audioBitrate: Int,
)

sealed interface ExportProgress {
    data class Running(val fraction: Float) : ExportProgress
    data class Finished(val outputUri: String) : ExportProgress
    data class Failed(val reason: String) : ExportProgress
}

/** Exportación independiente del reproductor; se implementa en la Fase 5. */
interface Exporter {
    fun start(profile: ExportProfile): Flow<ExportProgress>
    fun cancel()
}
