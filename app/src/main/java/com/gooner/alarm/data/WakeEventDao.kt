package com.gooner.alarm.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface WakeEventDao {
    @Query("SELECT * FROM wake_events ORDER BY answeredAt DESC")
    fun observeAll(): Flow<List<WakeEvent>>

    @Insert
    suspend fun insert(event: WakeEvent): Long

    @Query("SELECT COUNT(*) FROM wake_events WHERE snoozed = 0 AND answeredAt >= :since")
    suspend fun cleanDismissCount(since: Long): Int

    @Query("DELETE FROM wake_events")
    suspend fun deleteAll()
}