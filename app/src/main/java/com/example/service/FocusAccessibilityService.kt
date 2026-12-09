package com.example.service

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.view.accessibility.AccessibilityEvent
import androidx.core.content.ContextCompat
import com.example.StillnessApplication
import com.example.domain.FocusServiceBridge

class FocusAccessibilityService : AccessibilityService(), FocusServiceBridge {

    private var screenReceiver: BroadcastReceiver? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        val app = application as StillnessApplication
        app.coordinator.attachService(this)
        registerScreenReceiver(app)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val pkg = event.packageName?.toString() ?: return
            val app = application as StillnessApplication
            app.coordinator.onForegroundPackageChanged(pkg)
        }
    }

    override fun onInterrupt() {
        // No continuous feedback streams to interrupt.
    }

    override fun onDestroy() {
        super.onDestroy()
        screenReceiver?.let {
            runCatching { unregisterReceiver(it) }
        }
        screenReceiver = null
        val app = application as StillnessApplication
        app.coordinator.detachService()
    }

    override fun performHomeReturn() {
        performGlobalAction(GLOBAL_ACTION_HOME)
    }

    private fun registerScreenReceiver(app: StillnessApplication) {
        if (screenReceiver != null) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    Intent.ACTION_SCREEN_OFF -> app.coordinator.onScreenStateChanged(false)
                    Intent.ACTION_SCREEN_ON,
                    Intent.ACTION_USER_PRESENT -> app.coordinator.onScreenStateChanged(true)
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        ContextCompat.registerReceiver(
            this,
            receiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        screenReceiver = receiver
    }
}
