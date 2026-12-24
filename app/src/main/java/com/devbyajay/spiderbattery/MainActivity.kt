package com.devbyajay.spiderbattery

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.devbyajay.spiderbattery.battery.BatteryMonitor
import com.devbyajay.spiderbattery.battery.BatterySnapshot
import com.devbyajay.spiderbattery.battery.ChargeSource
import com.devbyajay.spiderbattery.data.OverlayPreferences
import com.devbyajay.spiderbattery.databinding.ActivityMainBinding
import com.devbyajay.spiderbattery.service.OverlayForegroundService
import com.devbyajay.spiderbattery.state.OverlayRuntimeState
import com.google.android.material.snackbar.Snackbar
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Material 3 dark control panel for permissions, overlay toggle, live battery telemetry,
 * calibration controls, and Live Simulation / Test Mode.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var prefs: OverlayPreferences
    private var batteryMonitor: BatteryMonitor? = null

    private var isUpdatingSwitchProgrammatically = false
    private var isUpdatingControlsProgrammatically = false

    private val overlayPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            refreshPermissionAndControlUi()
        }

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            refreshPermissionAndControlUi()
            if (!granted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val permanentlyDenied = !shouldShowRequestPermissionRationale(
                    Manifest.permission.POST_NOTIFICATIONS,
                )
                if (permanentlyDenied) {
                    showNotificationSettingsSnackbar()
                }
            }
        }

    private val serviceStateListener: (Boolean) -> Unit = { isRunning ->
        renderServiceState(isRunning)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        prefs = OverlayPreferences(this)
        applySystemBarInsets()
        setupPermissionButtons()
        setupOverlaySwitch()
        setupCalibrationControls()
        setupTestModeControls()

        batteryMonitor = BatteryMonitor(this) { snapshot ->
            renderBatterySnapshot(snapshot)
        }

        renderBatterySnapshot(BatteryMonitor.readCurrentSnapshot(this))
        refreshPermissionAndControlUi()
    }

    override fun onStart() {
        super.onStart()
        OverlayRuntimeState.addListener(serviceStateListener)
        batteryMonitor?.start()
    }

    override fun onResume() {
        super.onResume()
        refreshPermissionAndControlUi()
        syncControlsWithPreferences()
    }

    override fun onStop() {
        batteryMonitor?.stop()
        OverlayRuntimeState.removeListener(serviceStateListener)
        super.onStop()
    }

    private fun applySystemBarInsets() {
        val baseLeft = binding.contentContainer.paddingLeft
        val baseTop = binding.contentContainer.paddingTop
        val baseRight = binding.contentContainer.paddingRight
        val baseBottom = binding.contentContainer.paddingBottom

        ViewCompat.setOnApplyWindowInsetsListener(binding.scrollRoot) { _, windowInsets ->
            val insets = windowInsets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout(),
            )
            binding.contentContainer.updatePadding(
                left = baseLeft + insets.left,
                top = baseTop + insets.top,
                right = baseRight + insets.right,
                bottom = baseBottom + insets.bottom,
            )
            windowInsets
        }
    }

    private fun setupPermissionButtons() {
        binding.btnGrantOverlay.setOnClickListener {
            openOverlayPermissionSettings()
        }

        binding.btnGrantNotification.setOnClickListener {
            requestNotificationPermission()
        }
    }

    private fun setupOverlaySwitch() {
        binding.switchOverlayService.setOnCheckedChangeListener { _, isChecked ->
            if (isUpdatingSwitchProgrammatically) return@setOnCheckedChangeListener

            if (isChecked) {
                if (!Settings.canDrawOverlays(this)) {
                    setSwitchCheckedSafely(false)
                    Snackbar.make(
                        binding.root,
                        R.string.msg_overlay_perm_required,
                        Snackbar.LENGTH_LONG,
                    ).setAction(R.string.btn_grant_overlay) {
                        openOverlayPermissionSettings()
                    }.show()
                    return@setOnCheckedChangeListener
                }
                ContextCompat.startForegroundService(
                    this,
                    OverlayForegroundService.createStartIntent(this),
                )
            } else {
                stopService(OverlayForegroundService.createStopIntent(this))
            }
        }
    }

    private fun setupCalibrationControls() {
        binding.sliderScale.setLabelFormatter { value ->
            String.format(Locale.US, "%.2fx", value / 100f)
        }
        binding.sliderOpacity.setLabelFormatter { value ->
            "${value.roundToInt()}%"
        }

        binding.sliderXOffset.addOnChangeListener { _, value, fromUser ->
            if (fromUser) {
                prefs.setXOffsetDp(value)
                updateCalibrationLabels(
                    xDp = value,
                    yDp = binding.sliderYOffset.value,
                    scalePercent = binding.sliderScale.value.roundToInt(),
                    opacityPercent = binding.sliderOpacity.value.roundToInt(),
                )
            }
        }

        binding.sliderYOffset.addOnChangeListener { _, value, fromUser ->
            if (fromUser) {
                prefs.setYOffsetDp(value)
                updateCalibrationLabels(
                    xDp = binding.sliderXOffset.value,
                    yDp = value,
                    scalePercent = binding.sliderScale.value.roundToInt(),
                    opacityPercent = binding.sliderOpacity.value.roundToInt(),
                )
            }
        }

        binding.sliderScale.addOnChangeListener { _, value, fromUser ->
            if (fromUser) {
                val scalePercent = value.roundToInt()
                prefs.setScalePercent(scalePercent)
                updateCalibrationLabels(
                    xDp = binding.sliderXOffset.value,
                    yDp = binding.sliderYOffset.value,
                    scalePercent = scalePercent,
                    opacityPercent = binding.sliderOpacity.value.roundToInt(),
                )
            }
        }

        binding.sliderOpacity.addOnChangeListener { _, value, fromUser ->
            if (fromUser) {
                val opacityPercent = value.roundToInt()
                prefs.setOpacityPercent(opacityPercent)
                updateCalibrationLabels(
                    xDp = binding.sliderXOffset.value,
                    yDp = binding.sliderYOffset.value,
                    scalePercent = binding.sliderScale.value.roundToInt(),
                    opacityPercent = opacityPercent,
                )
            }
        }

        binding.switchAutoHideLandscape.setOnCheckedChangeListener { _, isChecked ->
            if (isUpdatingControlsProgrammatically) return@setOnCheckedChangeListener
            prefs.setAutoHideLandscapeEnabled(isChecked)
        }

        binding.btnResetCalibration.setOnClickListener {
            prefs.resetCalibration()
            syncControlsWithPreferences()
        }
    }

    private fun setupTestModeControls() {
        binding.sliderTestBattery.setLabelFormatter { value ->
            "${value.roundToInt()}%"
        }

        binding.switchTestMode.setOnCheckedChangeListener { _, isChecked ->
            if (isUpdatingControlsProgrammatically) return@setOnCheckedChangeListener
            prefs.setTestModeEnabled(isChecked)
            renderTestModeState(isChecked)
        }

        binding.sliderTestBattery.addOnChangeListener { _, value, fromUser ->
            if (fromUser) {
                val pct = value.roundToInt()
                prefs.setTestBatteryPercent(pct)
                binding.tvTestBatteryLabel.text = getString(R.string.test_battery_format, pct)
            }
        }

        binding.switchTestCharging.setOnCheckedChangeListener { _, isChecked ->
            if (isUpdatingControlsProgrammatically) return@setOnCheckedChangeListener
            prefs.setTestCharging(isChecked)
        }

        binding.btnReplayWebSnap.setOnClickListener {
            if (!prefs.isTestModeEnabled()) return@setOnClickListener

            // Ensure simulated values are in the <= 20% non-charging state so snap plays immediately.
            if (prefs.getTestBatteryPercent() > 20 || prefs.isTestCharging()) {
                prefs.setTestBatteryPercent(15)
                prefs.setTestCharging(false)
                syncControlsWithPreferences()
            }
            prefs.triggerTestSnapReplay()
            Snackbar.make(
                binding.root,
                R.string.msg_replay_snap_triggered,
                Snackbar.LENGTH_SHORT,
            ).show()
        }

        syncControlsWithPreferences()
    }

    private fun syncControlsWithPreferences() {
        isUpdatingControlsProgrammatically = true
        try {
            val xDp = prefs.getXOffsetDp()
            val yDp = prefs.getYOffsetDp()
            val scalePercent = prefs.getScalePercent()
            val opacityPercent = prefs.getOpacityPercent()
            val autoHideLandscape = prefs.isAutoHideLandscapeEnabled()

            binding.sliderXOffset.value = xDp
            binding.sliderYOffset.value = yDp
            binding.sliderScale.value = scalePercent.toFloat()
            binding.sliderOpacity.value = opacityPercent.toFloat()
            binding.switchAutoHideLandscape.isChecked = autoHideLandscape
            updateCalibrationLabels(xDp, yDp, scalePercent, opacityPercent)

            val testEnabled = prefs.isTestModeEnabled()
            val testBattery = prefs.getTestBatteryPercent()
            val testCharging = prefs.isTestCharging()

            binding.switchTestMode.isChecked = testEnabled
            binding.sliderTestBattery.value = testBattery.toFloat()
            binding.tvTestBatteryLabel.text = getString(R.string.test_battery_format, testBattery)
            binding.switchTestCharging.isChecked = testCharging
            renderTestModeState(testEnabled)
        } finally {
            isUpdatingControlsProgrammatically = false
        }
    }

    private fun updateCalibrationLabels(
        xDp: Float,
        yDp: Float,
        scalePercent: Int,
        opacityPercent: Int,
    ) {
        binding.tvXOffsetLabel.text = getString(R.string.x_offset_format, xDp.roundToInt())
        binding.tvYOffsetLabel.text = getString(R.string.y_offset_format, yDp.roundToInt())
        binding.tvScaleLabel.text = getString(R.string.scale_format, scalePercent / 100f)
        binding.tvOpacityLabel.text = getString(R.string.opacity_format, opacityPercent)
    }

    private fun renderTestModeState(testEnabled: Boolean) {
        binding.sliderTestBattery.isEnabled = testEnabled
        binding.switchTestCharging.isEnabled = testEnabled
        binding.btnReplayWebSnap.isEnabled = testEnabled
        binding.layoutTestControls.alpha = if (testEnabled) 1.0f else 0.45f

        if (testEnabled) {
            binding.tvTestModeBadge.setText(R.string.badge_mode_test)
            binding.tvTestModeBadge.setTextColor(
                ContextCompat.getColor(this, R.color.spider_red_on_container),
            )
            binding.cardTestModeBadge.setCardBackgroundColor(
                ContextCompat.getColor(this, R.color.spider_red_container),
            )
            binding.cardPreviewTest.strokeColor =
                ContextCompat.getColor(this, R.color.spider_red)
        } else {
            binding.tvTestModeBadge.setText(R.string.badge_mode_live)
            binding.tvTestModeBadge.setTextColor(
                ContextCompat.getColor(this, R.color.status_green),
            )
            binding.cardTestModeBadge.setCardBackgroundColor(
                ContextCompat.getColor(this, R.color.status_green_bg),
            )
            binding.cardPreviewTest.strokeColor =
                ContextCompat.getColor(this, R.color.outline_subtle)
        }
    }

    private fun refreshPermissionAndControlUi() {
        val hasOverlayPermission = Settings.canDrawOverlays(this)
        if (hasOverlayPermission) {
            binding.tvOverlayPermissionStatus.setText(R.string.overlay_permission_granted)
            binding.tvOverlayPermissionStatus.setTextColor(
                ContextCompat.getColor(this, R.color.status_green),
            )
            binding.btnGrantOverlay.visibility = View.GONE
        } else {
            binding.tvOverlayPermissionStatus.setText(R.string.overlay_permission_missing)
            binding.tvOverlayPermissionStatus.setTextColor(
                ContextCompat.getColor(this, R.color.status_amber),
            )
            binding.btnGrantOverlay.visibility = View.VISIBLE
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            binding.layoutNotificationPermission.visibility = View.VISIBLE
            val hasNotificationPermission = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED

            if (hasNotificationPermission) {
                binding.tvNotificationPermissionStatus.setText(R.string.notification_permission_granted)
                binding.tvNotificationPermissionStatus.setTextColor(
                    ContextCompat.getColor(this, R.color.status_green),
                )
                binding.btnGrantNotification.visibility = View.GONE
            } else {
                binding.tvNotificationPermissionStatus.setText(R.string.notification_permission_missing)
                binding.tvNotificationPermissionStatus.setTextColor(
                    ContextCompat.getColor(this, R.color.status_amber),
                )
                binding.btnGrantNotification.visibility = View.VISIBLE
            }
        } else {
            binding.layoutNotificationPermission.visibility = View.GONE
        }

        renderServiceState(OverlayRuntimeState.isServiceRunning())
    }

    private fun renderServiceState(isRunning: Boolean) {
        val hasOverlayPermission = Settings.canDrawOverlays(this)
        setSwitchCheckedSafely(isRunning)

        if (isRunning) {
            binding.tvServiceBadge.setText(R.string.status_overlay_active)
            binding.tvServiceBadge.setTextColor(
                ContextCompat.getColor(this, R.color.status_green),
            )
            binding.cardStatusBadge.setCardBackgroundColor(
                ContextCompat.getColor(this, R.color.status_green_bg),
            )
            binding.tvOverlayServiceHint.setText(R.string.switch_overlay_hint_running)
        } else {
            binding.tvServiceBadge.setText(R.string.status_overlay_stopped)
            binding.tvServiceBadge.setTextColor(
                ContextCompat.getColor(this, R.color.text_secondary),
            )
            binding.cardStatusBadge.setCardBackgroundColor(
                ContextCompat.getColor(this, R.color.status_inactive_bg),
            )
            binding.tvOverlayServiceHint.setText(
                if (hasOverlayPermission) {
                    R.string.switch_overlay_hint_ready
                } else {
                    R.string.switch_overlay_hint_missing_perm
                },
            )
        }
    }

    private fun renderBatterySnapshot(snapshot: BatterySnapshot) {
        binding.tvBatteryPercent.text = getString(R.string.battery_percent_format, snapshot.percentage)

        binding.progressBattery.setProgressCompat(snapshot.percentage, true)

        val statusTextRes = when {
            snapshot.isCharging -> R.string.battery_status_charging
            snapshot.isFull -> R.string.battery_status_full
            else -> R.string.battery_status_discharging
        }
        binding.tvChargingStatus.setText(statusTextRes)

        val statusColorRes = when {
            snapshot.isCharging || snapshot.isFull -> R.color.status_green
            snapshot.percentage <= 20 -> R.color.spider_red
            else -> R.color.text_primary
        }
        val statusColor = ContextCompat.getColor(this, statusColorRes)
        binding.tvChargingStatus.setTextColor(statusColor)
        binding.progressBattery.setIndicatorColor(
            if (snapshot.isCharging || snapshot.isFull) {
                ContextCompat.getColor(this, R.color.status_green)
            } else {
                ContextCompat.getColor(this, R.color.spider_red)
            },
        )

        val sourceLabel = when (snapshot.chargeSource) {
            ChargeSource.BATTERY -> getString(R.string.battery_source_battery)
            ChargeSource.AC -> getString(R.string.battery_source_ac)
            ChargeSource.USB -> getString(R.string.battery_source_usb)
            ChargeSource.WIRELESS -> getString(R.string.battery_source_wireless)
            ChargeSource.DOCK -> getString(R.string.battery_source_dock)
            ChargeSource.EXTERNAL -> getString(R.string.battery_source_unknown)
        }
        binding.tvPowerSource.text = getString(R.string.battery_source_format, sourceLabel)
    }

    private fun setSwitchCheckedSafely(checked: Boolean) {
        if (binding.switchOverlayService.isChecked == checked) return
        isUpdatingSwitchProgrammatically = true
        binding.switchOverlayService.isChecked = checked
        isUpdatingSwitchProgrammatically = false
    }

    private fun openOverlayPermissionSettings() {
        val packageIntent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:$packageName"),
        )
        try {
            overlayPermissionLauncher.launch(packageIntent)
        } catch (_: ActivityNotFoundException) {
            try {
                overlayPermissionLauncher.launch(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
            } catch (_: ActivityNotFoundException) {
                openAppDetailsSettings()
            }
        }
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun showNotificationSettingsSnackbar() {
        Snackbar.make(
            binding.root,
            R.string.msg_notification_perm_settings,
            Snackbar.LENGTH_LONG,
        ).setAction(R.string.msg_open_settings) {
            openNotificationSettings()
        }.show()
    }

    private fun openNotificationSettings() {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        }
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            openAppDetailsSettings()
        }
    }

    private fun openAppDetailsSettings() {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:$packageName"),
        )
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            // Device has no settings activity handler.
        }
    }
}
