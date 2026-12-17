package com.example.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import com.example.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Dibuja el caballo POTROTIPOS usando una malla 2D (drawBitmapMesh) para que
 * mueva su cabeza suavemente de vez en cuando y sus crines y cola ondulen
 * como dulce seda tocada por el viento, manteniendo fijo el texto POTROTIPOS.
 */
class AnimatedPotrotiposHorseView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    private val sourceBitmap: Bitmap? = runCatching {
        BitmapFactory.decodeResource(resources, R.drawable.img_potrotipos_horse_1796584651399)
    }.getOrNull()

    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val breezePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private val verts = FloatArray((MESH_COLS + 1) * (MESH_ROWS + 1) * 2)
    private var lastFrameMs: Long = 0L
    private var elapsedSec: Float = 0f
    private var reactionTimerSec: Float = -1f
    private var isHostActive: Boolean = true

    private var drawLeft = 0f
    private var drawTop = 0f
    private var drawWidth = 0f
    private var drawHeight = 0f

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
            elapsedSec += dt
            if (reactionTimerSec >= 0f) {
                reactionTimerSec += dt
                if (reactionTimerSec > REACTION_DURATION_SEC) {
                    reactionTimerSec = -1f
                }
            }
            updateMeshVertices()
            invalidate()
        }
    }

    init {
        isClickable = true
        isFocusable = true
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
    }

    fun triggerNeighAndShake() {
        reactionTimerSec = 0f
        updateMeshVertices()
        invalidate()
        syncAnimationState()
    }

    fun startAnimation() {
        isHostActive = true
        syncAnimationState()
    }

    fun pauseAnimation() {
        isHostActive = false
        syncAnimationState()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val bmp = sourceBitmap
        if (bmp == null || bmp.height <= 0 || bmp.width <= 0) {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
            return
        }
        val heightMode = MeasureSpec.getMode(heightMeasureSpec)
        val heightSize = MeasureSpec.getSize(heightMeasureSpec)
        val widthMode = MeasureSpec.getMode(widthMeasureSpec)
        val widthSize = MeasureSpec.getSize(widthMeasureSpec)

        val desiredHeight = when (heightMode) {
            MeasureSpec.EXACTLY -> heightSize
            MeasureSpec.AT_MOST -> min(heightSize, (76f * resources.displayMetrics.density).toInt())
            else -> (76f * resources.displayMetrics.density).toInt()
        }
        val aspect = bmp.width.toFloat() / bmp.height.toFloat()
        val proportionalWidth = (desiredHeight * aspect).toInt().coerceAtLeast(1)
        val desiredWidth = when (widthMode) {
            MeasureSpec.EXACTLY -> widthSize
            MeasureSpec.AT_MOST -> min(widthSize, proportionalWidth)
            else -> proportionalWidth
        }
        setMeasuredDimension(desiredWidth, desiredHeight)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val bmp = sourceBitmap ?: return
        if (w <= 0 || h <= 0) return

        val scale = min(w.toFloat() / bmp.width.toFloat(), h.toFloat() / bmp.height.toFloat())
        drawWidth = bmp.width * scale
        drawHeight = bmp.height * scale
        drawLeft = (w - drawWidth) * 0.5f
        drawTop = (h - drawHeight) * 0.5f

        updateMeshVertices()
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
            drawWidth > 0f &&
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

    private fun updateMeshVertices() {
        if (drawWidth <= 0f || drawHeight <= 0f) return
        val reactionEnv = if (reactionTimerSec >= 0f) evaluateReactionEnvelope(reactionTimerSec) else 0f
        val (shakeNormX, shakeNormY) = if (reactionTimerSec >= 0f) {
            evaluateReactionShakeOffset(reactionTimerSec)
        } else {
            0f to 0f
        }
        val reactionHeadAngle = if (reactionTimerSec >= 0f) evaluateReactionHeadAngleRad(reactionTimerSec) else 0f
        val reactionLegAngle = if (reactionTimerSec >= 0f) evaluateReactionLegAngleRad(reactionTimerSec) else 0f

        val headAngle = evaluateHeadAngleRad(elapsedSec) + reactionHeadAngle
        val frontLook = (evaluateFrontLookFactor(elapsedSec) + reactionEnv * 0.45f).coerceIn(0f, 1f)
        val upperLegAngle = evaluateFrontLegAngleRad(elapsedSec, isUpperLeg = true) + reactionLegAngle
        val lowerLegAngle = evaluateFrontLegAngleRad(elapsedSec, isUpperLeg = false) + reactionLegAngle * 0.85f
        val gust = (0.72f + 0.28f * sin(elapsedSec * 0.9f)) * (1f + 1.55f * reactionEnv)

        val headPivotX = drawLeft + 0.365f * drawWidth
        val headPivotY = drawTop + 0.305f * drawHeight
        val frontCenterX = drawLeft + 0.348f * drawWidth
        val cosH = cos(headAngle)
        val sinH = sin(headAngle)

        val legPivotX = drawLeft + 0.365f * drawWidth
        val legPivotY = drawTop + 0.425f * drawHeight
        val cosUpperL = cos(upperLegAngle)
        val sinUpperL = sin(upperLegAngle)
        val cosLowerL = cos(lowerLegAngle)
        val sinLowerL = sin(lowerLegAngle)

        var idx = 0
        for (row in 0..MESH_ROWS) {
            val v = row.toFloat() / MESH_ROWS.toFloat()
            val baseY = drawTop + v * drawHeight
            for (col in 0..MESH_COLS) {
                val u = col.toFloat() / MESH_COLS.toFloat()
                val baseX = drawLeft + u * drawWidth

                var x = baseX
                var y = baseY

                // 0. Sacudida completa del cuerpo al tocarlo (sin mover texto POTROTIPOS)
                if (reactionEnv > 0.001f) {
                    val bW = bodyWeight(u, v)
                    if (bW > 0.001f) {
                        x += shakeNormX * drawWidth * bW
                        y += shakeNormY * drawHeight * bW
                    }
                }

                // 1. Cabeza: mira al frente cada 10s + movimiento de relincho/asentimiento
                val headW = headWeight(u, v)
                if (headW > 0.001f) {
                    if (frontLook > 0.001f) {
                        val dxToFront = (frontCenterX - x) * 0.34f * frontLook
                        val verticalSquash = (0.18f - v) * drawHeight * 0.055f * frontLook
                        val muzzleDrop = ((0.35f - u).coerceAtLeast(0f) / 0.13f) * drawHeight * 0.022f * frontLook
                        x += dxToFront * headW
                        y += (muzzleDrop - verticalSquash) * headW
                    }
                    if (headAngle != 0f) {
                        val rx = x - headPivotX
                        val ry = y - headPivotY
                        val rotX = headPivotX + rx * cosH - ry * sinH
                        val rotY = headPivotY + rx * sinH + ry * cosH
                        x += (rotX - x) * headW
                        y += (rotY - y) * headW
                    }
                }

                // 2. Patas delanteras moviéndose como relinchando (sin tocar texto POTROTIPOS)
                val legW = frontLegWeight(u, v)
                if (legW > 0.001f) {
                    val upperBlend = 1f - smoothStep((v - 0.44f) / 0.10f)
                    val cosL = cosUpperL * upperBlend + cosLowerL * (1f - upperBlend)
                    val sinL = sinUpperL * upperBlend + sinLowerL * (1f - upperBlend)
                    val rx = x - legPivotX
                    val ry = y - legPivotY
                    val rotX = legPivotX + rx * cosL - ry * sinL
                    val rotY = legPivotY + rx * sinL + ry * cosL
                    x += (rotX - x) * legW
                    y += (rotY - y) * legW
                }

                // 3. Cabellera / crines ondeando como dulce seda al viento
                val maneW = maneWeight(u, v)
                if (maneW > 0.001f) {
                    val wave1 = sin(u * 14f - elapsedSec * 3.0f + v * 5.2f)
                    val wave2 = sin(u * 23f - elapsedSec * 4.7f - v * 4.0f)
                    val swayX = cos(u * 12f - elapsedSec * 2.8f + v * 4.0f)
                    val whip = if (reactionTimerSec >= 0f) sin(reactionTimerSec * 36f + u * 18f) * reactionEnv else 0f
                    x += maneW * (gust * drawWidth * 0.0085f * swayX + drawWidth * 0.015f * whip)
                    y += maneW * (gust * (drawHeight * 0.023f * wave1 + drawHeight * 0.010f * wave2) + drawHeight * 0.020f * whip)
                }

                // 4. Cola ondeando suavemente como seda
                val tailW = tailWeight(u, v)
                if (tailW > 0.001f) {
                    val wave1 = sin(u * 13f - elapsedSec * 2.7f + v * 6.0f)
                    val wave2 = sin(u * 21f - elapsedSec * 4.4f - v * 3.5f)
                    val swayX = sin(v * 10f - elapsedSec * 2.5f)
                    val whip = if (reactionTimerSec >= 0f) cos(reactionTimerSec * 34f + v * 16f) * reactionEnv else 0f
                    x += tailW * (gust * drawWidth * 0.010f * swayX + drawWidth * 0.018f * whip)
                    y += tailW * (gust * (drawHeight * 0.026f * wave1 + drawHeight * 0.011f * wave2) + drawHeight * 0.022f * whip)
                }

                verts[idx++] = x
                verts[idx++] = y
            }
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val bmp = sourceBitmap ?: return
        if (drawWidth <= 0f || drawHeight <= 0f) return

        canvas.drawBitmapMesh(
            bmp,
            MESH_COLS,
            MESH_ROWS,
            verts,
            0,
            null,
            0,
            bitmapPaint,
        )

        // Sutiles hilos de brisa sedosa acompañando las crines y la cola
        val density = resources.displayMetrics.density
        breezePaint.strokeWidth = 1.1f * density
        val breezeAlpha = ((18f + 14f * (0.5f + 0.5f * sin(elapsedSec * 1.4f))).toInt()).coerceIn(10, 36)
        breezePaint.color = Color.argb(breezeAlpha, 147, 197, 253)

        val maneShift = (elapsedSec * 0.14f) % 1f
        val startX = drawLeft + (0.40f + maneShift * 0.18f) * drawWidth
        val startY = drawTop + (0.19f + 0.02f * sin(elapsedSec * 2.6f)) * drawHeight
        val endX = startX + 0.11f * drawWidth
        val endY = startY - 0.015f * drawHeight + 0.015f * drawHeight * cos(elapsedSec * 3.1f)
        canvas.drawLine(startX, startY, endX, endY, breezePaint)
    }

    companion object {
        private const val MESH_COLS = 28
        private const val MESH_ROWS = 20
        const val REACTION_DURATION_SEC = 1.25f

        fun evaluateReactionEnvelope(tSec: Float): Float {
            if (tSec < 0f || tSec >= REACTION_DURATION_SEC) return 0f
            val p = (tSec / REACTION_DURATION_SEC).coerceIn(0f, 1f)
            val attack = smoothStep(p / 0.12f)
            val decay = 1f - smoothStep((p - 0.18f) / 0.82f)
            return (attack * decay).coerceIn(0f, 1f)
        }

        fun evaluateReactionShakeOffset(tSec: Float): Pair<Float, Float> {
            val env = evaluateReactionEnvelope(tSec)
            if (env <= 0f) return 0f to 0f
            val shakeX = 0.022f * env * sin(2.0 * PI * 11.5 * tSec).toFloat()
            val rearUp = -0.026f * env
            val bounceY = 0.016f * env * cos(2.0 * PI * 14.0 * tSec).toFloat()
            return shakeX to (rearUp + bounceY)
        }

        fun evaluateReactionHeadAngleRad(tSec: Float): Float {
            val env = evaluateReactionEnvelope(tSec)
            if (env <= 0f) return 0f
            val tossUp = -0.19f * env
            val headShake = 0.11f * env * sin(2.0 * PI * 10.5 * tSec).toFloat()
            return tossUp + headShake
        }

        fun evaluateReactionLegAngleRad(tSec: Float): Float {
            val env = evaluateReactionEnvelope(tSec)
            if (env <= 0f) return 0f
            return 0.24f * env * (0.55f + 0.45f * sin(2.0 * PI * 6.5 * tSec).toFloat())
        }

        fun evaluateHeadAngleRad(tSec: Float): Float {
            val cycle = ((tSec % 5.2f) + 5.2f) % 5.2f
            if (cycle > 1.85f) return 0f
            val p = (cycle / 1.85f).coerceIn(0f, 1f)
            val env = sin(PI * p).toFloat()
            val gesture = sin(PI * 2.0 * p).toFloat()
            return 0.072f * env * (0.55f + 0.45f * gesture)
        }

        /**
         * Cada 10 segundos gira la cabeza suavemente hacia el frente (como mirando al usuario)
         * durante ~2.6 segundos y vuelve a su perfil original.
         */
        fun evaluateFrontLookFactor(tSec: Float): Float {
            val cycle = ((tSec % 10.0f) + 10.0f) % 10.0f
            if (cycle > 2.6f) return 0f
            return when {
                cycle < 0.7f -> smoothStep(cycle / 0.7f)
                cycle < 1.85f -> 1f
                else -> 1f - smoothStep((cycle - 1.85f) / 0.75f)
            }
        }

        /**
         * Movimiento de patas delanteras como relinchando: doble pataleo enérgico en el aire
         * con ligero desfase entre la pata delantera elevada y la flexionada.
         */
        fun evaluateFrontLegAngleRad(tSec: Float, isUpperLeg: Boolean): Float {
            val cycle = ((tSec % 3.4f) + 3.4f) % 3.4f
            if (cycle > 2.1f) {
                // Suave respiración en reposo
                val idlePhase = if (isUpperLeg) tSec * 2.1f else tSec * 2.1f + 0.9f
                return 0.022f * sin(idlePhase)
            }
            val p = (cycle / 2.1f).coerceIn(0f, 1f)
            val env = sin(PI * p).toFloat()
            val phaseShift = if (isUpperLeg) 0.0 else 0.75
            val kick = sin(PI * 4.0 * p - phaseShift).toFloat()
            val lift = if (isUpperLeg) 0.145f else 0.115f
            return lift * env * (0.45f + 0.55f * kick)
        }

        fun bodyWeight(u: Float, v: Float): Float {
            if (u < 0.08f || u > 0.93f || v < 0.03f || v > 0.70f) return 0f
            val leftFade = smoothStep((u - 0.08f) / 0.05f)
            val rightFade = 1f - smoothStep((u - 0.88f) / 0.05f)
            val topFade = smoothStep((v - 0.03f) / 0.04f)
            val bottomFade = 1f - smoothStep((v - 0.63f) / 0.07f)
            return leftFade * rightFade * topFade * bottomFade
        }

        fun headWeight(u: Float, v: Float): Float {
            if (u < 0.22f || u > 0.41f || v < 0.04f || v > 0.34f) return 0f
            val leftFade = smoothStep((u - 0.22f) / 0.05f)
            val rightFade = 1f - smoothStep((u - 0.34f) / 0.07f)
            val topFade = smoothStep((v - 0.04f) / 0.05f)
            val bottomFade = 1f - smoothStep((v - 0.27f) / 0.07f)
            return leftFade * rightFade * topFade * bottomFade
        }

        fun frontLegWeight(u: Float, v: Float): Float {
            if (u < 0.12f || u > 0.385f || v < 0.35f || v > 0.665f) return 0f
            val leftFade = smoothStep((u - 0.12f) / 0.05f)
            val shoulderFade = 1f - smoothStep((u - 0.315f) / 0.07f)
            val topFade = smoothStep((v - 0.35f) / 0.05f)
            val bottomFade = 1f - smoothStep((v - 0.605f) / 0.06f)
            return leftFade * shoulderFade * topFade * bottomFade
        }

        fun maneWeight(u: Float, v: Float): Float {
            if (u < 0.34f || u > 0.65f || v < 0.04f || v > 0.40f) return 0f
            val rootAnchor = smoothStep((u - 0.34f) / 0.14f)
            val tipFade = 1f - smoothStep((u - 0.59f) / 0.06f)
            val topFade = smoothStep((v - 0.04f) / 0.05f)
            val bottomFade = 1f - smoothStep((v - 0.33f) / 0.07f)
            return rootAnchor * tipFade * topFade * bottomFade
        }

        fun tailWeight(u: Float, v: Float): Float {
            if (u < 0.665f || u > 0.92f || v < 0.34f || v > 0.72f) return 0f
            val rootAnchor = smoothStep((u - 0.665f) / 0.09f)
            val tipFade = 1f - smoothStep((u - 0.87f) / 0.05f)
            val topFade = smoothStep((v - 0.34f) / 0.06f)
            val bottomFade = 1f - smoothStep((v - 0.65f) / 0.07f)
            return rootAnchor * tipFade * topFade * bottomFade
        }

        private fun smoothStep(t: Float): Float {
            val c = t.coerceIn(0f, 1f)
            return c * c * (3f - 2f * c)
        }
    }
}
