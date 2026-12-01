package com.infinilaunch

import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import kotlin.math.sin

/** Passes touch to the source tile while drawing above embedded folder surfaces. */
internal class DesktopMoveOverlay(
    context: Context,
    private val geometry: WorkspaceGeometry,
    private val source: View,
    private val previewFactory: () -> View,
    private val guideExclusions: List<Rect>,
) : FrameLayout(context) {
    private val lines = geometry.gridLines()
    private val halfLines = geometry.halfGridLines()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x88ECF8FF.toInt()
        strokeWidth = resources.displayMetrics.density
        style = Paint.Style.STROKE
    }
    private val halfGridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x667E9AA2
        style = Paint.Style.STROKE
        strokeWidth = resources.displayMetrics.density
        pathEffect = DashPathEffect(
            floatArrayOf(3f * resources.displayMetrics.density, 4f * resources.displayMetrics.density),
            0f,
        )
    }
    private val landingFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x3058C4ED
        style = Paint.Style.FILL
    }
    private val landingStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF58C4ED.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 2f * resources.displayMetrics.density
    }
    private val breathingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        textAlign = Paint.Align.CENTER
        textSize = 9f * resources.displayMetrics.scaledDensity
        typeface = android.graphics.Typeface.DEFAULT_BOLD
    }
    private var preview: View? = null
    private var landingCell: WorkspacePlacement? = null
    private var showLinkBadge = false

    init {
        setWillNotDraw(false)
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }

    fun move(dx: Float, dy: Float, asLink: Boolean, landingCell: WorkspacePlacement?) {
        val tile = preview ?: previewFactory().also {
            addView(it, LayoutParams(source.width, source.height, Gravity.TOP or Gravity.LEFT))
            preview = it
        }
        tile.translationX = source.left + dx
        tile.translationY = source.top + dy
        showLinkBadge = asLink
        this.landingCell = landingCell
        invalidate()
    }

    private fun drawBreathingEdges(canvas: Canvas, cell: WorkspacePlacement) {
        val thickness = 3f * resources.displayMetrics.density
        breathingPaint.color = android.graphics.Color.argb(breathingAlpha(), 88, 196, 237)
        val x = if (cell.column < 0.0) geometry.width - thickness else 0f
        val y = if (cell.row < 0.0) geometry.height - thickness else 0f
        canvas.drawRect(x, 0f, x + thickness, geometry.height.toFloat(), breathingPaint)
        canvas.drawRect(0f, y, geometry.width.toFloat(), y + thickness, breathingPaint)
        postInvalidateOnAnimation()
    }

    private fun breathingAlpha(): Int {
        val phase = (SystemClock.uptimeMillis() % 1_100L) / 1_100.0
        return (80 + 170 * (0.5 + 0.5 * sin(phase * 2.0 * Math.PI))).toInt().coerceIn(80, 250)
    }

    override fun onDrawForeground(canvas: Canvas) {
        super.onDrawForeground(canvas)
        val guideSave = canvas.save()
        guideExclusions.forEach(canvas::clipOutRect)
        canvas.drawPath(lines, paint)
        canvas.drawPath(halfLines, halfGridPaint)
        landingCell?.let { cell ->
            val bounds = geometry.bounds(cell, 0, 0)
            canvas.drawRect(bounds, landingFillPaint)
            landingStrokePaint.alpha = breathingAlpha()
            canvas.drawRect(bounds, landingStrokePaint)
            drawBreathingEdges(canvas, cell)
        }
        canvas.restoreToCount(guideSave)
        val tile = preview?.takeIf { showLinkBadge } ?: return
        val density = resources.displayMetrics.density
        val width = 38f * density
        val height = 17f * density
        val right = tile.translationX + tile.width - 2f * density
        val bottom = tile.translationY + tile.height - 2f * density
        val badge = RectF(right - width, bottom - height, right, bottom)
        badgePaint.color = 0xFF287D75.toInt()
        canvas.drawRoundRect(badge, 8f * density, 8f * density, badgePaint)
        canvas.drawText("LINK", badge.centerX(), badge.centerY() - (badgeTextPaint.ascent() + badgeTextPaint.descent()) / 2f,
            badgeTextPaint)
    }
}
