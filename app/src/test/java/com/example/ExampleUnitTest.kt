package com.example

import com.example.data.preferences.WellnessSettings
import com.example.domain.LiveMonitorState
import com.example.domain.WebLiveState
import com.example.ui.WebUiState
import com.example.ui.WellnessUiState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {
  @Test
  fun wellnessUiState_locksSettingsDuringAppOrWebBreakTimestamps() {
    val now = System.currentTimeMillis()
    assertFalse(WellnessUiState().isSettingsLocked)

    assertTrue(
      WellnessUiState(
        liveState = LiveMonitorState(isOnBreak = true)
      ).isSettingsLocked
    )
    assertTrue(
      WellnessUiState(
        settings = WellnessSettings(breakEndTimestampMillis = now + 60_000L)
      ).isSettingsLocked
    )
    assertTrue(
      WellnessUiState(
        settings = WellnessSettings(webBreakEndTimestampMillis = now + 60_000L)
      ).isSettingsLocked
    )
    assertTrue(
      WellnessUiState(isWebBreakActive = true).isSettingsLocked
    )
  }

  @Test
  fun webUiState_locksSettingsDuringWebBreak() {
    val now = System.currentTimeMillis()
    assertFalse(WebUiState().isWebSettingsLocked)

    assertTrue(
      WebUiState(
        webLiveState = WebLiveState(isOnWebBreak = true)
      ).isWebSettingsLocked
    )
    assertTrue(
      WebUiState(
        webBreakEndTimestampMillis = now + 60_000L
      ).isWebSettingsLocked
    )
  }
}
