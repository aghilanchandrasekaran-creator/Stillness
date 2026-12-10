package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface UsageSessionDao {
    @Query("SELECT * FROM usage_sessions WHERE endedAtTimestamp >= :sinceTimestamp ORDER BY endedAtTimestamp DESC")
    fun observeSessionsSince(sinceTimestamp: Long): Flow<List<UsageSessionEntity>>

    @Query("SELECT * FROM usage_sessions WHERE dateKey IN (:dateKeys)")
    suspend fun getSessionsForDates(dateKeys: List<String>): List<UsageSessionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: UsageSessionEntity)

    @Query("DELETE FROM usage_sessions")
    suspend fun clearAll()
}
