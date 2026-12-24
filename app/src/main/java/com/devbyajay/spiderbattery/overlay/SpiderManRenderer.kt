package com.devbyajay.spiderbattery.overlay

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Stateless, allocation-free Canvas renderer for the web line, effects, and stylized chibi Spider-Man.
 *
 * All geometry uses resolution-independent "chibi units" scaled via [unitPx] (`density * scaleFactor`)
 * inside [draw] so the character looks crisp from 0.6x to 1.5x without bitmap assets.
 */
internal class SpiderManRenderer {

    private val spiderRed = Color.rgb(230, 36, 41)
    private val spiderRedShade = Color.rgb(185, 22, 29)
    private val spiderBlue = Color.rgb(29, 78, 216)
    private val inkDark = Color.rgb(15, 20, 30)
    private val webPatternInk = Color.argb(145, 20, 24, 34)
    private val webWhite = Color.argb(242, 245, 248, 255)
    private val webShadow = Color.argb(125, 10, 14, 22)
    private val chargeGreen = Color.rgb(34, 197, 94)
    private val chargeBlue = Color.rgb(96, 165, 250)
    private val warningRed = Color.rgb(239, 68, 68)

    private val webShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = webShadow
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private val webMainPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = webWhite
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private val webAccentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = chargeBlue
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private val anchorDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = webWhite
        style = Paint.Style.FILL
    }

    private val anchorOutlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = webShadow
        style = Paint.Style.FILL
    }

    private val sparkGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = chargeGreen
        style = Paint.Style.FILL
    }

    private val sparkCorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }

    private val redFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = spiderRed
        style = Paint.Style.FILL
    }

    private val redShadePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = spiderRedShade
        style = Paint.Style.FILL
    }

    private val blueFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = spiderBlue
        style = Paint.Style.FILL
    }

    private val inkStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = inkDark
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }

    private val webPatternPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = webPatternInk
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private val eyeWhitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }

    private val eyeOutlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = inkDark
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }

    private val blueLimbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = spiderBlue
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private val redLimbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = spiderRed
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private val limbOutlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = inkDark
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private val spiderEmblemPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = inkDark
        style = Paint.Style.FILL
    }

    private val warningDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = warningRed
        style = Paint.Style.FILL
    }

    // Pre-allocated geometry objects (zero allocation inside onDraw).
    private val headRect = RectF()
    private val torsoRect = RectF()
    private val beltRect = RectF()
    private val webArcRect = RectF()
    private val layerBoundsRect = RectF()
    private val headPath = Path()
    private val torsoPath = Path()
    private val chestRedPath = Path()
    private val leftEyePath = Path()
    private val rightEyePath = Path()
    private val curledWebPath = Path()

    init {
        buildStaticPaths()
    }

    private fun buildStaticPaths() {
        headRect.set(-11.2f, -21.2f, 11.2f, -0.4f)
        headPath.reset()
        headPath.addOval(headRect, Path.Direction.CW)

        torsoRect.set(-6.8f, -1.2f, 6.8f, 11.4f)
        torsoPath.reset()
        torsoPath.addRoundRect(torsoRect, 4.4f, 4.4f, Path.Direction.CW)

        // Classic Spider-Man red chest V + center torso stripe.
        chestRedPath.reset()
        chestRedPath.moveTo(-6.6f, -0.8f)
        chestRedPath.lineTo(6.6f, -0.8f)
        chestRedPath.lineTo(6.4f, 4.0f)
        chestRedPath.lineTo(2.4f, 5.2f)
        chestRedPath.lineTo(2.2f, 10.6f)
        chestRedPath.lineTo(-2.2f, 10.6f)
        chestRedPath.lineTo(-2.4f, 5.2f)
        chestRedPath.lineTo(-6.4f, 4.0f)
        chestRedPath.close()

        // Angled iconic almond eyes.
        leftEyePath.reset()
        leftEyePath.moveTo(-8.8f, -13.6f)
        leftEyePath.quadTo(-4.8f, -12.6f, -2.1f, -8.8f)
        leftEyePath.quadTo(-5.8f, -7.2f, -8.8f, -13.6f)
        leftEyePath.close()

        rightEyePath.reset()
        rightEyePath.moveTo(8.8f, -13.6f)
        rightEyePath.quadTo(4.8f, -12.6f, 2.1f, -8.8f)
        rightEyePath.quadTo(5.8f, -7.2f, 8.8f, -13.6f)
        rightEyePath.close()
    }

    fun draw(canvas: Canvas, pose: SpiderPose, unitPx: Float) {
        if (unitPx <= 0f) return

        drawWeb(canvas, pose, unitPx)

        if (pose.lowBatteryPulseAlpha > 0.01f) {
            drawLowBatteryWarningDot(canvas, pose, unitPx)
        }

        if (pose.characterAlpha > 0.01f) {
            drawCharacter(canvas, pose, unitPx)
        }
    }

    private fun drawWeb(canvas: Canvas, pose: SpiderPose, unitPx: Float) {
        val strokePx = pose.webStrokeUnits * unitPx
        webShadowPaint.strokeWidth = strokePx + 1.8f * unitPx
        webMainPaint.strokeWidth = strokePx

        // Subtle anchor hub at top.
        canvas.drawCircle(pose.anchorX, pose.anchorY, 2.9f * unitPx, anchorOutlinePaint)
        canvas.drawCircle(pose.anchorX, pose.anchorY, 2.0f * unitPx, anchorDotPaint)

        if (!pose.webSnapped) {
            // Tension tint when close to snapping.
            if (pose.webTensionPulse > 0.01f) {
                webMainPaint.color = blendColor(
                    webWhite,
                    warningRed,
                    pose.webTensionPulse.coerceIn(0f, 1f),
                )
            } else {
                webMainPaint.color = webWhite
            }

            canvas.drawLine(pose.anchorX, pose.anchorY, pose.webEndX, pose.webEndY, webShadowPaint)
            canvas.drawLine(pose.anchorX, pose.anchorY, pose.webEndX, pose.webEndY, webMainPaint)

            if (pose.chargingSparkProgress in 0f..1f) {
                drawChargingEnergy(canvas, pose, unitPx)
            }
        } else {
            // Snapped & recoiled curled upper stub.
            webMainPaint.color = webWhite
            val stubMaxLen = 28f * unitPx
            val stubCurrentLen = stubMaxLen * (1f - 0.55f * pose.webCurlProgress)
            val curlOffset = 9f * unitPx * pose.webCurlProgress

            curledWebPath.reset()
            curledWebPath.moveTo(pose.anchorX, pose.anchorY)
            curledWebPath.cubicTo(
                pose.anchorX - curlOffset * 0.7f,
                pose.anchorY + stubCurrentLen * 0.35f,
                pose.anchorX + curlOffset,
                pose.anchorY + stubCurrentLen * 0.72f,
                pose.anchorX - curlOffset * 0.45f,
                pose.anchorY + stubCurrentLen,
            )
            canvas.drawPath(curledWebPath, webShadowPaint)
            canvas.drawPath(curledWebPath, webMainPaint)
        }
    }

    private fun drawChargingEnergy(canvas: Canvas, pose: SpiderPose, unitPx: Float) {
        // Soft electric highlight running along the web toward the top anchor.
        webAccentPaint.strokeWidth = (pose.webStrokeUnits * 1.45f) * unitPx
        webAccentPaint.alpha = 140
        canvas.drawLine(pose.anchorX, pose.anchorY, pose.webEndX, pose.webEndY, webAccentPaint)

        // Two rising glowing sparks climbing up the web line toward the battery icon.
        for (i in 0..1) {
            val phase = (pose.chargingSparkProgress + i * 0.5f) % 1f
            val t = 1f - phase // 1 -> 0 travels upward from Spider-Man to top anchor.
            val sx = pose.anchorX + (pose.webEndX - pose.anchorX) * t
            val sy = pose.anchorY + (pose.webEndY - pose.anchorY) * t
            val sparkAlpha = (sin(phase * PI).toFloat() * 235f).toInt().coerceIn(0, 255)

            sparkGlowPaint.color = if (i == 0) chargeGreen else chargeBlue
            sparkGlowPaint.alpha = (sparkAlpha * 0.55f).toInt()
            sparkCorePaint.alpha = sparkAlpha

            canvas.drawCircle(sx, sy, 3.6f * unitPx, sparkGlowPaint)
            canvas.drawCircle(sx, sy, 1.5f * unitPx, sparkCorePaint)
        }
    }

    private fun drawLowBatteryWarningDot(canvas: Canvas, pose: SpiderPose, unitPx: Float) {
        val alphaInt = (pose.lowBatteryPulseAlpha.coerceIn(0f, 1f) * 235f).toInt()
        warningDotPaint.alpha = alphaInt
        val pulseY = pose.anchorY + 14f * unitPx
        canvas.drawCircle(pose.anchorX, pulseY, 3.2f * unitPx, warningDotPaint)
    }

    private fun drawCharacter(canvas: Canvas, pose: SpiderPose, unitPx: Float) {
        val alphaFactor = pose.characterAlpha.coerceIn(0f, 1f)
        val saveCount = if (alphaFactor < 0.995f) {
            val pad = 38f * unitPx
            layerBoundsRect.set(
                pose.characterX - pad,
                pose.characterY - pad,
                pose.characterX + pad,
                pose.characterY + pad,
            )
            canvas.saveLayerAlpha(layerBoundsRect, (alphaFactor * 255f).toInt().coerceIn(0, 255))
        } else {
            canvas.save()
        }

        canvas.translate(pose.characterX, pose.characterY)
        canvas.rotate(pose.characterRotationDeg)
        canvas.scale(unitPx, unitPx)

        // Optional snapped lower trailing silk line attached to feet during initial fall.
        if (pose.showTrailingWeb && pose.trailingWebLengthUnits > 0.5f) {
            webShadowPaint.strokeWidth = 2.4f
            webMainPaint.strokeWidth = 1.2f
            webMainPaint.color = webWhite
            canvas.drawLine(0f, 20f, 0f, 20f + pose.trailingWebLengthUnits, webShadowPaint)
            canvas.drawLine(0f, 20f, 0f, 20f + pose.trailingWebLengthUnits, webMainPaint)
        }

        // Draw back/lower limbs before torso.
        drawLeg(canvas, -3.2f, 10.2f, pose.leftHipDeg, pose.leftKneeDeg)
        drawLeg(canvas, 3.2f, 10.2f, pose.rightHipDeg, pose.rightKneeDeg)

        drawTorso(canvas)

        // Draw articulated arms.
        drawArm(canvas, -6.2f, -0.2f, pose.leftShoulderDeg, pose.leftElbowDeg)
        drawArm(canvas, 6.2f, -0.2f, pose.rightShoulderDeg, pose.rightElbowDeg)

        drawHead(canvas)

        canvas.restoreToCount(saveCount)
    }

    private fun drawTorso(canvas: Canvas) {
        // Blue base suit torso.
        canvas.drawPath(torsoPath, blueFillPaint)

        // Red chest V and central vertical suit panel.
        canvas.save()
        canvas.clipPath(torsoPath)
        canvas.drawPath(chestRedPath, redFillPaint)

        // Belt band at bottom of torso.
        beltRect.set(-7.5f, 9.2f, 7.5f, 12.0f)
        canvas.drawRect(beltRect, redShadePaint)

        // Subtle torso web accent lines.
        webPatternPaint.strokeWidth = 0.65f
        canvas.drawLine(0f, -1f, 0f, 9.2f, webPatternPaint)
        canvas.drawLine(-4.5f, 1.8f, 4.5f, 1.8f, webPatternPaint)
        canvas.restore()

        inkStrokePaint.strokeWidth = 1.25f
        canvas.drawPath(torsoPath, inkStrokePaint)

        // Small stylized spider emblem on chest.
        canvas.drawCircle(0f, 4.4f, 1.35f, spiderEmblemPaint)
        canvas.drawCircle(0f, 2.9f, 0.8f, spiderEmblemPaint)
        webPatternPaint.strokeWidth = 0.7f
        canvas.drawLine(-1.1f, 3.8f, -2.5f, 2.6f, webPatternPaint)
        canvas.drawLine(1.1f, 3.8f, 2.5f, 2.6f, webPatternPaint)
        canvas.drawLine(-1.1f, 4.8f, -2.6f, 6.0f, webPatternPaint)
        canvas.drawLine(1.1f, 4.8f, 2.6f, 6.0f, webPatternPaint)
    }

    private fun drawHead(canvas: Canvas) {
        // Base Spider-Red head.
        canvas.drawPath(headPath, redFillPaint)

        // Clipped lower shading + web lines.
        canvas.save()
        canvas.clipPath(headPath)

        // Subtle chin depth arc.
        webArcRect.set(-12f, -4.5f, 12f, 2.5f)
        canvas.drawOval(webArcRect, redShadePaint)

        // Subtle dark web lines across mask.
        webPatternPaint.strokeWidth = 0.65f
        // Radial lines from center brow (0, -11.5).
        val browX = 0f
        val browY = -11.5f
        canvas.drawLine(browX, -22f, browX, 0f, webPatternPaint)
        canvas.drawLine(browX, browY, -11.5f, -19.5f, webPatternPaint)
        canvas.drawLine(browX, browY, 11.5f, -19.5f, webPatternPaint)
        canvas.drawLine(browX, browY, -12.0f, -6.5f, webPatternPaint)
        canvas.drawLine(browX, browY, 12.0f, -6.5f, webPatternPaint)

        // Concentric web rings.
        webArcRect.set(-6.5f, -17.5f, 6.5f, -5.5f)
        canvas.drawOval(webArcRect, webPatternPaint)
        webArcRect.set(-11.0f, -22.0f, 11.0f, -1.0f)
        canvas.drawOval(webArcRect, webPatternPaint)

        canvas.restore()

        // Bold head outline.
        inkStrokePaint.strokeWidth = 1.35f
        canvas.drawPath(headPath, inkStrokePaint)

        // Iconic white almond eyes with bold black outlines.
        eyeOutlinePaint.strokeWidth = 2.0f
        canvas.drawPath(leftEyePath, eyeOutlinePaint)
        canvas.drawPath(leftEyePath, eyeWhitePaint)

        canvas.drawPath(rightEyePath, eyeOutlinePaint)
        canvas.drawPath(rightEyePath, eyeWhitePaint)
    }

    private fun drawArm(
        canvas: Canvas,
        shoulderX: Float,
        shoulderY: Float,
        shoulderDeg: Float,
        elbowDeg: Float,
    ) {
        val upperLen = 5.8f
        val lowerLen = 5.4f

        val sRad = Math.toRadians(shoulderDeg.toDouble())
        val elbowX = shoulderX + (cos(sRad) * upperLen).toFloat()
        val elbowY = shoulderY + (sin(sRad) * upperLen).toFloat()

        val eRad = Math.toRadians(elbowDeg.toDouble())
        val handX = elbowX + (cos(eRad) * lowerLen).toFloat()
        val handY = elbowY + (sin(eRad) * lowerLen).toFloat()

        // Dark ink outlines behind limbs.
        limbOutlinePaint.strokeWidth = 4.9f
        canvas.drawLine(shoulderX, shoulderY, elbowX, elbowY, limbOutlinePaint)
        canvas.drawLine(elbowX, elbowY, handX, handY, limbOutlinePaint)

        // Blue upper arm sleeve + red forearm/glove.
        blueLimbPaint.strokeWidth = 3.2f
        canvas.drawLine(shoulderX, shoulderY, elbowX, elbowY, blueLimbPaint)

        redLimbPaint.strokeWidth = 3.2f
        canvas.drawLine(elbowX, elbowY, handX, handY, redLimbPaint)

        // Rounded red glove fist.
        canvas.drawCircle(handX, handY, 2.3f, spiderEmblemPaint)
        canvas.drawCircle(handX, handY, 1.75f, redFillPaint)
    }

    private fun drawLeg(
        canvas: Canvas,
        hipX: Float,
        hipY: Float,
        hipDeg: Float,
        kneeDeg: Float,
    ) {
        val thighLen = 5.8f
        val shinLen = 5.8f

        val hRad = Math.toRadians(hipDeg.toDouble())
        val kneeX = hipX + (cos(hRad) * thighLen).toFloat()
        val kneeY = hipY + (sin(hRad) * thighLen).toFloat()

        val kRad = Math.toRadians(kneeDeg.toDouble())
        val ankleX = kneeX + (cos(kRad) * shinLen).toFloat()
        val ankleY = kneeY + (sin(kRad) * shinLen).toFloat()

        // Dark ink outlines.
        limbOutlinePaint.strokeWidth = 5.2f
        canvas.drawLine(hipX, hipY, kneeX, kneeY, limbOutlinePaint)
        canvas.drawLine(kneeX, kneeY, ankleX, ankleY, limbOutlinePaint)

        // Blue thigh + red boot shin.
        blueLimbPaint.strokeWidth = 3.5f
        canvas.drawLine(hipX, hipY, kneeX, kneeY, blueLimbPaint)

        redLimbPaint.strokeWidth = 3.5f
        canvas.drawLine(kneeX, kneeY, ankleX, ankleY, redLimbPaint)

        // Rounded red boot foot.
        canvas.drawCircle(ankleX, ankleY, 2.5f, spiderEmblemPaint)
        canvas.drawCircle(ankleX, ankleY, 1.9f, redFillPaint)
    }

    private fun blendColor(startColor: Int, endColor: Int, fraction: Float): Int {
        val inv = 1f - fraction
        val a = (Color.alpha(startColor) * inv + Color.alpha(endColor) * fraction).toInt()
        val r = (Color.red(startColor) * inv + Color.red(endColor) * fraction).toInt()
        val g = (Color.green(startColor) * inv + Color.green(endColor) * fraction).toInt()
        val b = (Color.blue(startColor) * inv + Color.blue(endColor) * fraction).toInt()
        return Color.argb(a, r, g, b)
    }
}
