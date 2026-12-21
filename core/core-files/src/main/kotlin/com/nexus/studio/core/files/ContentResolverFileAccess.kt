package com.nexus.studio.core.files

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import com.nexus.studio.core.common.FileAvailability
import java.io.FileNotFoundException
import java.io.IOException
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Implementación de [FileAccess] sobre el ContentResolver de Android. */
class ContentResolverFileAccess(context: Context) : FileAccess {

    private val resolver = context.applicationContext.contentResolver

    override suspend fun describe(uri: String): FileRef? = withContext(Dispatchers.IO) {
        val parsed = Uri.parse(uri)
        try {
            var name: String? = null
            var size: Long? = null
            resolver.query(parsed, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (nameIndex >= 0 && !cursor.isNull(nameIndex)) name = cursor.getString(nameIndex)
                        if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) size = cursor.getLong(sizeIndex)
                    }
                }
            FileRef(uri = uri, displayName = name, sizeBytes = size, mimeType = resolver.getType(parsed))
        } catch (e: SecurityException) {
            null
        } catch (e: IllegalArgumentException) {
            null
        } catch (e: UnsupportedOperationException) {
            null
        }
    }

    override fun takePersistablePermission(uri: String): Boolean = try {
        resolver.takePersistableUriPermission(Uri.parse(uri), Intent.FLAG_GRANT_READ_URI_PERMISSION)
        true
    } catch (e: SecurityException) {
        false
    } catch (e: IllegalArgumentException) {
        false
    }

    override suspend fun availability(uri: String): FileAvailability = withContext(Dispatchers.IO) {
        try {
            val descriptor = resolver.openFileDescriptor(Uri.parse(uri), "r")
            if (descriptor == null) {
                FileAvailability.MISSING
            } else {
                descriptor.close()
                FileAvailability.AVAILABLE
            }
        } catch (e: SecurityException) {
            FileAvailability.NO_PERMISSION
        } catch (e: FileNotFoundException) {
            FileAvailability.MISSING
        } catch (e: IOException) {
            FileAvailability.MISSING
        } catch (e: IllegalArgumentException) {
            FileAvailability.MISSING
        }
    }

    override suspend fun fingerprint(uri: String): String? = withContext(Dispatchers.IO) {
        try {
            val parsed = Uri.parse(uri)
            val size = resolver.openFileDescriptor(parsed, "r")?.use { it.statSize } ?: return@withContext null
            val digest = MessageDigest.getInstance("SHA-256")
            resolver.openInputStream(parsed)?.use { input ->
                val buffer = ByteArray(FINGERPRINT_BLOCK_BYTES)
                var total = 0
                while (total < FINGERPRINT_BLOCK_BYTES) {
                    val read = input.read(buffer, total, FINGERPRINT_BLOCK_BYTES - total)
                    if (read < 0) break
                    total += read
                }
                digest.update(buffer, 0, total)
            } ?: return@withContext null
            "$size:" + digest.digest().joinToString("") { "%02x".format(it) }
        } catch (e: IOException) {
            null
        } catch (e: SecurityException) {
            null
        } catch (e: IllegalArgumentException) {
            null
        }
    }

    private companion object {
        /** Con 256 KiB basta para distinguir archivos distintos sin leer videos enteros de varios GB. */
        const val FINGERPRINT_BLOCK_BYTES = 256 * 1024
    }
}
