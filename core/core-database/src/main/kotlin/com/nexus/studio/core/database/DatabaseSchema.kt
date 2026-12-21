package com.nexus.studio.core.database

/**
 * Datos generales de la base de datos. Si se cambian las tablas hay que subir
 * [VERSION] y escribir la migración correspondiente: nunca borrar los datos del usuario.
 */
object DatabaseSchema {
    const val NAME = "nexus_studio.db"
    const val VERSION = 1
}
