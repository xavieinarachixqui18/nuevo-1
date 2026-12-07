package com.example.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import com.example.R
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Vista ligera y acelerada por hardware para simular caída de copos de nieve
 * sin asignaciones de memoria durante el dibujado.
 */
class SnowfallOverlayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    private class Snowflake(
        var x: Float,
        var y: Float,
        var radius: Float,
        var speedY: Float,
        var swayAmplitude: Float,
        var swaySpeed: Float,
        var phase: Float,
        var alpha: Int,
        var isStar: Boolean,
    )

    private var snowColor: Int = Color.WHITE
    private var flakeCount: Int = 20
    private var flakes: Array<Snowflake> = emptyArray()

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val starPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private var lastFrameMs: Long = 0L
    private var elapsedSec: Float = 0f
    private var isHostActive: Boolean = true

    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 1000L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            val now = SystemClock.uptimeMillis()
            val dt = if (lastFrameMs == 0L) {
                0.016f
            } else {
                ((now - lastFrameMs).coerceIn(1L, 34L)) / 1000f
            }
            lastFrameMs = now
            stepSimulation(dt)
            invalidate()
        }
    }

    init {
        isClickable = false
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO

        if (attrs != null) {
            val ta = context.obtainStyledAttributes(attrs, R.styleable.SnowfallOverlayView)
            snowColor = ta.getColor(R.styleable.SnowfallOverlayView_snowColor, Color.WHITE)
            flakeCount = ta.getInt(R.styleable.SnowfallOverlayView_flakeCount, 20).coerceIn(6, 36)
            ta.recycle()
        }

        fillPaint.color = snowColor
        starPaint.color = snowColor
    }

    fun startAnimation() {
        isHostActive = true
        syncAnimationState()
    }

    fun pauseAnimation() {
        isHostActive = false
        syncAnimationState()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) {
            flakes = emptyArray()
            return
        }
        val density = resources.displayMetrics.density
        val random = Random(w * 31 + h)
        flakes = Array(flakeCount) { index ->
            val radiusDp = 1.6f + random.nextFloat() * 2.6f
            Snowflake(
                x = random.nextFloat() * w,
                y = random.nextFloat() * h,
                radius = radiusDp * density,
                speedY = (16f + random.nextFloat() * 22f) * density,
                swayAmplitude = (4f + random.nextFloat() * 7f) * density,
                swaySpeed = 0.8f + random.nextFloat() * 1.1f,
                phase = random.nextFloat() * 6.283f,
                alpha = 120 + random.nextInt(115),
                isStar = index % 4 == 0 && radiusDp > 2.8f,
            )
        }
        syncAnimationState()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        syncAnimationState()
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        lastFrameMs = 0L
        super.onDetachedFromWindow()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        syncAnimationState()
    }

    private fun syncAnimationState() {
        val shouldRun = isAttachedToWindow &&
            visibility == VISIBLE &&
            isHostActive &&
            flakes.isNotEmpty() &&
            ValueAnimator.areAnimatorsEnabled()

        if (shouldRun) {
            if (!animator.isStarted) {
                lastFrameMs = SystemClock.uptimeMillis()
                animator.start()
            } else if (animator.isPaused) {
                lastFrameMs = SystemClock.uptimeMillis()
                animator.resume()
            }
        } else {
            if (animator.isRunning) {
                animator.pause()
            }
        }
    }

    private fun stepSimulation(dt: Float) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f || flakes.isEmpty()) return

        elapsedSec += dt
        for (flake in flakes) {
            flake.y += flake.speedY * dt
            if (flake.y - flake.radius > h) {
                flake.y = -flake.radius * 2f
                flake.x = ((flake.x + w * 0.37f) % w)
            }
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (flakes.isEmpty()) return

        val w = width.toFloat()
        for (flake in flakes) {
            val drawX = (flake.x + sin(elapsedSec * flake.swaySpeed + flake.phase) * flake.swayAmplitude)
                .coerceIn(-flake.radius, w + flake.radius)
            val drawY = flake.y

            if (flake.isStar) {
                starPaint.alpha = flake.alpha
                starPaint.strokeWidth = flake.radius * 0.42f
                val r = flake.radius * 1.45f
                val diagX = r * cos(0.7854f)
                val diagY = r * sin(0.7854f)
                canvas.drawLine(drawX, drawY - r, drawX, drawY + r, starPaint)
                canvas.drawLine(drawX - diagX, drawY - diagY, drawX + diagX, drawY + diagY, starPaint)
                canvas.drawLine(drawX - diagX, drawY + diagY, drawX + diagX, drawY - diagY, starPaint)
            } else {
                fillPaint.alpha = flake.alpha
                canvas.drawCircle(drawX, drawY, flake.radius, fillPaint)
            }
        }
    }
}
