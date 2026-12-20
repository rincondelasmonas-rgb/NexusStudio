package com.nexus.studio.export

import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.os.Build

/**
 * Consulta los codificadores reales del dispositivo con MediaCodecList.
 * Solo cuenta los acelerados por hardware: un codificador por software puede
 * existir pero ser demasiado lento para exportar con comodidad.
 */
class MediaCodecCapabilityProbe : CapabilityProbe {

    override fun probe(): List<EncoderSupport> {
        val encoders = MediaCodecList(MediaCodecList.ALL_CODECS).codecInfos
            .filter { it.isEncoder && isHardware(it) }

        return VideoCodec.entries.map { codec ->
            var bestName: String? = null
            var best: List<ExportResolution> = emptyList()

            for (info in encoders) {
                if (info.supportedTypes.none { it.equals(codec.mime, ignoreCase = true) }) continue
                val caps = runCatching { info.getCapabilitiesForType(codec.mime) }.getOrNull() ?: continue
                val video = caps.videoCapabilities ?: continue
                val supported = ExportResolution.entries.filter {
                    video.areSizeAndRateSupported(it.width, it.height, REFERENCE_FPS)
                }
                if (supported.size > best.size) {
                    best = supported
                    bestName = info.name
                }
            }
            EncoderSupport(codec, bestName, best)
        }
    }

    private fun isHardware(info: MediaCodecInfo): Boolean =
        if (Build.VERSION.SDK_INT >= 29) {
            info.isHardwareAccelerated
        } else {
            !info.name.startsWith("OMX.google.", ignoreCase = true) &&
                !info.name.startsWith("c2.android.", ignoreCase = true)
        }

    private companion object {
        const val REFERENCE_FPS = 30.0
    }
}
