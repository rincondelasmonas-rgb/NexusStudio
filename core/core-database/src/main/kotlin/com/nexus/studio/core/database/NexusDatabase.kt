package com.nexus.studio.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [ProjectRow::class, SnapshotRow::class],
    version = DatabaseSchema.VERSION,
    exportSchema = true,
)
abstract class NexusDatabase : RoomDatabase() {

    abstract fun projectDao(): ProjectDao

    companion object {
        fun create(context: Context): NexusDatabase =
            Room.databaseBuilder(context.applicationContext, NexusDatabase::class.java, DatabaseSchema.NAME)
                .build()
    }
}
