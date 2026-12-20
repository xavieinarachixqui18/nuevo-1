package com.example.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.util.TypedValue
import android.view.View
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

data class PieSlice(
    val label: String,
    val value: Int,
    val percentage: Int,
    val color: Int,
)

class PieChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    private var slices: List<PieSlice> = emptyList()
    private val pieRect = RectF()

    private val density = resources.displayMetrics.density
    private val preferredSizePx = (188f * density).toInt()
    private val dividerStrokeWidthPx = 2f * density
    private val outerRingWidthPx = 1.5f * density

    private val sliceFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.WHITE
        strokeWidth = dividerStrokeWidthPx
        strokeJoin = Paint.Join.ROUND
    }

    private val outerRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.argb(40, 69, 10, 10)
        strokeWidth = outerRingWidthPx
    }

    private val emptyTrackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#E4E7EC")
    }

    private val labelTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        textSize = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_SP,
            11.5f,
            resources.displayMetrics,
        )
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        setShadowLayer(2f * density, 0f, 1f * density, Color.argb(140, 17, 24, 39))
    }

    fun setSlices(newSlices: List<PieSlice>) {
        slices = newSlices.filter { it.value > 0 }
        contentDescription = if (slices.isEmpty()) {
            ""
        } else {
            slices.joinToString(", ") { "${it.label}: ${it.percentage}%" }
        }
        invalidate()
    }

    fun getSlices(): List<PieSlice> = slices

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val measuredWidth = resolveSize(preferredSizePx + paddingLeft + paddingRight, widthMeasureSpec)
        val measuredHeight = resolveSize(preferredSizePx + paddingTop + paddingBottom, heightMeasureSpec)
        setMeasuredDimension(measuredWidth, measuredHeight)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val availW = (width - paddingLeft - paddingRight).toFloat()
        val availH = (height - paddingTop - paddingBottom).toFloat()
        val radius = (min(availW, availH) / 2f) - dividerStrokeWidthPx
        if (radius <= 0f) return

        val cx = paddingLeft + availW / 2f
        val cy = paddingTop + availH / 2f
        pieRect.set(cx - radius, cy - radius, cx + radius, cy + radius)

        val total = slices.sumOf { it.value }
        if (total <= 0) {
            canvas.drawCircle(cx, cy, radius, emptyTrackPaint)
            return
        }

        val textOffsetY = (labelTextPaint.descent() + labelTextPaint.ascent()) / 2f

        if (slices.size == 1) {
            val single = slices[0]
            sliceFillPaint.color = single.color
            canvas.drawCircle(cx, cy, radius, sliceFillPaint)
            canvas.drawCircle(cx, cy, radius, outerRingPaint)
            canvas.drawText("${single.percentage}%", cx, cy - textOffsetY, labelTextPaint)
            return
        }

        var startAngle = -90f
        slices.forEachIndexed { index, slice ->
            val sweepAngle = if (index == slices.lastIndex) {
                (270f - startAngle).coerceAtLeast(0f)
            } else {
                (slice.value.toFloat() / total.toFloat()) * 360f
            }

            if (sweepAngle > 0f) {
                sliceFillPaint.color = slice.color
                canvas.drawArc(pieRect, startAngle, sweepAngle, true, sliceFillPaint)
                canvas.drawArc(pieRect, startAngle, sweepAngle, true, dividerPaint)

                if (sweepAngle >= 28f) {
                    val midAngleRad = Math.toRadians((startAngle + sweepAngle / 2f).toDouble())
                    val labelRadius = radius * 0.62f
                    val lx = cx + cos(midAngleRad).toFloat() * labelRadius
                    val ly = cy + sin(midAngleRad).toFloat() * labelRadius - textOffsetY
                    canvas.drawText("${slice.percentage}%", lx, ly, labelTextPaint)
                }
            }

            startAngle += sweepAngle
        }

        canvas.drawCircle(cx, cy, radius, outerRingPaint)
    }
}
