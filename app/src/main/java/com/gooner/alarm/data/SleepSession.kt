package com.gooner.alarm.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * One tracked sleep session. [endedAt] is null while tracking is still active.
 * [quality] is a 0..100 score derived from how quiet the room was overnight
 * (more and louder noise events mean a lower score). [ambience] names the
 * sound that was playing during the session, if any. [stages] is a comma-separated
 * list of average mic RMS per ~30-minute bucket, used to derive a rough
 * deep/REM/awake breakdown (not clinical).
 */
@Entity(tableName = "sleep_sessions")
data class SleepSession(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startedAt: Long,
    val endedAt: Long? = null,
    val quality: Int = 0,
    val noiseEvents: Int = 0,
    val ambience: String? = null,
    val stages: String? = null
)
