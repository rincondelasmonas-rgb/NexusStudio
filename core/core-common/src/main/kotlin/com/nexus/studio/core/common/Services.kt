package com.nexus.studio.core.common

import java.util.UUID

/** Reloj de pared inyectable: permite probar el autoguardado y las marcas de tiempo sin esperas reales. */
fun interface WallClock {
    fun nowMillis(): Long

    companion object {
        val SYSTEM = WallClock { System.currentTimeMillis() }
    }
}

/** Generador de identificadores inyectable. */
fun interface IdGenerator {
    fun newId(): String

    companion object {
        val RANDOM = IdGenerator { UUID.randomUUID().toString() }
    }
}

/** Estado de un archivo original usado por un proyecto. */
enum class FileAvailability { AVAILABLE, MISSING, NO_PERMISSION }
