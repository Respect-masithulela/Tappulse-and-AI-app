package com.example.service

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.view.View
import android.view.animation.DecelerateInterpolator
import com.example.data.SessionPhase
import kotlin.math.min

/**
 * Circular floating bubble rendered directly on Canvas for crisp animations and zero overlay jank.
 */
class FloatingBubbleView(context: Context) : View(context) {

    var sessionPhase: SessionPhase = SessionPhase.IDLE
        set(value) {
            if (field != value) {
                field = value
                if (value != SessionPhase.IDLE) startPulse(value == SessionPhase.RESTING) else stopPulse()
                invalidate()
            }
        }

    var isPanelOpen: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    var subLabel: String = "3–5/s"
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    private var pulseFraction: Float = 0f
    private var pulseAnimator: ValueAnimator? = null

    private val density = context.resources.displayMetrics.density

    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }

    init {
        contentDescription = "TapPulse floating bubble"
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val maxR = min(width, height) / 2f
        val coreR = maxR * 0.72f

        val accentColor = when (sessionPhase) {
            SessionPhase.TAPPING -> Color.parseColor("#FF5C5C")
            SessionPhase.RESTING -> Color.parseColor("#FFB648")
            SessionPhase.IDLE -> Color.parseColor("#2EE6C5")
        }

        // Expanding pulse halo while active or resting
        if (sessionPhase != SessionPhase.IDLE) {
            val haloR = coreR + (maxR - coreR) * pulseFraction
            val haloAlpha = ((1f - pulseFraction) * (if (sessionPhase == SessionPhase.RESTING) 140 else 185)).toInt().coerceIn(0, 255)
            ringPaint.color = Color.argb(haloAlpha, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor))
            ringPaint.strokeWidth = 3f * density
            canvas.drawCircle(cx, cy, haloR, ringPaint)
        }

        // Soft ambient glow
        shadowPaint.shader = RadialGradient(
            cx,
            cy,
            coreR * 1.32f,
            intArrayOf(
                Color.argb(if (sessionPhase != SessionPhase.IDLE) 120 else 95, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)),
                Color.TRANSPARENT,
            ),
            floatArrayOf(0.45f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, coreR * 1.32f, shadowPaint)

        // Deep obsidian circular body
        bodyPaint.color = when (sessionPhase) {
            SessionPhase.TAPPING -> Color.parseColor("#2A1216")
            SessionPhase.RESTING -> Color.parseColor("#261D0E")
            SessionPhase.IDLE -> Color.parseColor("#0F151D")
        }
        canvas.drawCircle(cx, cy, coreR, bodyPaint)

        // Crisp accent border
        ringPaint.color = if (isPanelOpen && sessionPhase == SessionPhase.IDLE) Color.parseColor("#7AF5DF") else accentColor
        ringPaint.strokeWidth = (if (isPanelOpen || sessionPhase != SessionPhase.IDLE) 3f else 2.4f) * density
        canvas.drawCircle(cx, cy, coreR - ringPaint.strokeWidth / 2f, ringPaint)

        when (sessionPhase) {
            SessionPhase.TAPPING -> {
                val halfSq = coreR * 0.25f
                dotPaint.color = Color.parseColor("#FF5C5C")
                canvas.drawRoundRect(
                    cx - halfSq,
                    cy - halfSq - 3f * density,
                    cx + halfSq,
                    cy + halfSq - 3f * density,
                    3f * density,
                    3f * density,
                    dotPaint,
                )
                textPaint.textSize = 7.6f * density
                textPaint.color = Color.parseColor("#FFD1D1")
                canvas.drawText(subLabel, cx, cy + coreR * 0.63f, textPaint)
            }
            SessionPhase.RESTING -> {
                textPaint.textSize = 7.5f * density
                textPaint.color = Color.parseColor("#FFB648")
                canvas.drawText("REST", cx, cy - 2f * density, textPaint)
                textPaint.textSize = 8.2f * density
                textPaint.color = Color.WHITE
                canvas.drawText(subLabel, cx, cy + 10f * density, textPaint)
            }
            SessionPhase.IDLE -> {
                val innerR = coreR * 0.42f
                iconPaint.color = accentColor
                iconPaint.strokeWidth = 2f * density
                canvas.drawCircle(cx, cy, innerR, iconPaint)

                val tickInner = innerR * 0.65f
                val tickOuter = innerR * 1.32f
                canvas.drawLine(cx - tickOuter, cy, cx - tickInner, cy, iconPaint)
                canvas.drawLine(cx + tickInner, cy, cx + tickOuter, cy, iconPaint)
                canvas.drawLine(cx, cy - tickOuter, cx, cy - tickInner, iconPaint)
                canvas.drawLine(cx, cy + tickInner, cx, cy + tickOuter, iconPaint)

                dotPaint.color = Color.WHITE
                canvas.drawCircle(cx, cy, 3.6f * density, dotPaint)
            }
        }
    }

    private fun startPulse(slow: Boolean) {
        pulseAnimator?.cancel()
        pulseAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = if (slow) 1600L else 820L
            repeatCount = ValueAnimator.INFINITE
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                pulseFraction = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    private fun stopPulse() {
        pulseAnimator?.cancel()
        pulseAnimator = null
        pulseFraction = 0f
    }

    override fun onDetachedFromWindow() {
        stopPulse()
        super.onDetachedFromWindow()
    }
}

