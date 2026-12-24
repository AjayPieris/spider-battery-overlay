package com.devbyajay.spiderbattery.data

import android.content.Context
import android.content.SharedPreferences
import kotlin.math.roundToInt

/**
 * Persists overlay positioning, appearance, orientation safety, and Test Mode simulation settings.
 */
class OverlayPreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getXOffsetDp(): Float {
        val stored = prefs.getFloat(KEY_X_OFFSET_DP, DEFAULT_X_OFFSET_DP)
        return sanitizeFloatStep(stored, DEFAULT_X_OFFSET_DP, MIN_X_OFFSET_DP, MAX_X_OFFSET_DP)
    }

    fun setXOffsetDp(valueDp: Float) {
        val sanitized = sanitizeFloatStep(valueDp, DEFAULT_X_OFFSET_DP, MIN_X_OFFSET_DP, MAX_X_OFFSET_DP)
        prefs.edit().putFloat(KEY_X_OFFSET_DP, sanitized).apply()
    }

    fun getYOffsetDp(): Float {
        val stored = prefs.getFloat(KEY_Y_OFFSET_DP, DEFAULT_Y_OFFSET_DP)
        return sanitizeFloatStep(stored, DEFAULT_Y_OFFSET_DP, MIN_Y_OFFSET_DP, MAX_Y_OFFSET_DP)
    }

    fun setYOffsetDp(valueDp: Float) {
        val sanitized = sanitizeFloatStep(valueDp, DEFAULT_Y_OFFSET_DP, MIN_Y_OFFSET_DP, MAX_Y_OFFSET_DP)
        prefs.edit().putFloat(KEY_Y_OFFSET_DP, sanitized).apply()
    }

    fun getScalePercent(): Int {
        val stored = prefs.getInt(KEY_SCALE_PERCENT, DEFAULT_SCALE_PERCENT)
        return sanitizeScalePercent(stored)
    }

    fun setScalePercent(percent: Int) {
        prefs.edit().putInt(KEY_SCALE_PERCENT, sanitizeScalePercent(percent)).apply()
    }

    fun getScaleFactor(): Float = getScalePercent() / 100f

    fun getOpacityPercent(): Int {
        val stored = prefs.getInt(KEY_OPACITY_PERCENT, DEFAULT_OPACITY_PERCENT)
        return stored.coerceIn(MIN_OPACITY_PERCENT, MAX_OPACITY_PERCENT)
    }

    fun setOpacityPercent(percent: Int) {
        prefs.edit()
            .putInt(KEY_OPACITY_PERCENT, percent.coerceIn(MIN_OPACITY_PERCENT, MAX_OPACITY_PERCENT))
            .apply()
    }

    fun getOpacityAlpha(): Float = getOpacityPercent() / 100f

    fun isAutoHideLandscapeEnabled(): Boolean =
        prefs.getBoolean(KEY_AUTO_HIDE_LANDSCAPE, DEFAULT_AUTO_HIDE_LANDSCAPE)

    fun setAutoHideLandscapeEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_HIDE_LANDSCAPE, enabled).apply()
    }

    fun isTestModeEnabled(): Boolean =
        prefs.getBoolean(KEY_TEST_MODE_ENABLED, false)

    fun setTestModeEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_TEST_MODE_ENABLED, enabled).apply()
    }

    fun getTestBatteryPercent(): Int =
        prefs.getInt(KEY_TEST_BATTERY_PERCENT, DEFAULT_TEST_BATTERY_PERCENT)
            .coerceIn(0, 100)

    fun setTestBatteryPercent(percent: Int) {
        prefs.edit().putInt(KEY_TEST_BATTERY_PERCENT, percent.coerceIn(0, 100)).apply()
    }

    fun isTestCharging(): Boolean =
        prefs.getBoolean(KEY_TEST_CHARGING, false)

    fun setTestCharging(charging: Boolean) {
        prefs.edit().putBoolean(KEY_TEST_CHARGING, charging).apply()
    }

    fun triggerTestSnapReplay() {
        val next = prefs.getLong(KEY_TEST_SNAP_REPLAY_NONCE, 0L) + 1L
        prefs.edit().putLong(KEY_TEST_SNAP_REPLAY_NONCE, next).apply()
    }

    fun resetCalibration() {
        prefs.edit()
            .putFloat(KEY_X_OFFSET_DP, DEFAULT_X_OFFSET_DP)
            .putFloat(KEY_Y_OFFSET_DP, DEFAULT_Y_OFFSET_DP)
            .putInt(KEY_SCALE_PERCENT, DEFAULT_SCALE_PERCENT)
            .putInt(KEY_OPACITY_PERCENT, DEFAULT_OPACITY_PERCENT)
            .putBoolean(KEY_AUTO_HIDE_LANDSCAPE, DEFAULT_AUTO_HIDE_LANDSCAPE)
            .apply()
    }

    fun registerListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    fun unregisterListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.unregisterOnSharedPreferenceChangeListener(listener)
    }

    private fun sanitizeFloatStep(value: Float, fallback: Float, min: Float, max: Float): Float {
        val safe = if (value.isFinite()) value else fallback
        return safe.roundToInt().coerceIn(min.toInt(), max.toInt()).toFloat()
    }

    private fun sanitizeScalePercent(percent: Int): Int {
        val clamped = percent.coerceIn(MIN_SCALE_PERCENT, MAX_SCALE_PERCENT)
        val stepsFromMin = ((clamped - MIN_SCALE_PERCENT) / SCALE_STEP_PERCENT.toFloat()).roundToInt()
        return (MIN_SCALE_PERCENT + stepsFromMin * SCALE_STEP_PERCENT)
            .coerceIn(MIN_SCALE_PERCENT, MAX_SCALE_PERCENT)
    }

    companion object {
        private const val PREFS_NAME = "spider_battery_overlay_prefs"

        const val KEY_X_OFFSET_DP = "x_offset_dp"
        const val KEY_Y_OFFSET_DP = "y_offset_dp"
        const val KEY_SCALE_PERCENT = "overlay_scale_percent"
        const val KEY_OPACITY_PERCENT = "overlay_opacity_percent"
        const val KEY_AUTO_HIDE_LANDSCAPE = "auto_hide_landscape"

        const val KEY_TEST_MODE_ENABLED = "test_mode_enabled"
        const val KEY_TEST_BATTERY_PERCENT = "test_battery_percent"
        const val KEY_TEST_CHARGING = "test_charging"
        const val KEY_TEST_SNAP_REPLAY_NONCE = "test_snap_replay_nonce"

        const val DEFAULT_X_OFFSET_DP = 24f
        const val MIN_X_OFFSET_DP = 0f
        const val MAX_X_OFFSET_DP = 240f

        const val DEFAULT_Y_OFFSET_DP = 12f
        const val MIN_Y_OFFSET_DP = 0f
        const val MAX_Y_OFFSET_DP = 180f

        const val DEFAULT_SCALE_PERCENT = 100
        const val MIN_SCALE_PERCENT = 60
        const val MAX_SCALE_PERCENT = 150
        const val SCALE_STEP_PERCENT = 5

        const val DEFAULT_OPACITY_PERCENT = 88
        const val MIN_OPACITY_PERCENT = 40
        const val MAX_OPACITY_PERCENT = 100

        const val DEFAULT_AUTO_HIDE_LANDSCAPE = true
        const val DEFAULT_TEST_BATTERY_PERCENT = 50
    }
}
