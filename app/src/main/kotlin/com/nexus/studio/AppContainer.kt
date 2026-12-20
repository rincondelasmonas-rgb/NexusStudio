package com.nexus.studio

import com.nexus.studio.export.CapabilityProbe
import com.nexus.studio.export.MediaCodecCapabilityProbe

/**
 * Contenedor de dependencias de la app. Aquí es el único lugar donde se eligen
 * las implementaciones concretas de las interfaces de los motores; el resto del
 * código solo conoce las interfaces. Se amplía fase a fase.
 */
class AppContainer {
    val capabilityProbe: CapabilityProbe by lazy { MediaCodecCapabilityProbe() }
}
