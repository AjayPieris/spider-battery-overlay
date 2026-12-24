package com.devbyajay.spiderbattery.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.devbyajay.spiderbattery.MainActivity
import com.devbyajay.spiderbattery.R
import com.devbyajay.spiderbattery.battery.BatterySnapshot

/**
 * Manages the notification channel and persistent foreground notification for [OverlayForegroundService].
 */
object OverlayNotificationHelper {

    const val CHANNEL_ID = "spider_battery_overlay_channel"
    const val NOTIFICATION_ID = 1001

    private const val REQUEST_OPEN_APP = 100
    private const val REQUEST_STOP_OVERLAY = 101

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return

        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = context.getString(R.string.notification_channel_desc)
            setShowBadge(false)
            enableLights(false)
            enableVibration(false)
        }
        manager.createNotificationChannel(channel)
    }

    fun buildNotification(
        context: Context,
        snapshot: BatterySnapshot,
        isScreenPaused: Boolean,
        isLandscapeHidden: Boolean,
        isTestMode: Boolean,
    ): Notification {
        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openAppPendingIntent = PendingIntent.getActivity(
            context,
            REQUEST_OPEN_APP,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val stopIntent = OverlayForegroundService.createStopIntent(context)
        val stopPendingIntent = PendingIntent.getService(
            context,
            REQUEST_STOP_OVERLAY,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val statusLabel = when {
            snapshot.isCharging -> context.getString(R.string.battery_status_charging)
            snapshot.isFull -> context.getString(R.string.battery_status_full)
            else -> context.getString(R.string.battery_status_discharging)
        }

        val contentText = when {
            isScreenPaused -> context.getString(
                R.string.notification_text_paused,
                snapshot.percentage,
            )
            isLandscapeHidden -> context.getString(
                R.string.notification_text_landscape_hidden,
                snapshot.percentage,
            )
            isTestMode -> context.getString(
                R.string.notification_text_test_active,
                snapshot.percentage,
                statusLabel,
            )
            else -> context.getString(
                R.string.notification_text_active,
                snapshot.percentage,
                statusLabel,
            )
        }

        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_spider)
            .setContentTitle(context.getString(R.string.notification_title))
            .setContentText(contentText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(openAppPendingIntent)
            .addAction(
                0,
                context.getString(R.string.notification_action_stop),
                stopPendingIntent,
            )
            .build()
    }
}
