package com.devbyajay.spiderbattery.overlay

/**
 * Snapshot of all geometric and visual parameters required to render one frame
 * of the web line and chibi Spider-Man character.
 */
internal data class SpiderPose(
    val anchorX: Float = 0f,
    val anchorY: Float = 0f,
    val webEndX: Float = 0f,
    val webEndY: Float = 0f,
    val webStrokeUnits: Float = 1.6f,
    val webSnapped: Boolean = false,
    val webCurlProgress: Float = 0f,
    val webTensionPulse: Float = 0f,
    val showTrailingWeb: Boolean = false,
    val trailingWebLengthUnits: Float = 0f,
    val chargingSparkProgress: Float = -1f,
    val lowBatteryPulseAlpha: Float = 0f,
    val characterX: Float = 0f,
    val characterY: Float = 0f,
    val characterRotationDeg: Float = 0f,
    val characterAlpha: Float = 1f,
    val leftShoulderDeg: Float = 135f,
    val leftElbowDeg: Float = 75f,
    val rightShoulderDeg: Float = 45f,
    val rightElbowDeg: Float = 105f,
    val leftHipDeg: Float = 145f,
    val leftKneeDeg: Float = 72f,
    val rightHipDeg: Float = 35f,
    val rightKneeDeg: Float = 108f,
)

