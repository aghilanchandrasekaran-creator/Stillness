package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        MonitoredAppEntity::class,
        BreakHistoryEntity::class,
        UsageSessionEntity::class,
        WebRuleEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun monitoredAppDao(): MonitoredAppDao
    abstract fun breakHistoryDao(): BreakHistoryDao
    abstract fun usageSessionDao(): UsageSessionDao
    abstract fun webRuleDao(): WebRuleDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE monitored_apps ADD COLUMN dailyOpenCount INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "ALTER TABLE monitored_apps ADD COLUMN lastOpenCountDate TEXT NOT NULL DEFAULT ''"
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS usage_sessions (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        packageName TEXT NOT NULL,
                        appName TEXT NOT NULL,
                        durationSeconds INTEGER NOT NULL,
                        wasBlocked INTEGER NOT NULL,
                        endedAtTimestamp INTEGER NOT NULL,
                        dateKey TEXT NOT NULL,
                        hourOfDay INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS web_rules (
                        domain TEXT PRIMARY KEY NOT NULL,
                        displayUrl TEXT NOT NULL,
                        pathFilter TEXT NOT NULL DEFAULT '',
                        label TEXT NOT NULL,
                        blockMode TEXT NOT NULL DEFAULT 'ALWAYS_BLOCK',
                        isEnabled INTEGER NOT NULL DEFAULT 1,
                        blockedAttemptsToday INTEGER NOT NULL DEFAULT 0,
                        lastAttemptDate TEXT NOT NULL DEFAULT '',
                        createdAtTimestamp INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "stillness_local.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
