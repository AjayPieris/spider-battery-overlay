package com.devbyajay.spiderbattery.service

import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.WindowManager
import androidx.core.app.ServiceCompat
import com.devbyajay.spiderbattery.battery.BatteryMonitor
import com.devbyajay.spiderbattery.battery.BatterySnapshot
import com.devbyajay.spiderbattery.battery.ChargeSource
import com.devbyajay.spiderbattery.data.OverlayPreferences
import com.devbyajay.spiderbattery.overlay.SpiderOverlayView
import com.devbyajay.spiderbattery.power.ScreenStateMonitor
import com.devbyajay.spiderbattery.state.OverlayRuntimeState
import kotlin.math.roundToInt

/**
 * Foreground service hosting the touch-passthrough [SpiderOverlayView] window,
 * live/simulated battery state routing, screen-off pause, landscape auto-hide,
 * and real-time calibration updates via [OverlayPreferences].
 */
class OverlayForegroundService : Service() {

    private lateinit var prefs: OverlayPreferences
    private var windowManager: WindowManager? = null
    private var overlayView: SpiderOverlayView? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    private var batteryMonitor: BatteryMonitor? = null
    private var screenStateMonitor: ScreenStateMonitor? = null

    private val mainHandler = Handler(Looper.getMainLooper())

