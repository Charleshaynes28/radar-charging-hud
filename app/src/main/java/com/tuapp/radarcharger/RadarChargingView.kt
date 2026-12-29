package com.tuapp.radarcharger

import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View
import java.util.Calendar
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToInt

class RadarChargingView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {

    var telemetry: BatteryTelemetry = BatteryTelemetry(
        percentage = 0,
        voltageV = 0f,
        wattsW = 0f,
        chargingMode = "DETECTANDO...",
        timeRemainingText = "--:--",
        isCharging = false
    )

    var showRadar: Boolean = true
    var showPercent: Boolean = true
    var showMode: Boolean = true
    var showTime: Boolean = true
    var showVoltage: Boolean = true
    var showWatts: Boolean = true

    private val bgPaint = Paint().apply { color = Color.BLACK }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#00FF66")
        style = Paint.Style.STROKE
        strokeWidth = 2.5f
    }
    private val dimLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#3300FF66")
        style = Paint.Style.STROKE
        strokeWidth = 1.8f
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#00FF66")
        textAlign = Paint.Align.CENTER
        typeface = Typeface.MONOSPACE
    }
    private val hudLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#9900FF66")
        textAlign = Paint.Align.CENTER
        typeface = Typeface.MONOSPACE
    }
    private val hudValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#00FF66")
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()

        canvas.drawRect(0f, 0f, w, h, bgPaint)

        val radarDiameter = min(w * 0.90f, h * 0.56f)
        val cx = w / 2f
        val cy = h * 0.35f
        val rOuter = radarDiameter / 2f

        if (showRadar) {
            val rHoursInner = rOuter * 0.66f
            val rMinInner = rOuter * 0.40f
            val rSecInner = rOuter * 0.14f

            canvas.drawCircle(cx, cy, rOuter, linePaint)
            canvas.drawCircle(cx, cy, rHoursInner, linePaint)
            canvas.drawCircle(cx, cy, rMinInner, linePaint)
            canvas.drawCircle(cx, cy, rSecInner, linePaint)

            canvas.drawLine(cx - rOuter, cy, cx - rSecInner, cy, dimLinePaint)
            canvas.drawLine(cx + rSecInner, cy, cx + rOuter, cy, dimLinePaint)
            canvas.drawLine(cx, cy - rOuter, cx, cy - rSecInner, dimLinePaint)
            canvas.drawLine(cx, cy + rSecInner, cx, cy + rOuter, dimLinePaint)

            textPaint.textSize = rOuter * 0.095f
            val hourR = (rOuter + rHoursInner) / 2f
            canvas.drawText("12", cx, cy - hourR + textPaint.textSize * 0.35f, textPaint)
            canvas.drawText("6", cx, cy + hourR + textPaint.textSize * 0.35f, textPaint)
            canvas.drawText("3", cx + hourR, cy + textPaint.textSize * 0.35f, textPaint)
            canvas.drawText("9", cx - hourR, cy + textPaint.textSize * 0.35f, textPaint)

            textPaint.textSize = rOuter * 0.075f
            val minR = (rHoursInner + rMinInner) / 2f
            canvas.drawText("60", cx, cy - minR + textPaint.textSize * 0.35f, textPaint)
            canvas.drawText("30", cx, cy + minR + textPaint.textSize * 0.35f, textPaint)
            canvas.drawText("15", cx + minR, cy + textPaint.textSize * 0.35f, textPaint)
            canvas.drawText("45", cx - minR, cy + textPaint.textSize * 0.35f, textPaint)

            val cal = Calendar.getInstance()
            val ms = cal.get(Calendar.MILLISECOND)
            val sec = cal.get(Calendar.SECOND) + ms / 1000f
            val min = cal.get(Calendar.MINUTE) + sec / 60f
            val hr = (cal.get(Calendar.HOUR) % 12) + min / 60f

            val angleHr = hr * 30f
            val angleMin = min * 6f
            val angleSec = sec * 6f

            drawTrail(canvas, cx, cy, rHoursInner, rOuter, angleHr, 72f)
            drawPlane(canvas, cx, cy, hourR, angleHr, rOuter * 0.085f, 0)

            drawTrail(canvas, cx, cy, rMinInner, rHoursInner, angleMin, 62f)
            drawPlane(canvas, cx, cy, minR, angleMin, rOuter * 0.075f, 1)

            drawTrail(canvas, cx, cy, rSecInner, rMinInner, angleSec, 54f)
            drawPlane(canvas, cx, cy, (rMinInner + rSecInner) / 2f, angleSec, rOuter * 0.068f, 2)
        }

        val hudTop = if (showRadar) cy + rOuter + h * 0.07f else h * 0.18f
        drawHud(canvas, w, hudTop)

        postInvalidateOnAnimation()
    }

    private fun drawTrail(
        canvas: Canvas, cx: Float, cy: Float,
        rInner: Float, rOuter: Float,
        headAngleDeg: Float, sweepDeg: Float
    ) {
        val midR = (rInner + rOuter) / 2f
        val strokeW = (rOuter - rInner) * 0.94f
        val rect = RectF(cx - midR, cy - midR, cx + midR, cy + midR)
        val steps = 22
        val stepSweep = sweepDeg / steps

        val trailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = strokeW
        }

        for (i in 0 until steps) {
            val fraction = 1f - (i.toFloat() / steps)
            val alpha = (fraction * fraction * 120f).toInt().coerceIn(0, 255)
            trailPaint.color = Color.argb(alpha, 0, 255, 102)
            val startAngle = (headAngleDeg - 90f) - (i + 1) * stepSweep
            canvas.drawArc(rect, startAngle, stepSweep + 0.6f, false, trailPaint)
        }
    }

    private fun drawPlane(
        canvas: Canvas, cx: Float, cy: Float,
        orbitR: Float, angleDeg: Float, size: Float, type: Int
    ) {
        canvas.save()
        canvas.translate(cx, cy)
        canvas.rotate(angleDeg)
        canvas.translate(0f, -orbitR)
        canvas.rotate(90f)

        val p = Path()
        when (type) {
            0 -> {
                p.moveTo(0f, -size * 1.1f)
                p.lineTo(size * 0.22f, -size * 0.2f)
                p.lineTo(size * 1.05f, size * 0.25f)
                p.lineTo(size * 0.95f, size * 0.45f)
                p.lineTo(size * 0.2f, size * 0.2f)
                p.lineTo(size * 0.16f, size * 0.75f)
                p.lineTo(size * 0.48f, size * 1.0f)
                p.lineTo(0f, size * 0.88f)
                p.lineTo(-size * 0.48f, size * 1.0f)
                p.lineTo(-size * 0.16f, size * 0.75f)
                p.lineTo(-size * 0.2f, size * 0.2f)
                p.lineTo(-size * 0.95f, size * 0.45f)
                p.lineTo(-size * 1.05f, size * 0.25f)
                p.lineTo(-size * 0.22f, -size * 0.2f)
                p.close()
            }
            1 -> {
                p.moveTo(0f, -size * 1.15f)
                p.lineTo(size * 0.2f, -size * 0.3f)
                p.lineTo(size * 0.85f, size * 0.5f)
                p.lineTo(size * 0.28f, size * 0.65f)
                p.lineTo(size * 0.22f, size * 1.0f)
                p.lineTo(0f, size * 0.82f)
                p.lineTo(-size * 0.22f, size * 1.0f)
                p.lineTo(-size * 0.28f, size * 0.65f)
                p.lineTo(-size * 0.85f, size * 0.5f)
                p.lineTo(-size * 0.2f, -size * 0.3f)
                p.close()
            }
            else -> {
                p.moveTo(0f, -size * 0.9f)
                p.lineTo(size * 1.2f, size * 0.35f)
                p.lineTo(size * 0.55f, size * 0.6f)
                p.lineTo(0f, size * 0.25f)
                p.lineTo(-size * 0.55f, size * 0.6f)
                p.lineTo(-size * 1.2f, size * 0.35f)
                p.close()
            }
        }

        val planePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#00FF66")
            style = Paint.Style.FILL
        }
        canvas.drawPath(p, planePaint)
        canvas.restore()
    }

    private fun drawHud(canvas: Canvas, w: Float, top: Float) {
        val cx = w / 2f
        val t = telemetry
        var cursorY = top

        if (showPercent) {
            hudValuePaint.textSize = w * 0.14f
            canvas.drawText("${t.percentage}%", cx, cursorY + w * 0.10f, hudValuePaint)

            val barW = w * 0.74f
            val barH = w * 0.032f
            val barLeft = cx - barW / 2f
            val barTop = cursorY + w * 0.15f
            val segments = 20
            val segW = (barW / segments) * 0.78f
            val filledSegs = (t.percentage / 100f * segments).roundToInt()

            val segPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            for (i in 0 until segments) {
                val sx = barLeft + i * (barW / segments)
                segPaint.color = if (i < filledSegs) Color.parseColor("#00FF66") else Color.parseColor("#2400FF66")
                canvas.drawRect(sx, barTop, sx + segW, barTop + barH, segPaint)
            }
            cursorY = barTop + barH + w * 0.04f
        }

        if (showMode) {
            hudLabelPaint.textSize = w * 0.036f
            canvas.drawText("MODO: ${t.chargingMode}", cx, cursorY + w * 0.05f, hudLabelPaint)
            cursorY += w * 0.11f
        }

        val metrics = buildList {
            if (showTime) add("RESTANTE" to t.timeRemainingText)
            if (showVoltage) add("VOLTAJE" to String.format(Locale.US, "%.2f V", t.voltageV))
            if (showWatts) add("VATIOS" to String.format(Locale.US, "%.1f W", t.wattsW))
        }

        if (metrics.isNotEmpty()) {
            val rowY = cursorY + w * 0.05f
            val count = metrics.size
            hudLabelPaint.textSize = w * 0.030f
            hudValuePaint.textSize = w * 0.052f

            metrics.forEachIndexed { idx, (label, value) ->
                val colX = w * ((idx + 0.5f) / count)
                canvas.drawText(label, colX, rowY, hudLabelPaint)
                canvas.drawText(value, colX, rowY + w * 0.068f, hudValuePaint)
            }
        }
    }
}
