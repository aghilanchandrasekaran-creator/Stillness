package com.example.data.repository

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap

@Immutable
data class InstalledAppInfo(
    val packageName: String,
    val appName: String,
    val iconBitmap: ImageBitmap?,
    val isMonitored: Boolean,
    val dailyOpenCount: Int = 0
)
