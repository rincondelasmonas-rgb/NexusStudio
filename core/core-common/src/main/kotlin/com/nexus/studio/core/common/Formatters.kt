package com.nexus.studio.core.common

import java.util.Locale

/** Textos para mostrar en la interfaz: tiempos, tamaños y fechas relativas. */
object Formatters {

    private val spanish: Locale = Locale.forLanguageTag("es")

    /** Duración corta: "0:07", "12:03" o "1:02:03". */
    fun duration(time: TimeUs): String {
        val totalSeconds = Math.floorDiv(time.value.coerceAtLeast(0), 1_000_000L)
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return if (hours > 0) {
            String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.ROOT, "%d:%02d", minutes, seconds)
        }
    }

    /** Reloj con milisegundos para el reproductor: "00:03.456" o "1:02:03.456". */
    fun clock(time: TimeUs): String {
        val micros = time.value.coerceAtLeast(0)
        val totalMillis = Math.floorDiv(micros, 1_000L)
        val millis = totalMillis % 1000
        val totalSeconds = totalMillis / 1000
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return if (hours > 0) {
            String.format(Locale.ROOT, "%d:%02d:%02d.%03d", hours, minutes, seconds, millis)
        } else {
            String.format(Locale.ROOT, "%02d:%02d.%03d", minutes, seconds, millis)
        }
    }

    /** Tamaño de archivo con coma decimal: "512 B", "1,5 KB", "12,3 MB", "1,25 GB". */
    fun bytes(size: Long): String {
        val value = size.coerceAtLeast(0).toDouble()
        return when {
            value < 1024 -> "${size.coerceAtLeast(0)} B"
            value < 1024 * 1024 -> String.format(spanish, "%.1f KB", value / 1024)
            value < 1024.0 * 1024 * 1024 -> String.format(spanish, "%.1f MB", value / (1024 * 1024))
            else -> String.format(spanish, "%.2f GB", value / (1024.0 * 1024 * 1024))
        }
    }

    /** Tasa de fotogramas legible: "30 fps", "29,97 fps". */
    fun frameRate(rate: FrameRate): String =
        if (rate.den == 1) "${rate.num} fps" else String.format(spanish, "%.2f fps", rate.asDouble)

    /** "hace un momento", "hace 5 min", "hace 3 h", "hace 2 d", "hace 4 meses". */
    fun relative(thenMillis: Long, nowMillis: Long): String {
        val seconds = ((nowMillis - thenMillis) / 1000).coerceAtLeast(0)
        return when {
            seconds < 60 -> "hace un momento"
            seconds < 3600 -> "hace ${seconds / 60} min"
            seconds < 86_400 -> "hace ${seconds / 3600} h"
            seconds < 60 * 86_400L -> "hace ${seconds / 86_400} d"
            else -> "hace ${seconds / (30 * 86_400L)} meses"
        }
    }
}
