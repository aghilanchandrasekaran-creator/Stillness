package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface WebRuleDao {

    @Query("SELECT * FROM web_rules ORDER BY createdAtTimestamp DESC")
    fun observeAllRules(): Flow<List<WebRuleEntity>>

    @Query("SELECT * FROM web_rules WHERE isEnabled = 1 ORDER BY createdAtTimestamp DESC")
    fun observeEnabledRules(): Flow<List<WebRuleEntity>>

    @Query("SELECT * FROM web_rules WHERE domain = :domain LIMIT 1")
    suspend fun getByDomain(domain: String): WebRuleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRule(rule: WebRuleEntity)

    @Query("UPDATE web_rules SET isEnabled = :enabled WHERE domain = :domain")
    suspend fun setRuleEnabled(domain: String, enabled: Boolean)

    @Query("UPDATE web_rules SET blockMode = :mode WHERE domain = :domain")
    suspend fun setRuleMode(domain: String, mode: String)

    @Query("UPDATE web_rules SET blockedAttemptsToday = :count, lastAttemptDate = :date WHERE domain = :domain")
    suspend fun updateAttemptCount(domain: String, count: Int, date: String)

    @Query("DELETE FROM web_rules WHERE domain = :domain")
    suspend fun deleteByDomain(domain: String)

    @Query("DELETE FROM web_rules")
    suspend fun clearAll()
}
