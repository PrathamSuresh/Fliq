package com.fliq.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ReelDao {

    /** Returns the new row id, or -1 if this Reel was already counted today. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(reel: ReelView): Long

    /** Live count for a day. Emits again automatically whenever a Reel is added. */
    @Query("SELECT COUNT(*) FROM reel_views WHERE day = :day")
    fun countForDay(day: String): Flow<Int>

    @Query("SELECT COUNT(*) FROM reel_views WHERE day = :day AND is_ad = 1")
    fun adCountForDay(day: String): Flow<Int>
}
