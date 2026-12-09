package com.example.data.repository

import android.graphics.drawable.Drawable

data class InstalledAppInfo(
    val packageName: String,
    val appName: String,
    val icon: Drawable?,
    val isMonitored: Boolean,
    val dailyOpenCount: Int = 0
)
