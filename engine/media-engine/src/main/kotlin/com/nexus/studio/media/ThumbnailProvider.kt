package com.nexus.studio.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import com.nexus.studio.project.Asset
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/** Miniaturas de los medios para las listas de la interfaz. */
interface ThumbnailProvider {
    /** Miniatura del medio, o null si no tiene imagen (audio) o no se pudo generar. */
    suspend fun thumbnail(asset: Asset): Bitmap?

    /** Borra las miniaturas guardadas de este medio (al quitarlo o relocalizarlo). */
    fun forget(assetId: String)
}

/**
 * Genera la miniatura una sola vez, la guarda en la carpeta de caché (almacenamiento
 * auxiliar: Android puede vaciarla y se regenera sola) y mantiene en memoria
 * las últimas usadas, con un tope de tamaño.
 */
class CachedThumbnailProvider(context: Context) : ThumbnailProvider {

    private val appContext = context.applicationContext
    private val directory = File(appContext.cacheDir, "thumbnails").apply { mkdirs() }
    private val memory = object : LruCache<String, Bitmap>(MEMORY_BYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }
    private val failed = ConcurrentHashMap.newKeySet<String>()
    private val limiter = Semaphore(MAX_PARALLEL)

    override suspend fun thumbnail(asset: Asset): Bitmap? {
        if (!asset.hasVideo) return null
        val key = keyFor(asset)
        memory.get(key)?.let { return it }
        if (key in failed) return null

        return limiter.withPermit {
            memory.get(key)?.let { return@withPermit it }
            withContext(Dispatchers.IO) {
                val file = File(directory, "$key.jpg")
                val bitmap = (if (file.exists()) BitmapFactory.decodeFile(file.path) else null)
                    ?: generate(asset, file)
                if (bitmap == null) failed.add(key) else memory.put(key, bitmap)
                bitmap
            }
        }
    }

    override fun forget(assetId: String) {
        directory.listFiles { f -> f.name.startsWith("${assetId}_") }?.forEach { it.delete() }
        memory.snapshot().keys.filter { it.startsWith("${assetId}_") }.forEach { memory.remove(it) }
        failed.removeAll { it.startsWith("${assetId}_") }
    }

    private fun keyFor(asset: Asset): String = "${asset.id}_${(asset.fingerprint ?: asset.uri).hashCode().toUInt()}"

    private fun generate(asset: Asset, target: File): Bitmap? {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(appContext, Uri.parse(asset.uri))
            val atUs = minOf(1_000_000L, asset.duration.value / 10)
            val frame = retriever.getFrameAtTime(atUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) ?: return null
            val scaled = scaleDown(frame)
            try {
                target.outputStream().use { scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
            } catch (e: IOException) {
                // Si no se puede guardar en caché, la miniatura sigue sirviendo en memoria.
            }
            return scaled
        } catch (e: Exception) {
            return null
        } catch (e: OutOfMemoryError) {
            return null
        } finally {
            retriever.release()
        }
    }

    private fun scaleDown(source: Bitmap): Bitmap {
        if (source.width <= MAX_WIDTH) return source
        val height = (source.height.toLong() * MAX_WIDTH / source.width).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(source, MAX_WIDTH, height, true)
        if (scaled !== source) source.recycle()
        return scaled
    }

    private companion object {
        const val MAX_WIDTH = 320
        const val JPEG_QUALITY = 80
        const val MEMORY_BYTES = 8 * 1024 * 1024
        const val MAX_PARALLEL = 2
    }
}
