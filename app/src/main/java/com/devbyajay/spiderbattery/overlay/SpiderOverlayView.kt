package com.devbyajay.spiderbattery.overlay

import android.content.Context
import android.graphics.Canvas
import android.util.TypedValue
import android.view.Choreographer
import android.view.View
import com.devbyajay.spiderbattery.battery.BatterySnapshot
import com.devbyajay.spiderbattery.battery.ChargeSource
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Transparent non-interactive overlay view rendering the animated chibi Spider-Man
 * and web physics across all 4 battery states:
 * 1. Full/High (80–100%, not charging): short taut web perch with idle breathing bounce.
 * 2. Medium (21–79%, not charging): proportional web length with upside-down pendulum swing.
 * 3. Low (<= 20%, not charging): tension shiver -> web snap -> gravity fall & fade + calm rest loop.
 * 4. Charging (any % while charging): hand-over-hand web climb with glowing energy sparks.
 *
 * Completely stops its [Choreographer] loop when paused on screen-off or hidden in landscape.
 */
class SpiderOverlayView(context: Context) : View(context) {

    private enum class AnimationState {
        HIGH_PERCH,
        MEDIUM_DANGLE,
        LOW_WEB_SNAP,
        CHARGING_CLIMB,
    }

    private val renderer = SpiderManRenderer()
    private val choreographer: Choreographer = Choreographer.getInstance()

    private var scaleFactor: Float = 1.0f
    private var overlayAlpha: Float = 0.88f

    private var batterySnapshot = BatterySnapshot(
        percentage = 85,
        isCharging = false,
        isFull = false,
        chargeSource = ChargeSource.BATTERY,
    )
    private var currentState: AnimationState = AnimationState.HIGH_PERCH

    private var isDrawingPaused: Boolean = false
    private var isHiddenInLandscape: Boolean = false
    private var isLoopRunning: Boolean = false

