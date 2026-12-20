package com.nexus.studio.audio

import com.nexus.studio.core.common.TimeRange

/** Audio PCM en coma flotante, intercalado por canales. */
class PcmBuffer(
    val samples: FloatArray,
    val sampleRate: Int,
    val channels: Int,
) {
    init {
        require(sampleRate > 0 && channels > 0) { "Formato de audio inválido" }
        require(samples.size % channels == 0) { "Las muestras no son múltiplo de los canales" }
    }

    val frameCount: Int get() = samples.size / channels
}

/** Mezcla todas las pistas de audio de un intervalo en un solo búfer. */
interface AudioMixer {
    fun mix(range: TimeRange): PcmBuffer
}