    private lateinit var realBattery: BatterySnapshot
    private lateinit var displayedBattery: BatterySnapshot
    private var isScreenOn: Boolean = true
    private var isHiddenForLandscape: Boolean = false
    private var isForegroundStarted: Boolean = false
    private var isOverlayAttached: Boolean = false
    private var isStopping: Boolean = false

    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        val action = Runnable { handlePreferenceChange(key) }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            action.run()
        } else {
            mainHandler.post(action)
        }
    }

    override fun onCreate() {
        super.onCreate()
        prefs = OverlayPreferences(this)
        windowManager = getSystemService(WindowManager::class.java)
        realBattery = BatteryMonitor.readCurrentSnapshot(this)
        displayedBattery = resolveEffectiveBattery()
        isHiddenForLandscape = isLandscapeHiddenNow()

        OverlayNotificationHelper.ensureChannel(this)
        promoteToForeground()

        if (!Settings.canDrawOverlays(this)) {
            stopOverlayAndSelf()
            return
        }

        if (!attachOverlayView()) {
            stopOverlayAndSelf()
            return
        }

        prefs.registerListener(prefsListener)

        batteryMonitor = BatteryMonitor(this) { snapshot ->
            realBattery = snapshot
            if (!prefs.isTestModeEnabled()) {
                applyEffectiveBatteryState()
            }
        }.also { it.start() }

        screenStateMonitor = ScreenStateMonitor(this) { screenOn ->
            val changed = screenOn != isScreenOn
            isScreenOn = screenOn
            overlayView?.setDrawingPaused(!screenOn)
            if (changed) {
                refreshNotification()
            }
        }.also { it.start() }

        OverlayRuntimeState.setServiceRunning(true)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (isStopping) {
            return START_NOT_STICKY
        }

        if (!isForegroundStarted) {
            OverlayNotificationHelper.ensureChannel(this)
            promoteToForeground()
        }

        if (intent?.action == ACTION_STOP || !Settings.canDrawOverlays(this) || !isOverlayAttached) {
            stopOverlayAndSelf()
            return START_NOT_STICKY
        }

        return START_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        updateLandscapeVisibility(newConfig.orientation)
        updateOverlayLayout()
    }

    override fun onDestroy() {
        OverlayRuntimeState.setServiceRunning(false)

        if (::prefs.isInitialized) {
            prefs.unregisterListener(prefsListener)
        }
        batteryMonitor?.stop()
        batteryMonitor = null

        screenStateMonitor?.stop()
        screenStateMonitor = null

        detachOverlayView()

        if (isForegroundStarted) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            isForegroundStarted = false
        }

        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun handlePreferenceChange(key: String?) {
        when (key) {
            OverlayPreferences.KEY_X_OFFSET_DP,
            OverlayPreferences.KEY_Y_OFFSET_DP -> updateOverlayLayout()

            OverlayPreferences.KEY_SCALE_PERCENT -> {
                overlayView?.setScaleFactor(prefs.getScaleFactor())
                updateOverlayLayout()
            }

            OverlayPreferences.KEY_OPACITY_PERCENT -> {
                overlayView?.setOverlayOpacity(prefs.getOpacityAlpha())
            }

            OverlayPreferences.KEY_AUTO_HIDE_LANDSCAPE -> {
                updateLandscapeVisibility(resources.configuration.orientation)
            }

            OverlayPreferences.KEY_TEST_MODE_ENABLED,
            OverlayPreferences.KEY_TEST_BATTERY_PERCENT,
            OverlayPreferences.KEY_TEST_CHARGING -> {
                applyEffectiveBatteryState()
            }

            OverlayPreferences.KEY_TEST_SNAP_REPLAY_NONCE -> {
                if (prefs.isTestModeEnabled()) {
                    applyEffectiveBatteryState()
                    overlayView?.replayWebSnap()
                }
            }
        }
    }

    private fun resolveEffectiveBattery(): BatterySnapshot {
        return if (prefs.isTestModeEnabled()) {
            val pct = prefs.getTestBatteryPercent()
            val charging = prefs.isTestCharging()
            BatterySnapshot(
                percentage = pct,
                isCharging = charging,
                isFull = !charging && pct == 100,
                chargeSource = if (charging) ChargeSource.USB else ChargeSource.BATTERY,
            )
        } else {
            realBattery
        }
    }

    private fun applyEffectiveBatteryState() {
        val next = resolveEffectiveBattery()
        val changed = next != displayedBattery
        displayedBattery = next
        overlayView?.updateBattery(next)
        if (changed) {
            refreshNotification()
        }
    }

    private fun isLandscapeHiddenNow(): Boolean {
        val isLandscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        return isLandscape && prefs.isAutoHideLandscapeEnabled()
    }

    private fun updateLandscapeVisibility(orientation: Int) {
        val isLandscape = orientation == Configuration.ORIENTATION_LANDSCAPE
        val shouldHide = isLandscape && prefs.isAutoHideLandscapeEnabled()
        if (shouldHide == isHiddenForLandscape) return
        isHiddenForLandscape = shouldHide
        overlayView?.setHiddenInLandscape(shouldHide)
        refreshNotification()
    }

    private fun promoteToForeground() {
        val notification = OverlayNotificationHelper.buildNotification(
            context = this,
            snapshot = displayedBattery,
            isScreenPaused = !isScreenOn,
            isLandscapeHidden = isHiddenForLandscape,
            isTestMode = prefs.isTestModeEnabled(),
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceCompat.startForeground(
                this,
                OverlayNotificationHelper.NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } else {
            startForeground(OverlayNotificationHelper.NOTIFICATION_ID, notification)
        }
        isForegroundStarted = true
    }

    private fun refreshNotification() {
        if (!isForegroundStarted) return
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val notification = OverlayNotificationHelper.buildNotification(
            context = this,
            snapshot = displayedBattery,
            isScreenPaused = !isScreenOn,
            isLandscapeHidden = isHiddenForLandscape,
            isTestMode = prefs.isTestModeEnabled(),
        )
        try {
            manager.notify(OverlayNotificationHelper.NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // POST_NOTIFICATIONS not granted on Android 13+; foreground service remains valid.
        }
    }

    private fun attachOverlayView(): Boolean {
        val wm = windowManager ?: return false
        val view = SpiderOverlayView(this).apply {
            setScaleFactor(prefs.getScaleFactor())
            setOverlayOpacity(prefs.getOpacityAlpha())
            updateBattery(displayedBattery)
            setHiddenInLandscape(isHiddenForLandscape)
        }
        val params = createOverlayLayoutParams()

        return try {
            wm.addView(view, params)
            overlayView = view
            layoutParams = params
            isOverlayAttached = true
            true
        } catch (_: SecurityException) {
            false
        } catch (_: WindowManager.BadTokenException) {
            false
        } catch (_: IllegalStateException) {
            false
        }
    }

    private fun detachOverlayView() {
        val view = overlayView ?: return
        val wm = windowManager
        if (wm != null && view.isAttachedToWindow) {
            try {
                wm.removeViewImmediate(view)
            } catch (_: IllegalArgumentException) {
                // View was already detached.
            }
        }
        overlayView = null
        layoutParams = null
        isOverlayAttached = false
    }

    private fun createOverlayLayoutParams(): WindowManager.LayoutParams {
        val flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN

        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            flags,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = dpToPx(prefs.getXOffsetDp())
            y = dpToPx(prefs.getYOffsetDp())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
    }

    private fun updateOverlayLayout() {
        val wm = windowManager ?: return
        val view = overlayView ?: return
        val params = layoutParams ?: return
        if (!view.isAttachedToWindow) return

        params.x = dpToPx(prefs.getXOffsetDp())
        params.y = dpToPx(prefs.getYOffsetDp())

        try {
            wm.updateViewLayout(view, params)
        } catch (_: IllegalArgumentException) {
            // View is no longer attached to WindowManager.
        }
    }

    private fun stopOverlayAndSelf() {
        isStopping = true
        OverlayRuntimeState.setServiceRunning(false)
        detachOverlayView()
        if (isForegroundStarted) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            isForegroundStarted = false
        }
        stopSelf()
    }

    private fun dpToPx(dp: Float): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            dp,
            resources.displayMetrics,
        ).roundToInt()
    }

    companion object {
        const val ACTION_START = "com.devbyajay.spiderbattery.action.START_OVERLAY"
        const val ACTION_STOP = "com.devbyajay.spiderbattery.action.STOP_OVERLAY"

        fun createStartIntent(context: Context): Intent {
            return Intent(context, OverlayForegroundService::class.java).apply {
                action = ACTION_START
            }
        }

        fun createStopIntent(context: Context): Intent {
            return Intent(context, OverlayForegroundService::class.java).apply {
                action = ACTION_STOP
            }
        }
    }
}
