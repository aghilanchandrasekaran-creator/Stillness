package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "break_history")
data class BreakHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val appName: String,
    val usageDurationSeconds: Int,
    val breakDurationSeconds: Int,
    val triggeredAtTimestamp: Long = System.currentTimeMillis()
)
