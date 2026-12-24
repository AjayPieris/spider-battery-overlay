package com.devbyajay.spiderbattery.battery

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlin.math.roundToInt

/**
 * Observes [Intent.ACTION_BATTERY_CHANGED] safely across API 26–35.
 */
class BatteryMonitor(
    context: Context,
    private val onBatteryChanged: (BatterySnapshot) -> Unit,
) {
    private val appContext = context.applicationContext
    private var isRegistered = false

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_BATTERY_CHANGED) {
                onBatteryChanged(parseIntent(intent))
            }
        }
    }

    fun start() {
        if (isRegistered) return
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        val stickyIntent = ContextCompat.registerReceiver(
            appContext,
            batteryReceiver,
            filter,
            ContextCompat.RECEIVER_EXPORTED,
        )
        isRegistered = true
        onBatteryChanged(parseIntent(stickyIntent ?: readStickyIntent(appContext)))
    }

    fun stop() {
        if (!isRegistered) return
        isRegistered = false
        try {
            appContext.unregisterReceiver(batteryReceiver)
        } catch (_: IllegalArgumentException) {
            // Receiver was already unregistered by the system.
        }
    }

    companion object {
        fun readCurrentSnapshot(context: Context): BatterySnapshot {
            return parseIntent(readStickyIntent(context.applicationContext))
        }

        private fun readStickyIntent(appContext: Context): Intent? {
            return try {
                appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            } catch (_: Exception) {
                null
            }
        }

        fun parseIntent(intent: Intent?): BatterySnapshot {
            if (intent == null) {
                return BatterySnapshot(
                    percentage = 0,
                    isCharging = false,
                    isFull = false,
                    chargeSource = ChargeSource.BATTERY,
                )
            }

            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
            val percentage = if (level >= 0 && scale > 0) {
                ((level * 100f) / scale).roundToInt().coerceIn(0, 100)
            } else {
                0
            }

            val status = intent.getIntExtra(
                BatteryManager.EXTRA_STATUS,
                BatteryManager.BATTERY_STATUS_UNKNOWN,
            )
            val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)

            val isFull = status == BatteryManager.BATTERY_STATUS_FULL
            val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING

            val chargeSource = when {
                (plugged and BatteryManager.BATTERY_PLUGGED_AC) != 0 -> ChargeSource.AC
                (plugged and BatteryManager.BATTERY_PLUGGED_USB) != 0 -> ChargeSource.USB
                (plugged and BatteryManager.BATTERY_PLUGGED_WIRELESS) != 0 -> ChargeSource.WIRELESS
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    (plugged and BatteryManager.BATTERY_PLUGGED_DOCK) != 0 -> ChargeSource.DOCK
                plugged != 0 -> ChargeSource.EXTERNAL
                else -> ChargeSource.BATTERY
            }

            return BatterySnapshot(
                percentage = percentage,
                isCharging = isCharging,
                isFull = isFull,
                chargeSource = chargeSource,
            )
        }
    }
}

