package com.nexus.studio.media

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.nexus.studio.core.common.FrameRate
import com.nexus.studio.core.common.TimeUs
import com.nexus.studio.core.files.FileRef
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Lee los metadatos con MediaExtractor (pistas, tamaño, tasa de fotogramas) y
 * MediaMetadataRetriever (rotación y datos de respaldo).
 */
class AndroidMediaProbe(context: Context) : MediaProbe {

    private val appContext = context.applicationContext

    private class Container(val rotation: Int, val durationUs: Long?, val captureFps: Double?)

    override suspend fun probe(file: FileRef): MediaInfo = withContext(Dispatchers.IO) {
        val uri = Uri.parse(file.uri)

        var duration = 0L
        var videoMime: String? = null
        var width: Int? = null
        var height: Int? = null
        var fps: Double? = null
        var audioMime: String? = null
        var sampleRate: Int? = null

        val extractor = MediaExtractor()
        try {
            try {
                extractor.setDataSource(appContext, uri, null)
            } catch (e: Exception) {
                throw MediaProbeException(
                    MediaProbeException.Reason.UNREADABLE,
                    "No se pudo abrir el archivo. Puede estar dañado o tener un formato no compatible.",
                    e,
                )
            }
            for (index in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(index)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                if (format.containsKey(MediaFormat.KEY_DURATION)) {
                    duration = maxOf(duration, format.getLong(MediaFormat.KEY_DURATION))
                }
                if (mime.startsWith("video/") && videoMime == null) {
                    videoMime = mime
                    width = format.intOrNull(MediaFormat.KEY_WIDTH)
                    height = format.intOrNull(MediaFormat.KEY_HEIGHT)
                    fps = format.numberOrNull(MediaFormat.KEY_FRAME_RATE)
                } else if (mime.startsWith("audio/") && audioMime == null) {
                    audioMime = mime
                    sampleRate = format.intOrNull(MediaFormat.KEY_SAMPLE_RATE)
                }
            }
        } finally {
            extractor.release()
        }

        if (videoMime == null && audioMime == null) {
            throw MediaProbeException(
                MediaProbeException.Reason.NO_MEDIA_TRACKS,
                "El archivo no contiene video ni audio que se pueda editar.",
            )
        }

        val container = readContainer(uri)
        if (duration <= 0L) duration = container.durationUs ?: 0L
        if (duration <= 0L) {
            throw MediaProbeException(
                MediaProbeException.Reason.NO_DURATION,
                "No se pudo determinar la duración del archivo.",
            )
        }

        // Un video grabado en vertical suele guardarse "tumbado" con una marca de rotación.
        if (container.rotation == 90 || container.rotation == 270) {
            val w = width
            width = height
            height = w
        }

        val rate = (fps ?: container.captureFps)?.let { FrameRate.fromApproximate(it) }

        MediaInfo(
            duration = TimeUs(duration),
            videoWidth = if (videoMime != null) width else null,
            videoHeight = if (videoMime != null) height else null,
            frameRate = if (videoMime != null) rate else null,
            videoMime = videoMime,
            audioMime = audioMime,
            audioSampleRate = sampleRate,
        )
    }

    private fun readContainer(uri: Uri): Container {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(appContext, uri)
            Container(
                rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                    ?.toIntOrNull() ?: 0,
                durationUs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull()?.times(1_000L),
                captureFps = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE)
                    ?.toDoubleOrNull(),
            )
        } catch (e: Exception) {
            Container(rotation = 0, durationUs = null, captureFps = null)
        } finally {
            retriever.release()
        }
    }

    private fun MediaFormat.intOrNull(key: String): Int? =
        if (containsKey(key)) {
            try {
                getInteger(key)
            } catch (e: ClassCastException) {
                null
            }
        } else {
            null
        }

    /** Algunos archivos guardan la tasa de fotogramas como entero y otros como decimal. */
    private fun MediaFormat.numberOrNull(key: String): Double? {
        if (!containsKey(key)) return null
        return try {
            getInteger(key).toDouble()
        } catch (e: ClassCastException) {
            try {
                getFloat(key).toDouble()
            } catch (e2: ClassCastException) {
                null
            }
        }
    }
}
