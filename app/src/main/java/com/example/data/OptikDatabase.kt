package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [PresetEntity::class], version = 1, exportSchema = false)
abstract class OptikDatabase : RoomDatabase() {
    abstract fun presetDao(): PresetDao

    companion object {
        @Volatile private var instance: OptikDatabase? = null

        fun getInstance(context: Context): OptikDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    OptikDatabase::class.java,
                    "optik_studio.db"
                ).build().also { instance = it }
            }
        }
    }
}
