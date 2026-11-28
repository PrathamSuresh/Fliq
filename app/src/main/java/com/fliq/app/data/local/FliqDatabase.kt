package com.fliq.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [ReelView::class], version = 1, exportSchema = false)
abstract class FliqDatabase : RoomDatabase() {

    abstract fun reelDao(): ReelDao

    companion object {
        @Volatile
        private var instance: FliqDatabase? = null

        /** One shared database for the whole app (both services use this). */
        fun get(context: Context): FliqDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    FliqDatabase::class.java,
                    "fliq.db"
                ).build().also { instance = it }
            }
    }
}
