package org.routelab.manual.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import kotlin.math.acos
import kotlin.math.roundToInt

object MarkerIcons {
    private const val COLOR_START = 0xFF2E7D32.toInt()
    private const val COLOR_END = 0xFFC62828.toInt()
    private const val COLOR_MIDDLE = 0xFF546E7A.toInt()
    private const val COLOR_CURRENT = 0xFF1E88E5.toInt()
    private const val COLOR_CURRENT_HALO = 0x401E88E5

    private const val PIN_WIDTH_DP = 36f
    private const val PIN_HEIGHT_DP = 48f
    private const val PIN_STROKE_DP = 2f

    // Head centre sits at y = width/2 (radius + stroke); tip at y = height - stroke/2.
    private const val PIN_HEAD_TO_TIP_DP = PIN_HEIGHT_DP - PIN_STROKE_DP / 2f - PIN_WIDTH_DP / 2f

    // Icon cache is main-thread only (not synchronized).
    private var cachedDensity: Float = -1f
    private var startIcon: Drawable? = null
    private var endIcon: Drawable? = null
    private var currentIcon: Drawable? = null
    private val middleIcons = HashMap<Int, Drawable>()

    fun forRole(context: Context, role: WaypointRole): Drawable {
        val density = context.resources.displayMetrics.density
        ensureDensity(density)
        return when (role) {
            WaypointRole.Start ->
                startIcon ?: drawPin(context, density, COLOR_START, "起").also { startIcon = it }
            WaypointRole.End ->
                endIcon ?: drawPin(context, density, COLOR_END, "終").also { endIcon = it }
            is WaypointRole.Middle ->
                middleIcons.getOrPut(role.number) {
                    drawCircleBadge(context, density, role.number.toString())
                }
        }
    }

    /**
     * Value for Marker.setDragOffset (millimetres; osmdroid subtracts it from the touch Y, so
     * negative moves the anchor below the finger). Keeps the pin tip in place when the finger
     * presses on the pin head.
     */
    fun pinDragOffsetMm(context: Context): Float {
        val m = context.resources.displayMetrics
        return -(PIN_HEAD_TO_TIP_DP * m.density) / m.xdpi * 25.4f
    }

    fun currentLocation(context: Context): Drawable {
        val density = context.resources.displayMetrics.density
        ensureDensity(density)
        return currentIcon ?: drawCurrentDot(context, density).also { currentIcon = it }
    }

    private fun ensureDensity(density: Float) {
        if (cachedDensity != density) {
            cachedDensity = density
            startIcon = null
            endIcon = null
            currentIcon = null
            middleIcons.clear()
        }
    }

    private fun drawPin(
        context: Context,
        density: Float,
        fillColor: Int,
        label: String,
    ): Drawable {
        val w = (PIN_WIDTH_DP * density).roundToInt()
        val h = (PIN_HEIGHT_DP * density).roundToInt()
        val stroke = PIN_STROKE_DP * density
        val cx = w / 2f
        val r = w / 2f - stroke
        val cy = r + stroke
        val tipY = h - stroke / 2f

        val d = tipY - cy
        val betaDeg = Math.toDegrees(acos((r / d).toDouble().coerceIn(-1.0, 1.0))).toFloat()
        val startAngle = 90f + betaDeg
        val sweepAngle = 360f - 2f * betaDeg

        val path = Path().apply {
            val oval = RectF(cx - r, cy - r, cx + r, cy + r)
            arcTo(oval, startAngle, sweepAngle, true)
            lineTo(cx, tipY)
            close()
        }

        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setDensity(context.resources.displayMetrics.densityDpi)
        }
        val canvas = Canvas(bitmap)

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = fillColor
        }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.WHITE
            strokeWidth = stroke
            strokeJoin = Paint.Join.ROUND
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 18f * density
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }

        canvas.drawPath(path, fillPaint)
        canvas.drawPath(path, strokePaint)
        val textY = cy - (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText(label, cx, textY, textPaint)

        return BitmapDrawable(context.resources, bitmap)
    }

    private fun drawCircleBadge(
        context: Context,
        density: Float,
        label: String,
    ): Drawable {
        val size = (26f * density).roundToInt()
        val stroke = 2f * density
        val cx = size / 2f
        val cy = size / 2f
        val radius = size / 2f - stroke / 2f - 0.5f

        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).apply {
            setDensity(context.resources.displayMetrics.densityDpi)
        }
        val canvas = Canvas(bitmap)

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = COLOR_MIDDLE
        }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.WHITE
            strokeWidth = stroke
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 13f * density
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }

        canvas.drawCircle(cx, cy, radius, fillPaint)
        canvas.drawCircle(cx, cy, radius, strokePaint)
        val textY = cy - (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText(label, cx, textY, textPaint)

        return BitmapDrawable(context.resources, bitmap)
    }

    private fun drawCurrentDot(
        context: Context,
        density: Float,
    ): Drawable {
        val totalSize = (30f * density).roundToInt()
        val cx = totalSize / 2f
        val cy = totalSize / 2f
        val haloRadius = totalSize / 2f - 0.5f
        val outerDotRadius = 11f * density
        val innerDotRadius = 8f * density

        val bitmap = Bitmap.createBitmap(totalSize, totalSize, Bitmap.Config.ARGB_8888).apply {
            setDensity(context.resources.displayMetrics.densityDpi)
        }
        val canvas = Canvas(bitmap)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }

        paint.color = COLOR_CURRENT_HALO
        canvas.drawCircle(cx, cy, haloRadius, paint)

        paint.color = Color.WHITE
        canvas.drawCircle(cx, cy, outerDotRadius, paint)

        paint.color = COLOR_CURRENT
        canvas.drawCircle(cx, cy, innerDotRadius, paint)

        return BitmapDrawable(context.resources, bitmap)
    }
}
