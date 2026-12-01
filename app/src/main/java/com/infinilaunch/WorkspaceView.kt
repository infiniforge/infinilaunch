package com.infinilaunch

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.Rect
import android.graphics.drawable.ColorDrawable
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.PixelCopy
import android.view.View
import android.view.Window
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.PopupWindow
import kotlin.math.roundToInt
import kotlin.math.sin

/** Displays the shared workspace and measures all placements in the configured grid. */
internal class WorkspaceView(context: Context) : FrameLayout(context) {
    private val widgets = linkedMapOf<WorkspaceItem, View>()
    private var layout = WorkspaceLayout()
    private var editing = false
    var isLayoutLocked: Boolean = false
        private set
    private var desktopMove: DesktopMove? = null
    var dockHitTest: ((Float, Float) -> Boolean)? = null
    private var guideExclusionViews: () -> List<View> = { emptyList() }
    var onDesktopDragPointer: ((Float, Float, Boolean) -> Unit)? = null
    private var acceptingDrop = false
    private var pinchZooming = false
    private var dropCell: WorkspacePlacement? = null
    private val dropGridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x77FFFFFF
        style = Paint.Style.STROKE
        strokeWidth = resources.displayMetrics.density
    }
    private val dropHalfGridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x667E9AA2
        style = Paint.Style.STROKE
        strokeWidth = resources.displayMetrics.density
        pathEffect = DashPathEffect(
            floatArrayOf(3f * resources.displayMetrics.density, 4f * resources.displayMetrics.density),
            0f,
        )
    }
    private val dropCellPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x3058C4ED }
    private val dropCellStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF58C4ED.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 2f * resources.displayMetrics.density
    }
    private val breathingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    data class DesktopMoveDrop(val point: PointF, val placement: WorkspacePlacement?)

    private data class DesktopMove(
        val source: View,
        val alpha: Float,
        val startX: Float,
        val startY: Float,
        val screenX: Int,
        val screenY: Int,
        val isLink: Boolean,
        val startPlacement: WorkspacePlacement?,
        var columnFromRight: Boolean,
        var rowFromBottom: Boolean,
        var landingCell: WorkspacePlacement?,
        val overlay: DesktopMoveOverlay,
        val popup: PopupWindow?,
        var lastRawX: Float,
        var lastRawY: Float,
    )

    fun setGuideExclusionViews(views: () -> List<View>) {
        guideExclusionViews = views
        invalidate()
    }

    private fun guideExclusionRects(): List<Rect> {
        val origin = IntArray(2)
        getLocationOnScreen(origin)
        return guideExclusionViews().mapNotNull { view ->
            if (!view.isShown || view.width <= 0 || view.height <= 0) return@mapNotNull null
            val visible = Rect()
            if (!view.getGlobalVisibleRect(visible)) return@mapNotNull null
            visible.offset(-origin[0], -origin[1])
            if (!visible.intersect(0, 0, width, height)) null else visible
        }
    }

    private fun clipGuideExclusions(canvas: Canvas) {
        guideExclusionRects().forEach(canvas::clipOutRect)
    }

    fun setWorkspace(value: WorkspaceLayout) {
        if (value != layout) cancelDesktopMove()
        layout = value
        syncChildOrder()
        updateVisibility()
        requestLayout()
    }

    fun setEditing(value: Boolean) {
        if (value) cancelDesktopMove()
        editing = value
        updateVisibility()
    }

    fun setLayoutLocked(value: Boolean) {
        if (isLayoutLocked == value) return
        isLayoutLocked = value
        if (value) cancelDesktopMove()
    }

    fun putWidget(item: WorkspaceItem, view: View) {
        val old = widgets.put(item, view)
        if (old !== view) {
            old?.let(::removeView)
            addView(view, LayoutParams(0, 0, Gravity.TOP or Gravity.LEFT))
        }
        syncChildOrder()
        updateVisibility()
    }

    fun removeWidget(item: WorkspaceItem) {
        widgets.remove(item)?.let(::removeView)
    }

    private fun syncChildOrder() {
        val widgetViews = widgets.values.toSet()
        val overlays = (0 until childCount).map(::getChildAt).filterNot { it in widgetViews }
        for (item in layout.itemsBackToFront()) {
            widgets[item]?.takeIf { it.parent === this }?.let(::bringChildToFront)
        }
        overlays.forEach { overlay ->
            if (overlay.parent === this) bringChildToFront(overlay)
        }
    }

    private fun updateVisibility() {
        val placed = layout.placements()
        for ((item, view) in widgets) {
            val visibility = when {
                item !in placed -> GONE
                editing -> INVISIBLE
                else -> VISIBLE
            }
            if (view.visibility != visibility) view.visibility = visibility
        }
    }

    fun armDesktopMove(
        source: View,
        rawX: Float,
        rawY: Float,
        isLink: Boolean,
        filename: String,
        preview: () -> View,
    ): Boolean {
        if (isLayoutLocked || editing || desktopMove != null || !source.isShown || width <= 0 || height <= 0) return false
        val location = IntArray(2)
        getLocationOnScreen(location)
        val geometry = WorkspaceGeometry(layout.grid, width, height)
        val overlay = DesktopMoveOverlay(context, geometry, source, preview, guideExclusionRects())
        val popup = PopupWindow(overlay, width, maxOf(height, rootView.height), false).apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            isTouchable = false
            isAttachedInDecor = false
            setIsLaidOutInScreen(true)
            isClippingEnabled = false
            inputMethodMode = PopupWindow.INPUT_METHOD_NOT_NEEDED
            animationStyle = 0
        }
        val displayed = try {
            popup.showAtLocation(this, Gravity.TOP or Gravity.LEFT, location[0], location[1])
            popup
        } catch (_: WindowManager.BadTokenException) {
            popup.dismiss()
            addView(overlay, LayoutParams(-1, -1))
            null
        }
        val startPlacement = layout.launchers[filename]
        desktopMove = DesktopMove(source, source.alpha, rawX, rawY, location[0], location[1], isLink,
            startPlacement, startPlacement?.column?.let { it < 0.0 } ?: false,
            startPlacement?.row?.let { it < 0.0 } ?: false, null, overlay, displayed, rawX, rawY)
        return true
    }

    fun updateDesktopMove(source: View, rawX: Float, rawY: Float) {
        val move = desktopMove?.takeIf { it.source === source } ?: return
        move.lastRawX = rawX
        move.lastRawY = rawY
        val overDock = dockHitTest?.invoke(rawX, rawY) == true
        val target = updateLandingCell(move, rawX, rawY)
        move.overlay.move(rawX - move.startX, rawY - move.startY,
            asLink = !move.isLink && overDock, landingCell = target)
        onDesktopDragPointer?.invoke(rawX, rawY, true)
        source.alpha = 0f
    }

    fun finishDesktopMove(source: View, rawX: Float, rawY: Float): DesktopMoveDrop? {
        val move = desktopMove?.takeIf { it.source === source } ?: return null
        val point = PointF(rawX - move.screenX, rawY - move.screenY)
        val target = updateLandingCell(move, rawX, rawY)
        cancelDesktopMove(source)
        return DesktopMoveDrop(point, target)
    }

    private fun updateLandingCell(move: DesktopMove, rawX: Float, rawY: Float): WorkspacePlacement? {
        val cell = cellAt(rawX - move.screenX, rawY - move.screenY) ?: run {
            move.landingCell = null
            return null
        }
        val resolved = cell.resolved(layout.grid)
        val atLeft = resolved.column <= 0.0001
        val atRight = resolved.column + resolved.width >= layout.grid.columns - 0.0001
        val atTop = resolved.row <= 0.0001
        val atBottom = resolved.row + resolved.height >= layout.grid.rows - 0.0001
        if (atLeft && !atRight) move.columnFromRight = false
        else if (atRight && !atLeft) move.columnFromRight = true
        if (atTop && !atBottom) move.rowFromBottom = false
        else if (atBottom && !atTop) move.rowFromBottom = true
        return cell.withAnchorModes(layout.grid, move.columnFromRight, move.rowFromBottom)
            .also { move.landingCell = it }
    }

    fun cancelDesktopMove(source: View? = null) {
        val move = desktopMove ?: return
        if (source != null && source !== move.source) return
        desktopMove = null
        move.source.alpha = move.alpha
        onDesktopDragPointer?.invoke(move.lastRawX, move.lastRawY, false)
        if (move.popup != null) move.popup.dismiss() else removeView(move.overlay)
    }

    fun showDropGrid(visible: Boolean, cell: WorkspacePlacement? = null) {
        if (acceptingDrop == visible && dropCell == cell) return
        acceptingDrop = visible
        dropCell = cell
        invalidate()
    }

    fun setPinchZooming(value: Boolean) {
        if (pinchZooming == value) return
        pinchZooming = value
        invalidate()
    }

    override fun onDrawForeground(canvas: Canvas) {
        super.onDrawForeground(canvas)
        if (!acceptingDrop && !pinchZooming) return
        val save = canvas.save()
        clipGuideExclusions(canvas)
        val geometry = WorkspaceGeometry(layout.grid, width, height)
        canvas.drawPath(geometry.gridLines(), dropGridPaint)
        canvas.drawPath(geometry.halfGridLines(), dropHalfGridPaint)
        if (acceptingDrop && !isLayoutLocked) {
            dropCell?.let { cell ->
                val bounds = geometry.bounds(cell, 0, 0)
                canvas.drawRect(bounds, dropCellPaint)
                dropCellStrokePaint.alpha = breathingAlpha()
                canvas.drawRect(bounds, dropCellStrokePaint)
                drawBreathingEdges(canvas, cell)
            }
        }
        canvas.restoreToCount(save)
    }

    private fun drawBreathingEdges(canvas: Canvas, cell: WorkspacePlacement) {
        val thickness = 3f * resources.displayMetrics.density
        breathingPaint.color = Color.argb(breathingAlpha(), 88, 196, 237)
        val x = if (cell.column < 0.0) width - thickness else 0f
        val y = if (cell.row < 0.0) height - thickness else 0f
        canvas.drawRect(x, 0f, x + thickness, height.toFloat(), breathingPaint)
        canvas.drawRect(0f, y, width.toFloat(), y + thickness, breathingPaint)
        postInvalidateOnAnimation()
    }

    private fun breathingAlpha(): Int {
        val phase = (SystemClock.uptimeMillis() % 1_100L) / 1_100.0
        return (80 + 170 * (0.5 + 0.5 * sin(phase * 2.0 * Math.PI))).toInt().coerceIn(80, 250)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        cancelDesktopMove()
    }

    override fun onDetachedFromWindow() {
        cancelDesktopMove()
        super.onDetachedFromWindow()
    }

    fun capturePreviews(
        window: Window,
        skip: WorkspaceItem?,
        onPreview: (WorkspaceItem, Bitmap) -> Unit,
        onComplete: () -> Unit,
    ) {
        var pending = 1
        fun complete() {
            if (--pending == 0) onComplete()
        }
        for ((item, view) in widgets) {
            if (item == skip || !view.isShown || view.width <= 0 || view.height <= 0) continue
            val ratio = minOf(1f, 768f / maxOf(view.width, view.height))
            val width = (view.width * ratio).roundToInt().coerceAtLeast(1)
            val height = (view.height * ratio).roundToInt().coerceAtLeast(1)
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val drawn = runCatching {
                view.draw(Canvas(bitmap).apply {
                    scale(width.toFloat() / view.width, height.toFloat() / view.height)
                })
            }.isSuccess
            if (drawn) {
                onPreview(item, bitmap)
                continue
            }
            // Some widget images can only be drawn by Android's hardware renderer.
            val location = IntArray(2)
            view.getLocationInWindow(location)
            val source = Rect(location[0], location[1], location[0] + view.width, location[1] + view.height)
            pending++
            try {
                PixelCopy.request(window, source, bitmap, { result ->
                    if (result == PixelCopy.SUCCESS) onPreview(item, bitmap) else bitmap.recycle()
                    complete()
                }, Handler(Looper.getMainLooper()))
            } catch (_: IllegalArgumentException) {
                bitmap.recycle()
                complete()
            }
        }
        complete()
    }

    /** Picks a one-cell launcher placement at the half-cell grid level under the pointer. */
    fun cellAt(
        x: Float,
        y: Float,
        preferredAnchor: WorkspacePlacement? = null,
    ): WorkspacePlacement? {
        if (width <= 0 || height <= 0 || x < 0f || x >= width || y < 0f || y >= height) return null
        val geometry = WorkspaceGeometry(layout.grid, width, height)
        val columnHalf = (x / (geometry.columnStride / 2f)).toInt()
            .coerceIn(0, layout.grid.columns * 2 - 2)
        val rowHalf = (y / (geometry.rowStride / 2f)).toInt()
            .coerceIn(0, layout.grid.rows * 2 - 2)
        val cell = WorkspacePlacement.fromHalfUnits(columnHalf.toDouble(), rowHalf.toDouble(), 1.0, 1.0)
        return cell.withAnchorModes(
            layout.grid,
            columnFromRight = preferredAnchor?.column?.let { it < 0.0 } ?: false,
            rowFromBottom = preferredAnchor?.row?.let { it < 0.0 } ?: false,
        )
    }

    fun canPlace(cell: WorkspacePlacement, @Suppress("UNUSED_PARAMETER") replace: WorkspaceItem? = null): Boolean =
        cell.fits(layout.grid)

    fun findSpace(minWidth: Int, minHeight: Int, minSpan: Int = 1): WorkspacePlacement? {
        if (width == 0 || height == 0) return null
        val grid = layout.grid
        val geometry = WorkspaceGeometry(grid, width, height)
        val placements = layout.placements()
        var overlappingFallback: WorkspacePlacement? = null
        fun select(candidate: WorkspacePlacement): WorkspacePlacement? {
            val rect = geometry.bounds(candidate, 0, 0)
            if (rect.width() < minWidth || rect.height() < minHeight) return null
            if (placements.none { (item, existing) -> candidate.overlaps(existing, grid) }) return candidate
            if (overlappingFallback == null) overlappingFallback = candidate
            return null
        }
        val minRows = minOf(minSpan, grid.rows)
        if (minSpan >= 2) {
            val preferred = WorkspacePlacement(grid.columns - 3, grid.rows - minRows, 3, minRows)
            select(preferred)?.let { return it }
        }
        for (rows in minRows..grid.rows) {
            for (cols in minSpan..grid.columns) {
                for (row in 0..grid.rows - rows) {
                    for (column in 0..grid.columns - cols) {
                        val candidate = WorkspacePlacement(column, row, cols, rows)
                        select(candidate)?.let { return it }
                    }
                }
            }
        }
        return overlappingFallback
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val height = MeasureSpec.getSize(heightMeasureSpec)
        val geometry = WorkspaceGeometry(layout.grid, width, height)
        for ((item, position) in layout.placements()) {
            val view = widgets[item] ?: continue
            val insets = layout.insetsFor(item)
            val density = resources.displayMetrics.density
            val rect = geometry.bounds(
                position,
                (insets.horizontalDp * density).roundToInt(),
                (insets.verticalDp * density).roundToInt(),
            )
            val params = view.layoutParams as LayoutParams
            params.width = rect.width().coerceAtLeast(0)
            params.height = rect.height().coerceAtLeast(0)
            params.leftMargin = rect.left
            params.topMargin = rect.top
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }
}