    private var lastFrameNanos: Long = 0L
    private var stateElapsedSec: Float = 0f
    private var smoothedWebLengthUnits: Float = 18f

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!shouldAnimate()) {
                isLoopRunning = false
                return
            }
            val dtSec = if (lastFrameNanos == 0L) {
                0.016f
            } else {
                ((frameTimeNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
            }
            lastFrameNanos = frameTimeNanos
            stateElapsedSec += dtSec

            stepPhysics(dtSec)
            invalidate()

            choreographer.postFrameCallback(this)
        }
    }

    init {
        setWillNotDraw(false)
        isClickable = false
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        alpha = overlayAlpha
    }

    fun updateBattery(snapshot: BatterySnapshot) {
        val nextState = resolveState(snapshot)
        val stateChanged = nextState != currentState
        batterySnapshot = snapshot
        currentState = nextState

        if (stateChanged) {
            stateElapsedSec = 0f
        }
        if (shouldAnimate() && !isLoopRunning) {
            startAnimationLoop()
        } else if (shouldAnimate()) {
            invalidate()
        }
    }

    fun replayWebSnap() {
        currentState = AnimationState.LOW_WEB_SNAP
        stateElapsedSec = 0f
        smoothedWebLengthUnits = LOW_HANG_WEB_UNITS
        if (shouldAnimate()) {
            if (!isLoopRunning) {
                startAnimationLoop()
            } else {
                invalidate()
            }
        }
    }

    fun setScaleFactor(scale: Float) {
        val clamped = scale.coerceIn(0.6f, 1.5f)
        if (kotlin.math.abs(scaleFactor - clamped) < 0.001f) return
        scaleFactor = clamped
        requestLayout()
        invalidate()
    }

    fun setOverlayOpacity(opacity: Float) {
        val clamped = opacity.coerceIn(0.4f, 1.0f)
        overlayAlpha = clamped
        alpha = clamped
    }

    fun setDrawingPaused(paused: Boolean) {
        if (isDrawingPaused == paused) return
        isDrawingPaused = paused
        syncVisibilityAndLoop()
    }

    fun setHiddenInLandscape(hidden: Boolean) {
        if (isHiddenInLandscape == hidden) return
        isHiddenInLandscape = hidden
        syncVisibilityAndLoop()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        syncVisibilityAndLoop()
    }

    override fun onDetachedFromWindow() {
        stopAnimationLoop()
        super.onDetachedFromWindow()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility == VISIBLE && shouldAnimate()) {
            startAnimationLoop()
        } else if (visibility != VISIBLE) {
            stopAnimationLoop()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val desiredWidth = (dp(BASE_WIDTH_DP) * scaleFactor).toInt().coerceAtLeast(1)
        val desiredHeight = (dp(BASE_HEIGHT_DP) * scaleFactor).toInt().coerceAtLeast(1)
        setMeasuredDimension(
            resolveSize(desiredWidth, widthMeasureSpec),
            resolveSize(desiredHeight, heightMeasureSpec),
        )
    }

    override fun onDraw(canvas: Canvas) {
        if (isDrawingPaused || isHiddenInLandscape || width <= 0 || height <= 0) return

        val unitPx = dp(1f) * scaleFactor
        val pose = buildPose(unitPx)
        renderer.draw(canvas, pose, unitPx)
    }

    private fun resolveState(snapshot: BatterySnapshot): AnimationState {
        return when {
            snapshot.isCharging -> AnimationState.CHARGING_CLIMB
            snapshot.percentage >= 80 -> AnimationState.HIGH_PERCH
            snapshot.percentage <= 20 -> AnimationState.LOW_WEB_SNAP
            else -> AnimationState.MEDIUM_DANGLE
        }
    }

    private fun shouldAnimate(): Boolean {
        return isAttachedToWindow &&
            !isDrawingPaused &&
            !isHiddenInLandscape &&
            windowVisibility == VISIBLE
    }

    private fun syncVisibilityAndLoop() {
        val hideView = isDrawingPaused || isHiddenInLandscape
        visibility = if (hideView) GONE else VISIBLE
        if (shouldAnimate()) {
            startAnimationLoop()
        } else {
            stopAnimationLoop()
        }
    }

    private fun startAnimationLoop() {
        if (isLoopRunning) return
        isLoopRunning = true
        lastFrameNanos = 0L
        choreographer.removeFrameCallback(frameCallback)
        choreographer.postFrameCallback(frameCallback)
    }

    private fun stopAnimationLoop() {
        isLoopRunning = false
        lastFrameNanos = 0L
        choreographer.removeFrameCallback(frameCallback)
    }

    private fun stepPhysics(dtSec: Float) {
        val targetLength = when (currentState) {
            AnimationState.HIGH_PERCH -> 12f
            AnimationState.MEDIUM_DANGLE -> mediumTargetWebUnits(batterySnapshot.percentage)
            AnimationState.LOW_WEB_SNAP -> LOW_HANG_WEB_UNITS
            AnimationState.CHARGING_CLIMB -> 56f
        }
        val lerpAlpha = (dtSec * 6.5f).coerceIn(0f, 1f)
        smoothedWebLengthUnits += (targetLength - smoothedWebLengthUnits) * lerpAlpha

        if (currentState == AnimationState.LOW_WEB_SNAP && stateElapsedSec >= LOW_CYCLE_TOTAL_SEC) {
            stateElapsedSec %= LOW_CYCLE_TOTAL_SEC
        }
    }

    private fun mediumTargetWebUnits(percentage: Int): Float {
        // 79% -> short (28 units), 21% -> long (162 units) inside 280dp base height.
        val clamped = percentage.coerceIn(21, 79)
        val fraction = (79 - clamped) / 58f
        return 28f + fraction * 134f
    }

    private fun buildPose(unitPx: Float): SpiderPose {
        val anchorX = width / 2f
        val anchorY = 6f * unitPx
        val t = stateElapsedSec

        return when (currentState) {
            AnimationState.HIGH_PERCH -> buildHighPerchPose(anchorX, anchorY, unitPx, t)
            AnimationState.MEDIUM_DANGLE -> buildMediumDanglePose(anchorX, anchorY, unitPx, t)
            AnimationState.LOW_WEB_SNAP -> buildLowSnapPose(anchorX, anchorY, unitPx, t)
            AnimationState.CHARGING_CLIMB -> buildChargingClimbPose(anchorX, anchorY, unitPx, t)
        }
    }

    private fun buildHighPerchPose(
        anchorX: Float,
        anchorY: Float,
        unitPx: Float,
        t: Float,
    ): SpiderPose {
        val breath = sin(t * 2.4f)
        val microDriftX = sin(t * 0.75f) * 1.4f * unitPx
        val bounceY = breath * 1.5f * unitPx
        val charX = anchorX + microDriftX
        val charY = anchorY + 26f * unitPx + bounceY
        val webEndY = (charY - 11f * unitPx).coerceAtLeast(anchorY + 4f * unitPx)

        val armBreath = breath * 5f
        val legBreath = breath * 4f

        return SpiderPose(
            anchorX = anchorX,
            anchorY = anchorY,
            webEndX = charX,
            webEndY = webEndY,
            webStrokeUnits = 2.4f,
            characterX = charX,
            characterY = charY,
            characterRotationDeg = breath * 2.0f,
            leftShoulderDeg = 136f + armBreath,
            leftElbowDeg = 76f - armBreath * 0.6f,
            rightShoulderDeg = 44f - armBreath,
            rightElbowDeg = 104f + armBreath * 0.6f,
            leftHipDeg = 146f + legBreath,
            leftKneeDeg = 72f - legBreath,
            rightHipDeg = 34f - legBreath,
            rightKneeDeg = 108f + legBreath,
        )
    }

    private fun buildMediumDanglePose(
        anchorX: Float,
        anchorY: Float,
        unitPx: Float,
        t: Float,
    ): SpiderPose {
        val webLenPx = smoothedWebLengthUnits * unitPx
        val swingDeg = sin(t * 1.55f) * 6.5f
        val swingRad = Math.toRadians(swingDeg.toDouble())

        val webEndX = anchorX + (sin(swingRad) * webLenPx).toFloat()
        val webEndY = anchorY + (cos(swingRad) * webLenPx).toFloat()

        // Boots sit at +21 local units; when rotated 180 deg, character center sits 20 units below webEnd.
        val bootAttachOffsetPx = 20f * unitPx
        val charX = webEndX + (sin(swingRad) * bootAttachOffsetPx).toFloat()
        val charY = webEndY + (cos(swingRad) * bootAttachOffsetPx).toFloat()

        val chillSway = sin(t * 1.9f) * 4f

        return SpiderPose(
            anchorX = anchorX,
            anchorY = anchorY,
            webEndX = webEndX,
            webEndY = webEndY,
            webStrokeUnits = 1.55f,
            characterX = charX,
            characterY = charY,
            characterRotationDeg = 180f - swingDeg,
            leftShoulderDeg = 148f + chillSway,
            leftElbowDeg = 24f - chillSway * 0.5f,
            rightShoulderDeg = 32f - chillSway,
            rightElbowDeg = 156f + chillSway * 0.5f,
            leftHipDeg = 96f,
            leftKneeDeg = 84f,
            rightHipDeg = 84f,
            rightKneeDeg = 96f,
        )
    }

    private fun buildLowSnapPose(
        anchorX: Float,
        anchorY: Float,
        unitPx: Float,
        t: Float,
    ): SpiderPose {
        val cycleT = t % LOW_CYCLE_TOTAL_SEC
        val baseWebPx = LOW_HANG_WEB_UNITS * unitPx
        val bootAttachPx = 20f * unitPx

        return when {
            // Phase 1: Brief tension shiver before snapping.
            cycleT < LOW_SHIVER_END_SEC -> {
                val p = (cycleT / LOW_SHIVER_END_SEC).coerceIn(0f, 1f)
                val shiverPx = sin(cycleT * 52f) * (1.2f + 1.4f * p) * unitPx
                val webEndX = anchorX + shiverPx * 0.65f
                val webEndY = anchorY + baseWebPx
                val charX = webEndX + shiverPx * 0.35f
                val charY = webEndY + bootAttachPx

                SpiderPose(
                    anchorX = anchorX,
                    anchorY = anchorY,
                    webEndX = webEndX,
                    webEndY = webEndY,
                    webStrokeUnits = 1.15f,
                    webTensionPulse = p,
                    characterX = charX,
                    characterY = charY,
                    characterRotationDeg = 180f + sin(cycleT * 38f) * 3.5f,
                    leftShoulderDeg = 144f + sin(cycleT * 42f) * 10f,
                    leftElbowDeg = 28f,
                    rightShoulderDeg = 36f - sin(cycleT * 42f) * 10f,
                    rightElbowDeg = 152f,
                    leftHipDeg = 96f,
                    leftKneeDeg = 84f,
                    rightHipDeg = 84f,
                    rightKneeDeg = 96f,
                )
            }

            // Phase 2: Web snapped -> upper curl + gravity tumble fall & fade out.
            cycleT < LOW_FALL_END_SEC -> {
                val fallT = cycleT - LOW_SHIVER_END_SEC
                val fallDuration = LOW_FALL_END_SEC - LOW_SHIVER_END_SEC
                val fallFraction = (fallT / fallDuration).coerceIn(0f, 1f)
                val curlProgress = (fallT / 0.35f).coerceIn(0f, 1f)

                val startCharY = anchorY + baseWebPx + bootAttachPx
                val maxDropPx = (height - startCharY - 22f * unitPx).coerceAtLeast(90f * unitPx)
                val dropOffsetPx = maxDropPx * (fallFraction * fallFraction)

                val driftX = sin(fallFraction * PI.toFloat() * 1.4f) * 9f * unitPx
                val fadeAlpha = if (fallFraction < 0.55f) {
                    1f
                } else {
                    1f - ((fallFraction - 0.55f) / 0.45f).coerceIn(0f, 1f)
                }

                val flail = sin(fallT * 20f) * 32f
                val legFlail = cos(fallT * 17f) * 24f

                SpiderPose(
                    anchorX = anchorX,
                    anchorY = anchorY,
                    webSnapped = true,
                    webCurlProgress = curlProgress,
                    showTrailingWeb = true,
                    trailingWebLengthUnits = 16f * (1f - curlProgress * 0.4f),
                    lowBatteryPulseAlpha = 0.45f * curlProgress,
                    characterX = anchorX + driftX,
                    characterY = startCharY + dropOffsetPx,
                    characterRotationDeg = 180f + fallFraction * 255f,
                    characterAlpha = fadeAlpha,
                    leftShoulderDeg = -135f + flail,
                    leftElbowDeg = -105f - flail * 0.6f,
                    rightShoulderDeg = -45f - flail,
                    rightElbowDeg = -75f + flail * 0.6f,
                    leftHipDeg = 128f + legFlail,
                    leftKneeDeg = 95f - legFlail * 0.5f,
                    rightHipDeg = 52f - legFlail,
                    rightKneeDeg = 85f + legFlail * 0.5f,
                )
            }

            // Phase 3: Calm 6-second rest with pulsing low-battery indicator near snapped stub.
            cycleT < LOW_REST_END_SEC -> {
                val restT = cycleT - LOW_FALL_END_SEC
                val pulse = 0.25f + 0.65f * ((sin(restT * 2.3f) + 1f) * 0.5f)
                SpiderPose(
                    anchorX = anchorX,
                    anchorY = anchorY,
                    webSnapped = true,
                    webCurlProgress = 1f,
                    lowBatteryPulseAlpha = pulse,
                    characterAlpha = 0f,
                )
            }

            // Phase 4: Brief gentle weak-thread re-entry before repeating.
            else -> {
                val reenterP = ((cycleT - LOW_REST_END_SEC) /
                    (LOW_CYCLE_TOTAL_SEC - LOW_REST_END_SEC)).coerceIn(0f, 1f)
                val eased = 1f - (1f - reenterP) * (1f - reenterP)
                val webEndY = anchorY + baseWebPx * (0.28f + 0.72f * eased)
                val charY = webEndY + bootAttachPx

                SpiderPose(
                    anchorX = anchorX,
                    anchorY = anchorY,
                    webEndX = anchorX,
                    webEndY = webEndY,
                    webStrokeUnits = 1.15f,
                    characterX = anchorX,
                    characterY = charY,
                    characterRotationDeg = 180f,
                    characterAlpha = eased,
                    leftShoulderDeg = 148f,
                    leftElbowDeg = 24f,
                    rightShoulderDeg = 32f,
                    rightElbowDeg = 156f,
                    leftHipDeg = 96f,
                    leftKneeDeg = 84f,
                    rightHipDeg = 84f,
                    rightKneeDeg = 96f,
                )
            }
        }
    }

    private fun buildChargingClimbPose(
        anchorX: Float,
        anchorY: Float,
        unitPx: Float,
        t: Float,
    ): SpiderPose {
        // Smooth entry climb toward the upper battery icon zone, then continuous hand-over-hand climb.
        val shootEntry = (t / 0.45f).coerceIn(0f, 1f)
        val baseClimbDist = (smoothedWebLengthUnits.coerceIn(38f, 110f)) * (1f - 0.35f * shootEntry)
        val climbBob = sin(t * 6.8f) * 4.5f
        val charY = anchorY + (baseClimbDist + climbBob) * unitPx
        val charX = anchorX + sin(t * 3.4f) * 1.8f * unitPx

        val cycle = sin(t * 7.2f)
        val rightCycle = -cycle
        val sparkProgress = (t * 0.95f) % 1f

        return SpiderPose(
            anchorX = anchorX,
            anchorY = anchorY,
            webEndX = charX,
            webEndY = (charY - 10f * unitPx).coerceAtLeast(anchorY + 6f * unitPx),
            webStrokeUnits = 1.9f,
            chargingSparkProgress = sparkProgress,
            characterX = charX,
            characterY = charY,
            characterRotationDeg = cycle * 4.5f,
            leftShoulderDeg = -162f + cycle * 52f,
            leftElbowDeg = -cycle * 55f,
            rightShoulderDeg = -18f - rightCycle * 52f,
            rightElbowDeg = -180f + rightCycle * 55f,
            leftHipDeg = 104f + cycle * 28f,
            leftKneeDeg = 88f - cycle * 22f,
            rightHipDeg = 76f - rightCycle * 28f,
            rightKneeDeg = 92f + rightCycle * 22f,
        )
    }

    private fun dp(value: Float): Float = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        value,
        resources.displayMetrics,
    )

    companion object {
        private const val BASE_WIDTH_DP = 104f
        private const val BASE_HEIGHT_DP = 280f

        private const val LOW_HANG_WEB_UNITS = 76f
        private const val LOW_SHIVER_END_SEC = 0.75f
        private const val LOW_FALL_END_SEC = 2.35f
        private const val LOW_REST_END_SEC = 8.35f
        private const val LOW_CYCLE_TOTAL_SEC = 8.85f
    }
}
