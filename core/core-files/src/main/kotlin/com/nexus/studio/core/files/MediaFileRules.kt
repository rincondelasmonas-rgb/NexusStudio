package com.nexus.studio.core.files

/** Primera comprobación, barata, de si un archivo puede ser un video o un audio. */
object MediaFileRules {

    private val mediaExtensions = setOf(
        "mp4", "m4v", "mov", "mkv", "webm", "3gp", "3g2", "ts", "avi",
        "mp3", "m4a", "aac", "wav", "flac", "ogg", "oga", "opus", "amr", "mka",
    )

    sealed interface Verdict {
        /** Podría ser multimedia; la lectura real decide después. */
        data object Plausible : Verdict

        data class Rejected(val reason: String) : Verdict
    }

    /**
     * Descarta lo que claramente no es video ni audio (imágenes, PDFs...). Si el
     * tipo es dudoso (algunos proveedores no lo informan), mira la extensión.
     */
    fun check(file: FileRef): Verdict {
        val size = file.sizeBytes
        if (size != null && size <= 0L) return Verdict.Rejected("El archivo está vacío")

        val mime = file.mimeType?.lowercase()
        if (mime != null && (mime.startsWith("video/") || mime.startsWith("audio/"))) return Verdict.Plausible
        if (mime == "application/ogg" || mime == "application/mp4") return Verdict.Plausible

        val vague = mime == null || mime == "application/octet-stream"
        if (vague) {
            val extension = file.displayName?.substringAfterLast('.', "")?.lowercase().orEmpty()
            if (extension in mediaExtensions) return Verdict.Plausible
            return Verdict.Rejected("No se reconoce como video ni audio")
        }
        return Verdict.Rejected("No es un video ni un audio ($mime)")
    }
}
