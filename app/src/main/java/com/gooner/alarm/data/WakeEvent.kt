package com.gooner.alarm.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * One wake-up event: how the user answered a ring (dismissed or snoozed), with
 * the moment it happened. Powers the streak/consistency card on the home screen.
 */
@Entity(tableName = "wake_events")
data class WakeEvent(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val alarmId: Long?,
    val answeredAt: Long,
    val snoozed: Boolean
)