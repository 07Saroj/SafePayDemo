package com.example.safepaydemo.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [ScamLogEntity::class], version = 1, exportSchema = false)
abstract class SafePayDatabase : RoomDatabase() {

    abstract fun scamLogDao(): ScamLogDao

    companion object {
        @Volatile
        private var INSTANCE: SafePayDatabase? = null

        fun getInstance(context: Context): SafePayDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    SafePayDatabase::class.java,
                    "safepay_database",
                ).build()
                INSTANCE = instance
                instance
            }
        }
    }
}
