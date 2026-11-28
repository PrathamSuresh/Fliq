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

    /**
     * Gives a fingerprint to a Reel that was counted by position (backup) before
     * its details were readable. Returns 0 if that fingerprint was already counted
     * today (the unique index blocks it), meaning the backup row was a repeat.
     */
    @Query(
        "UPDATE OR IGNORE reel_views SET fingerprint_hash = :hash, is_ad = :isAd " +
        "WHERE id = :id AND fingerprint_hash IS NULL"
    )
    suspend fun attachFingerprint(id: Long, hash: String, isAd: Boolean): Int

    @Query("DELETE FROM reel_views WHERE id = :id")
    suspend fun deleteById(id: Long)

    /** Live count for a day. Emits again automatically whenever a Reel is added. */
    @Query("SELECT COUNT(*) FROM reel_views WHERE day = :day")
    fun countForDay(day: String): Flow<Int>

    @Query("SELECT COUNT(*) FROM reel_views WHERE day = :day AND is_ad = 1")
    fun adCountForDay(day: String): Flow<Int>

    /** Reels and ads per day, from fromDay up to today. Days with no Reels are missing. */
    @Query(
        "SELECT day, COUNT(*) AS reels, SUM(is_ad) AS ads FROM reel_views " +
        "WHERE day >= :fromDay GROUP BY day ORDER BY day"
    )
    fun dailyCountsSince(fromDay: String): Flow<List<DayCount>>
}

/** One row of dailyCountsSince(). */
data class DayCount(
    val day: String,
    val reels: Int,
    val ads: Int
)