/** Maps the grid to the entire workspace and shares its edges with the editor. */
internal class WorkspaceGeometry(
    private val grid: WorkspaceGrid,
    val width: Int,
    val height: Int,
) {
    val columnStride = width.toFloat() / grid.columns
    // Scale both horizontal and vertical slot strides to fill the usable area.
    private val verticalScale = if (columnStride > 0f) {
        height.toFloat() / (columnStride * grid.rows)
    } else 1f
    val rowStride = columnStride * verticalScale

    fun x(column: Int) = width * column / grid.columns
    fun y(row: Int) = when (row) {
        0 -> 0
        grid.rows -> height
        else -> (row * rowStride).roundToInt()
    }

    private fun xHalf(unit: Int) = when (unit) {
        0 -> 0
        grid.columns * 2 -> width
        else -> (width * unit.toFloat() / (grid.columns * 2)).roundToInt()
    }

    private fun yHalf(unit: Int) = when (unit) {
        0 -> 0
        grid.rows * 2 -> height
        else -> (height * unit.toFloat() / (grid.rows * 2)).roundToInt()
    }

    fun halfGridLines(): Path = Path().apply {
        for (unit in 1 until grid.columns * 2 step 2) {
            val px = xHalf(unit).toFloat()
            moveTo(px, 0f)
            lineTo(px, height.toFloat())
        }
        for (unit in 1 until grid.rows * 2 step 2) {
            val py = yHalf(unit).toFloat()
            moveTo(0f, py)
            lineTo(width.toFloat(), py)
        }
    }

    fun gridLines(): Path = Path().apply {
        addRect(0f, 0f, width.toFloat(), height.toFloat(), Path.Direction.CW)
        for (column in 1 until grid.columns) {
            val px = x(column).toFloat()
            moveTo(px, 0f)
            lineTo(px, height.toFloat())
        }
        for (row in 1 until grid.rows) {
            val py = y(row).toFloat()
            moveTo(0f, py)
            lineTo(width.toFloat(), py)
        }
    }

    fun bounds(cell: WorkspacePlacement, horizontalInset: Int, verticalInset: Int): Rect {
        val resolved = cell.fitToGrid(grid).resolved(grid)
        val left = (resolved.column * columnStride.toDouble()).roundToInt()
        val right = ((resolved.column + resolved.width) * columnStride.toDouble()).roundToInt()
        val top = (resolved.row * rowStride.toDouble()).roundToInt()
        val bottom = ((resolved.row + resolved.height) * rowStride.toDouble()).roundToInt()
        val maxHorizontalInset = ((right - left - 1).coerceAtLeast(0)) / 2
        val maxVerticalInset = ((bottom - top - 1).coerceAtLeast(0)) / 2
        val insetX = if (horizontalInset > 0) minOf(horizontalInset, maxHorizontalInset) else horizontalInset
        val insetY = if (verticalInset > 0) minOf(verticalInset, maxVerticalInset) else verticalInset
        return Rect(left + insetX, top + insetY, right - insetX, bottom - insetY)
    }
}
