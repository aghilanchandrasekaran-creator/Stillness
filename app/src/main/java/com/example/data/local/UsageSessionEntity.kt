package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "usage_sessions")
data class UsageSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val appName: String,
    val durationSeconds: Int,
    val wasBlocked: Boolean,
    val endedAtTimestamp: Long = System.currentTimeMillis(),
    val dateKey: String,
    val hourOfDay: Int
)
