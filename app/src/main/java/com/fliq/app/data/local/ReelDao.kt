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

    /** Every Reel from fromDay to toDay (both included), in the order they were watched. */
    @Query("SELECT day, is_ad AS isAd FROM reel_views WHERE day BETWEEN :fromDay AND :toDay ORDER BY id")
    fun reelsBetween(fromDay: String, toDay: String): Flow<List<ReelMark>>

    /** The first day with a Reel, or null if nothing has been counted yet. */
    @Query("SELECT MIN(day) FROM reel_views")
    fun firstDay(): Flow<String?>
}

/** One row of reelsBetween(): just enough to draw a ring on the spool. */
data class ReelMark(
    val day: String,
    val isAd: Boolean
)