/**
 * Numbered, color-coded target reticle shown in draggable aiming mode or passive tap-ripple mode.
 */
class TargetCrosshairView(context: Context) : View(context) {

    var spotNumber: Int = 1
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    var accentColor: Int = Color.parseColor("#2EE6C5")
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    var isPickingMode: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    private var rippleFraction: Float = 1f
    private var rippleAnimator: ValueAnimator? = null
    private val density = context.resources.displayMetrics.density

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#0B0F14")
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }

    fun triggerTapRipple() {
        post {
            rippleAnimator?.cancel()
            rippleAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 260L
                interpolator = DecelerateInterpolator()
                addUpdateListener {
                    rippleFraction = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val maxR = min(width, height) / 2f

        val rColor = Color.red(accentColor)
        val gColor = Color.green(accentColor)
        val bColor = Color.blue(accentColor)

        // Expanding ripple on dispatched tap
        if (!isPickingMode && rippleFraction < 1f) {
            val r = maxR * (0.30f + 0.68f * rippleFraction)
            val alpha = ((1f - rippleFraction) * 210).toInt().coerceIn(0, 255)
            strokePaint.color = Color.argb(alpha, rColor, gColor, bColor)
            strokePaint.strokeWidth = 2.6f * density
            canvas.drawCircle(cx, cy, r, strokePaint)
        }

        val ringR = if (isPickingMode) maxR * 0.62f else maxR * 0.46f

        fillPaint.color = Color.argb(if (isPickingMode) 65 else 42, rColor, gColor, bColor)
        canvas.drawCircle(cx, cy, ringR, fillPaint)

        strokePaint.color = accentColor
        strokePaint.strokeWidth = (if (isPickingMode) 2.6f else 2f) * density
        canvas.drawCircle(cx, cy, ringR, strokePaint)

        val tickStart = ringR * 0.68f
        val tickEnd = ringR * 1.24f
        canvas.drawLine(cx - tickEnd, cy, cx - tickStart, cy, strokePaint)
        canvas.drawLine(cx + tickStart, cy, cx + tickEnd, cy, strokePaint)
        canvas.drawLine(cx, cy - tickEnd, cx, cy - tickStart, strokePaint)
        canvas.drawLine(cx, cy + tickStart, cx, cy + tickEnd, strokePaint)

        // Crisp numbered center dot
        val badgeR = (if (isPickingMode) 11.5f else 9f) * density
        fillPaint.color = accentColor
        canvas.drawCircle(cx, cy, badgeR, fillPaint)

        val isDoubleDigit = spotNumber >= 10
        textPaint.textSize = when {
            isPickingMode && isDoubleDigit -> 10.2f * density
            isPickingMode -> 12f * density
            isDoubleDigit -> 8.2f * density
            else -> 10f * density
        }
        val baseline = cy - (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText("$spotNumber", cx, baseline, textPaint)
    }

    override fun onDetachedFromWindow() {
        rippleAnimator?.cancel()
        rippleAnimator = null
        super.onDetachedFromWindow()
    }
}
