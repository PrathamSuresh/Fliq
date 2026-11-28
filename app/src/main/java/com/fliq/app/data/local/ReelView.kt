package com.fliq.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.security.MessageDigest
import java.time.LocalDate

/**
 * One row = one Reel counted.
 *
 * The unique index on (day, fingerprint_hash) is what stops the same Reel
 * being counted twice in one day. Backup counts (no readable fingerprint)
 * store a null hash, and SQLite allows any number of nulls, so they always count.
 */
@Entity(
    tableName = "reel_views",
    indices = [Index(value = ["day", "fingerprint_hash"], unique = true)]
)
data class ReelView(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val day: String,                                            // "2026-11-28"
    @ColumnInfo(name = "fingerprint_hash") val fingerprintHash: String?,
    @ColumnInfo(name = "is_ad") val isAd: Boolean,
    val app: String,                                            // "instagram" (later "youtube")
    @ColumnInfo(name = "viewed_at") val viewedAt: Long          // epoch millis
)

/** Today's date in the phone's time zone, used as the "day" key. */
fun todayKey(): String = LocalDate.now().toString()

/** SHA-256 of the fingerprint, so usernames and captions are never stored as plain text. */
fun hashFingerprint(fingerprint: String): String =
    MessageDigest.getInstance("SHA-256")
        .digest(fingerprint.toByteArray())
        .joinToString("") { "%02x".format(it) }
