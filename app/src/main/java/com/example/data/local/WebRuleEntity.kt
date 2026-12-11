package com.example.data.local

import androidx.compose.runtime.Immutable
import androidx.room.Entity
import androidx.room.PrimaryKey

enum class WebBlockMode(val label: String) {
    ALWAYS_BLOCK("Always Block"),
    TIMED_ACCESS("Timed + Break");

    companion object {
        fun fromStored(value: String?): WebBlockMode =
            entries.firstOrNull { it.name == value } ?: ALWAYS_BLOCK
    }
}

@Immutable
@Entity(tableName = "web_rules")
data class WebRuleEntity(
    @PrimaryKey
    val domain: String,
    val displayUrl: String,
    val pathFilter: String = "",
    val label: String,
    val blockMode: String = WebBlockMode.ALWAYS_BLOCK.name,
    val isEnabled: Boolean = true,
    val blockedAttemptsToday: Int = 0,
    val lastAttemptDate: String = "",
    val createdAtTimestamp: Long = System.currentTimeMillis()
) {
    val modeEnum: WebBlockMode
        get() = WebBlockMode.fromStored(blockMode)
}
