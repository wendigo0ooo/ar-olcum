package com.wendigo.arolcum.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import com.wendigo.arolcum.R
import com.wendigo.arolcum.ar.MeasureState
import com.wendigo.arolcum.core.Projection
import com.wendigo.arolcum.core.UnitSystem
import com.wendigo.arolcum.core.Units
import kotlin.math.max

/**
 * Kamera görüntüsünün üzerine çizilen katman: nişangâh, ölçüm noktaları, aralarındaki
 * çizgi ve mesafe etiketi. Noktaların ekran konumları, GL iş parçacığının yayımladığı
 * güncel görünüm-projeksiyon matrisiyle her karede yeniden hesaplanır.
 */
class OverlayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    var state: MeasureState? = null
        set(value) {
            field = value
            invalidate()
        }

    var unitSystem: UnitSystem = UnitSystem.METRIC
        set(value) {
            field = value
            invalidate()
        }

    /** Etkinlik duraklatıldığında kare döngüsünü durdurmak için false yapılır. */
    var active: Boolean = true
        set(value) {
            field = value
            if (value) invalidate()
        }

    private val density = resources.displayMetrics.density
    private val scaledDensity = resources.displayMetrics.scaledDensity

    private val crosshairPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.measure_crosshair)
        style = Paint.Style.STROKE
        strokeWidth = dp(1.5f)
    }
    private val pointOuterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.measure_line)
        style = Paint.Style.FILL
    }
    private val pointInnerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.measure_accent)
        style = Paint.Style.FILL
    }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.measure_line)
        style = Paint.Style.STROKE
        strokeWidth = dp(3f)
        strokeCap = Paint.Cap.ROUND
    }
    private val labelBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.measure_label_bg)
        style = Paint.Style.FILL
    }
    private val labelTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.overlay_text)
        textSize = 16f * scaledDensity
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val currentState = state
        if (currentState != null && width > 0 && height > 0) {
            drawCrosshair(canvas)
            drawMeasurement(canvas, currentState)
        }
        if (active && isShown && windowVisibility == VISIBLE) {
            postInvalidateOnAnimation()
        }
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility == VISIBLE) {
            invalidate()
        }
    }

    private fun drawCrosshair(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val radius = dp(12f)
        canvas.drawCircle(cx, cy, radius, crosshairPaint)
        canvas.drawCircle(cx, cy, dp(2f), crosshairPaint)
        canvas.drawLine(cx - radius * 1.6f, cy, cx - radius * 0.7f, cy, crosshairPaint)
        canvas.drawLine(cx + radius * 0.7f, cy, cx + radius * 1.6f, cy, crosshairPaint)
        canvas.drawLine(cx, cy - radius * 1.6f, cx, cy - radius * 0.7f, crosshairPaint)
        canvas.drawLine(cx, cy + radius * 0.7f, cx, cy + radius * 1.6f, crosshairPaint)
    }

    private fun drawMeasurement(canvas: Canvas, currentState: MeasureState) {
        val frame = currentState.frame
        val snapshot = frame.snapshot
        if (snapshot.points.isEmpty()) return

        val viewportWidth = frame.viewportWidth.takeIf { it > 0 } ?: width
        val viewportHeight = frame.viewportHeight.takeIf { it > 0 } ?: height
        val scaleX = width.toFloat() / viewportWidth.toFloat()
        val scaleY = height.toFloat() / viewportHeight.toFloat()

        val projected = ArrayList<PointF>(snapshot.points.size)
        for (point in snapshot.points) {
            val screen = Projection.toScreen(
                point = point,
                viewProjection = frame.viewProjection,
                width = viewportWidth,
                height = viewportHeight
            ) ?: continue
            projected.add(PointF(screen.x * scaleX, screen.y * scaleY))
        }
        if (projected.isEmpty()) return

        if (projected.size >= 2) {
            val first = projected[0]
            val second = projected[1]
            canvas.drawLine(first.x, first.y, second.x, second.y, linePaint)
        }

        for (point in projected) {
            canvas.drawCircle(point.x, point.y, dp(12f), pointOuterPaint)
            canvas.drawCircle(point.x, point.y, dp(8f), pointInnerPaint)
        }

        if (projected.size >= 2) {
            drawLabel(canvas, projected[0], projected[1], snapshot.distanceMeters)
        }
    }

    private fun drawLabel(canvas: Canvas, first: PointF, second: PointF, distance: Double) {
        val text = Units.formatLength(distance, unitSystem)
        val textWidth = labelTextPaint.measureText(text)
        val metrics = labelTextPaint.fontMetrics
        val textHeight = metrics.descent - metrics.ascent
        val paddingX = dp(10f)
        val paddingY = dp(6f)
        val margin = dp(6f)

        val halfWidth = textWidth / 2f + paddingX
        val halfHeight = textHeight / 2f + paddingY
        val minX = halfWidth + margin
        val minY = halfHeight + margin
        val cx = ((first.x + second.x) / 2f).coerceIn(minX, max(minX, width - halfWidth - margin))
        val cy = ((first.y + second.y) / 2f).coerceIn(minY, max(minY, height - halfHeight - margin))

        val rect = RectF(cx - halfWidth, cy - halfHeight, cx + halfWidth, cy + halfHeight)
        canvas.drawRoundRect(rect, dp(12f), dp(12f), labelBgPaint)
        val baseline = rect.centerY() - (metrics.ascent + metrics.descent) / 2f
        canvas.drawText(text, cx, baseline, labelTextPaint)
    }

    private fun dp(value: Float): Float = value * density
}
