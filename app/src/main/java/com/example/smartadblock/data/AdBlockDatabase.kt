package com.example.smartadblock.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [BlockLog::class], version = 1, exportSchema = false)
abstract class AdBlockDatabase : RoomDatabase() {
    abstract fun logDao(): BlockLogDao
    companion object {
        @Volatile private var INSTANCE: AdBlockDatabase? = null
        fun get(context: Context): AdBlockDatabase = INSTANCE ?: synchronized(this) {
            INSTANCE ?: Room.databaseBuilder(
                context.applicationContext, AdBlockDatabase::class.java, "smart-adblock.db"
            ).build().also { INSTANCE = it }
        }
    }
}
