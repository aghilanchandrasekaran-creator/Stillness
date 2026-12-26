package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface MonitoredAppDao {
    @Query("SELECT * FROM monitored_apps ORDER BY appName COLLATE NOCASE ASC")
    fun observeAllApps(): Flow<List<MonitoredAppEntity>>

    @Query("SELECT * FROM monitored_apps WHERE isEnabled = 1 ORDER BY appName COLLATE NOCASE ASC")
    fun observeEnabledApps(): Flow<List<MonitoredAppEntity>>

    @Query("SELECT * FROM monitored_apps WHERE packageName = :packageName LIMIT 1")
    suspend fun getAppByPackage(packageName: String): MonitoredAppEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertApp(app: MonitoredAppEntity)

    @Query("UPDATE monitored_apps SET dailyOpenCount = :count, lastOpenCountDate = :date WHERE packageName = :packageName")
    suspend fun updateOpenCount(packageName: String, count: Int, date: String)

    @Query(
        "UPDATE monitored_apps SET dailyOpenCount = CASE WHEN lastOpenCountDate = :date THEN dailyOpenCount + 1 ELSE 1 END, " +
            "lastOpenCountDate = :date WHERE packageName = :packageName"
    )
    suspend fun incrementOpenCountSql(packageName: String, date: String)

    @Transaction
    suspend fun incrementDailyOpenCountAtomic(packageName: String, date: String): Int {
        incrementOpenCountSql(packageName, date)
        return getAppByPackage(packageName)?.dailyOpenCount ?: 0
    }

    @Query("UPDATE monitored_apps SET dailyOpenCount = 0, lastOpenCountDate = :date")
    suspend fun resetAllOpenCounts(date: String)

    @Query("DELETE FROM monitored_apps WHERE packageName = :packageName")
    suspend fun deleteByPackage(packageName: String)

    @Query("DELETE FROM monitored_apps")
    suspend fun clearAll()
}
