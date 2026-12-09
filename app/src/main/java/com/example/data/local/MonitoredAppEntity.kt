package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "monitored_apps")
data class MonitoredAppEntity(
    @PrimaryKey val packageName: String,
    val appName: String,
    val isEnabled: Boolean = true,
    val addedAtTimestamp: Long = System.currentTimeMillis(),
    val dailyOpenCount: Int = 0,
    val lastOpenCountDate: String = ""
)
