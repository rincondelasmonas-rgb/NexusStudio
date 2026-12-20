package com.nexus.studio.core.files

/** Referencia a un archivo del usuario obtenido con el selector del sistema (SAF). */
data class FileRef(
    val uri: String,
    val displayName: String?,
    val sizeBytes: Long?,
)

/** Estado de un archivo original usado por un proyecto. */
enum class FileAvailability { AVAILABLE, MISSING, NO_PERMISSION }
