package com.nexus.studio.core.files

import com.nexus.studio.core.common.FileAvailability

/**
 * Acceso a los archivos originales del usuario, que se eligen con el selector
 * del sistema (Storage Access Framework). La app no pide permiso general de
 * almacenamiento: solo accede a lo que el usuario eligió.
 */
interface FileAccess {

    /** Datos básicos del archivo, o null si no se puede leer. */
    suspend fun describe(uri: String): FileRef?

    /**
     * Pide al sistema recordar el permiso sobre este archivo para poder
     * reabrirlo cuando se abra el proyecto otro día. Devuelve false si el
     * proveedor del archivo no permite recordarlo.
     */
    fun takePersistablePermission(uri: String): Boolean

    /** Comprueba si el archivo sigue accesible. */
    suspend fun availability(uri: String): FileAvailability

    /**
     * Huella del contenido (tamaño + hash del primer bloque). Sirve para saber
     * si un archivo fue reemplazado por otro distinto. Null si no se puede leer.
     */
    suspend fun fingerprint(uri: String): String?
}
