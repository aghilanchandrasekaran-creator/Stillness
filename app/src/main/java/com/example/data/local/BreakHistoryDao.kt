package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface BreakHistoryDao {
    @Query("SELECT * FROM break_history ORDER BY triggeredAtTimestamp DESC LIMIT :limit")
    fun observeRecentBreaks(limit: Int = 30): Flow<List<BreakHistoryEntity>>

    @Query("SELECT * FROM break_history WHERE triggeredAtTimestamp >= :sinceTimestamp ORDER BY triggeredAtTimestamp DESC")
    fun observeBreaksSince(sinceTimestamp: Long): Flow<List<BreakHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBreak(entry: BreakHistoryEntity)

    @Query("DELETE FROM break_history")
    suspend fun clearHistory()
}
