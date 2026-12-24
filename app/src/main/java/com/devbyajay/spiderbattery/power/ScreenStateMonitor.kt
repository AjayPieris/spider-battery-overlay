package com.devbyajay.spiderbattery.power

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import androidx.core.content.ContextCompat

/**
 * Tracks [Intent.ACTION_SCREEN_ON] and [Intent.ACTION_SCREEN_OFF] so overlay
 * drawing and animations pause cleanly whenever the screen is turned off.
 */
class ScreenStateMonitor(
    context: Context,
    private val onScreenStateChanged: (isScreenOn: Boolean) -> Unit,
) {
    private val appContext = context.applicationContext
    private val powerManager = appContext.getSystemService(PowerManager::class.java)
    private var isRegistered = false

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> onScreenStateChanged(false)
                Intent.ACTION_SCREEN_ON -> onScreenStateChanged(true)
            }
        }
    }

    fun start() {
        if (isRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        ContextCompat.registerReceiver(
            appContext,
            screenReceiver,
            filter,
            ContextCompat.RECEIVER_EXPORTED,
        )
        isRegistered = true
        onScreenStateChanged(isScreenCurrentlyOn())
    }

    fun stop() {
        if (!isRegistered) return
        isRegistered = false
        try {
            appContext.unregisterReceiver(screenReceiver)
        } catch (_: IllegalArgumentException) {
            // Receiver was already unregistered by the system.
        }
    }

    fun isScreenCurrentlyOn(): Boolean = powerManager?.isInteractive ?: true
}

