package com.infinilaunch

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.DashPathEffect
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

/** Edits every workspace placement as one draft, with transient overlap allowed. */
internal class WorkspaceEditor(
    context: Context,
    private val original: WorkspaceLayout,
    initialItem: WorkspaceItem,
    initialTitle: String,
) : View(context) {
    private val appContext = context
    val originalItem = initialItem
    var item: WorkspaceItem? = initialItem
        private set
    private val positions = original.placements().toMutableMap()
    private val layerOrder = original.itemsBackToFront().toMutableList()
    private val margins = original.placements().keys.associateWith(original::insetsFor).toMutableMap()
    private val labels = mutableMapOf(initialItem to initialTitle)
    private val previews = mutableMapOf<WorkspaceItem, Bitmap>()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private lateinit var gridLines: Path
    private lateinit var halfGridLines: Path
    private val halfGridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x667E9AA2
        style = Paint.Style.STROKE
        strokeWidth = dp(1f)
        pathEffect = DashPathEffect(floatArrayOf(dp(3f), dp(4f)), 0f)
    }
    private val landingFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x3058C4ED
        style = Paint.Style.FILL
    }
    private val landingStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF58C4ED.toInt()
        style = Paint.Style.STROKE
        strokeWidth = dp(2f)
        pathEffect = DashPathEffect(floatArrayOf(dp(7f), dp(4f)), 0f)
    }
    private val edgeGuidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val handleRadius = dp(6f)
    private val hitRadius = dp(23f)
    private var drag: Drag? = null
    private lateinit var geometry: WorkspaceGeometry
    var onDraftChanged: (() -> Unit)? = null
    val placement: WorkspacePlacement? get() = item?.let(positions::get)
    val selectedInsets: WorkspaceInsets get() = item?.let { margins[it] ?: WorkspaceInsets() } ?: WorkspaceInsets()
    val selectedLabel: String get() = item?.let(::labelFor) ?: appContext.getString(R.string.no_desktop_items)
    val selectedIndex: Int get() = item?.let { positions.keys.indexOf(it) + 1 } ?: 0
    val itemCount: Int get() = positions.size
    val canRaiseSelected: Boolean get() = item?.let { layerOrder.indexOf(it) in 0 until layerOrder.lastIndex } ?: false
    val canLowerSelected: Boolean get() = item?.let { layerOrder.indexOf(it) > 0 } ?: false
    val wasProgramsRemoved: Boolean get() = originalItem == WorkspaceItem.Programs &&
        WorkspaceItem.Programs !in positions

    private data class Drag(
        val item: WorkspaceItem,
        val start: WorkspacePlacement,
        val x: Float,
        val y: Float,
        val horizontalEdge: Int,
        val verticalEdge: Int,
        val startLayerOrder: List<WorkspaceItem>,
        var columnFromRight: Boolean,
        var rowFromBottom: Boolean,
    )

    init {
        contentDescription = context.getString(R.string.desktop_reorganization_hint)
        isClickable = true
    }

    fun setLabels(value: Map<WorkspaceItem, String>) {
        labels.putAll(value)
        invalidate()
    }

    fun setPreview(item: WorkspaceItem, image: Bitmap) {
        previews[item] = image
        invalidate()
    }

    fun draftLayout(): WorkspaceLayout {
        val placed = positions.entries.fold(original) { current, (key, value) ->
            current.withPlacement(key, value)
        }
        val reduced = (original.placements().keys - positions.keys).fold(placed) { current, removed ->
            current.withPlacement(removed, null)
        }
        val layered = reduced.withLayerOrder(layerOrder)
        return margins.entries.filter { it.key in positions }.fold(layered) { current, (key, value) ->
            current.withInsets(key, value)
        }
    }

    fun setSelectedInsets(horizontalDp: Int, verticalDp: Int) {
        val selected = item?.takeIf(positions::containsKey) ?: return
        margins[selected] = WorkspaceInsets(horizontalDp, verticalDp)
        notifyDraftChanged()
    }

    fun selectPrevious() = selectBy(-1)
    fun selectNext() = selectBy(1)

    private fun selectBy(step: Int) {
        val keys = positions.keys.toList()
        if (keys.isEmpty()) {
            item = null
        } else {
            val index = item?.let(keys::indexOf)?.takeIf { it >= 0 } ?: 0
            item = keys[(index + step + keys.size) % keys.size]
        }
        drag = null
        notifyDraftChanged()
    }

    fun raiseSelected() = shiftSelectedLayer(1)

    fun lowerSelected() = shiftSelectedLayer(-1)

    private fun shiftSelectedLayer(direction: Int) {
        val selected = item ?: return
        val current = layerOrder.indexOf(selected)
        val target = current + direction
        if (current !in layerOrder.indices || target !in layerOrder.indices) return
        layerOrder.removeAt(current)
        layerOrder.add(target, selected)
        notifyDraftChanged()
    }

    fun removeSelected(): WorkspaceItem? {
        val selected = item ?: return null
        positions.remove(selected)
        margins.remove(selected)
        layerOrder.remove(selected)
        val next = positions.keys.firstOrNull()
        item = next
        drag = null
        notifyDraftChanged()
        return selected
    }

    override fun onDetachedFromWindow() {
        previews.clear()
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        geometry = WorkspaceGeometry(original.grid, w, h)
        gridLines = geometry.gridLines()
        halfGridLines = geometry.halfGridLines()
        drag = null
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(0x470A1821)
        paint.color = 0x88ECF8FF.toInt()
        paint.strokeWidth = dp(1f)
        paint.style = Paint.Style.STROKE
        canvas.drawPath(gridLines, paint)

        val active = item
        for (key in layerOrder) {
            val position = positions[key] ?: continue
            drawItem(canvas, key, position)
        }
        // Keep the half-cell snap guides visible over opaque widget previews.
        canvas.drawPath(halfGridLines, halfGridPaint)
        if (active != null) {
            positions[active]?.let { position ->
                drag?.takeIf { it.item == active }?.let { drawLandingPreview(canvas, position, it) }
                drawSelectionOverlay(canvas, position)
            }
        } else {
            paint.style = Paint.Style.FILL
            paint.color = Color.WHITE
            paint.textAlign = Paint.Align.CENTER
            paint.textSize = dp(16f)
            canvas.drawText(selectedLabel, width / 2f, height / 2f, paint)
        }
    }

    private fun drawItem(canvas: Canvas, key: WorkspaceItem, position: WorkspacePlacement) {
        val bounds = rect(position, key)
        val hasPreview = drawPreview(canvas, key, bounds)
        paint.style = Paint.Style.FILL
        paint.color = 0x248CDDD7
        canvas.drawRoundRect(bounds, dp(7f), dp(7f), paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = dp(1.5f)
        paint.color = 0xA6DDE5E7.toInt()
        canvas.drawRoundRect(bounds, dp(7f), dp(7f), paint)
        paint.style = Paint.Style.FILL

        if (!hasPreview) {
            paint.color = Color.WHITE
            paint.textAlign = Paint.Align.CENTER
            paint.textSize = dp(12f)
            canvas.save()
            canvas.clipRect(bounds)
            canvas.drawText(labelFor(key), bounds.centerX(), bounds.centerY() - (paint.ascent() + paint.descent()) / 2f, paint)
            canvas.restore()
        }
    }

    private fun drawLandingPreview(canvas: Canvas, position: WorkspacePlacement, state: Drag) {
        val bounds = rect(position, state.item)
        canvas.drawRoundRect(bounds, dp(6f), dp(6f), landingFillPaint)
        landingStrokePaint.alpha = breathingAlpha()
        canvas.drawRoundRect(bounds, dp(6f), dp(6f), landingStrokePaint)

        val thickness = dp(3f)
        edgeGuidePaint.color = Color.argb(breathingAlpha(), 88, 196, 237)
        val left = if (state.columnFromRight) width - thickness else 0f
        val top = if (state.rowFromBottom) height - thickness else 0f
        canvas.drawRect(left, 0f, left + thickness, height.toFloat(), edgeGuidePaint)
        canvas.drawRect(0f, top, width.toFloat(), top + thickness, edgeGuidePaint)
        postInvalidateOnAnimation()
    }

    private fun breathingAlpha(): Int {
        val phase = (SystemClock.uptimeMillis() % 1_100L) / 1_100.0
        return (80 + 170 * (0.5 + 0.5 * sin(phase * 2.0 * Math.PI))).toInt().coerceIn(80, 250)
    }

    private fun drawSelectionOverlay(canvas: Canvas, position: WorkspacePlacement) {
        val selected = item ?: return
        val bounds = rect(position, selected)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = dp(2f)
        paint.color = 0xFFBDF8EF.toInt()
        canvas.drawRoundRect(bounds, dp(7f), dp(7f), paint)
        paint.style = Paint.Style.FILL
        drawResizeHandles(canvas, bounds)
    }

    private fun drawResizeHandles(canvas: Canvas, bounds: RectF) {
        paint.color = 0xFFBDF8EF.toInt()
        for (x in listOf(bounds.left, bounds.right)) {
            for (y in listOf(bounds.top, bounds.bottom)) canvas.drawCircle(x, y, handleRadius, paint)
        }
        val long = dp(8f)
        val short = dp(3f)
        for (y in listOf(bounds.top, bounds.bottom)) {
            canvas.drawRoundRect(
                RectF(bounds.centerX() - long, y - short, bounds.centerX() + long, y + short),
                short, short, paint,
            )
        }
        for (x in listOf(bounds.left, bounds.right)) {
            canvas.drawRoundRect(
                RectF(x - short, bounds.centerY() - long, x + short, bounds.centerY() + long),
                short, short, paint,
            )
        }
    }

    private fun labelFor(key: WorkspaceItem) = labels[key] ?: when (key) {
        WorkspaceItem.Programs -> appContext.getString(R.string.folder_widget)
        WorkspaceItem.Clock -> appContext.getString(R.string.clock_widget)
        is WorkspaceItem.App -> appContext.getString(R.string.application_widget)
        is WorkspaceItem.FolderBrowser -> appContext.getString(R.string.folder_widget)
        is WorkspaceItem.Launcher -> key.filename.substringBeforeLast('.', key.filename)
    }

    private fun drawPreview(canvas: Canvas, item: WorkspaceItem, bounds: RectF): Boolean {
        val image = previews[item] ?: return false
        val scale = minOf(bounds.width() / image.width, bounds.height() / image.height)
        val halfWidth = image.width * scale / 2
        val halfHeight = image.height * scale / 2
        val centerX = bounds.centerX()
        val centerY = bounds.centerY()
        canvas.drawBitmap(
            image,
            null,
            RectF(centerX - halfWidth, centerY - halfHeight, centerX + halfWidth, centerY + halfHeight),
            bitmapPaint,
        )
        return true
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!isEnabled || width == 0 || height == 0) return true
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val hit = hitTest(event.x, event.y)
                if (hit != null) {
                    item = hit
                    val start = positions.getValue(hit)
                    val box = rect(start, hit)
                    val horizontal = edge(event.x, box.left, box.right)
                    val vertical = edge(event.y, box.top, box.bottom)
                    val canResize = true
                    drag = Drag(start = start, item = hit, x = event.x, y = event.y,
                        horizontalEdge = if (canResize) horizontal else 0,
                        verticalEdge = if (canResize) vertical else 0,
                        startLayerOrder = layerOrder.toList(),
                        columnFromRight = start.column < 0.0,
                        rowFromBottom = start.row < 0.0)
                    notifyDraftChanged()
                } else {
                    drag = null
                }
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                updateDrag(event)
                return true
            }
            MotionEvent.ACTION_UP -> {
                updateDrag(event)
                drag = null
                invalidate()
                performClick()
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                drag?.let {
                    positions[it.item] = it.start
                    layerOrder.clear()
                    layerOrder.addAll(it.startLayerOrder)
                }
                drag = null
                notifyDraftChanged()
                return true
            }
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    private fun hitTest(x: Float, y: Float): WorkspaceItem? {
        return layerOrder.asReversed().firstOrNull { key ->
            if (key !in positions) return@firstOrNull false
            val bounds = rect(positions.getValue(key), key)
            bounds.contains(x, y) || nearResizeHandle(bounds, x, y)
        }
    }

    private fun nearResizeHandle(bounds: RectF, x: Float, y: Float): Boolean {
        val withinX = x in (bounds.left - hitRadius)..(bounds.right + hitRadius)
        val withinY = y in (bounds.top - hitRadius)..(bounds.bottom + hitRadius)
        val nearHorizontalEdge = abs(y - bounds.top) <= hitRadius || abs(y - bounds.bottom) <= hitRadius
        val nearVerticalEdge = abs(x - bounds.left) <= hitRadius || abs(x - bounds.right) <= hitRadius
        return withinX && withinY && (nearHorizontalEdge || nearVerticalEdge)
    }

    private fun updateDrag(event: MotionEvent) {
        val state = drag ?: return
        val dxHalf = ((event.x - state.x) / (geometry.columnStride / 2f)).roundToInt()
        val dyHalf = ((event.y - state.y) / (geometry.rowStride / 2f)).roundToInt()
        val target = candidate(state, dxHalf, dyHalf)
        val resolved = target.fitToGrid(original.grid).resolved(original.grid)
        val atLeft = resolved.column <= 0.0001
        val atRight = resolved.column + resolved.width >= original.grid.columns - 0.0001
        val atTop = resolved.row <= 0.0001
        val atBottom = resolved.row + resolved.height >= original.grid.rows - 0.0001
        if (atLeft && !atRight) state.columnFromRight = false
        else if (atRight && !atLeft) state.columnFromRight = true
        if (atTop && !atBottom) state.rowFromBottom = false
        else if (atBottom && !atTop) state.rowFromBottom = true
        val anchored = target.withAnchorModes(original.grid, state.columnFromRight, state.rowFromBottom)
        if (positions[state.item] != anchored) {
            positions[state.item] = anchored
            layerOrder.remove(state.item)
            layerOrder.add(state.item)
            notifyDraftChanged()
        }
    }

    private fun candidate(drag: Drag, dxHalf: Int, dyHalf: Int): WorkspacePlacement {
        val grid = original.grid
        val start = drag.start.fitToGrid(grid).resolved(grid)
        if (drag.horizontalEdge == 0 && drag.verticalEdge == 0) {
            return start.moveByHalf(dxHalf, dyHalf, grid).copy(
                width = drag.start.width,
                height = drag.start.height,
            )
        }
        var left = start.columnUnits
        var right = start.columnUnits + start.width * 2.0
        var top = start.rowUnits
        var bottom = start.rowUnits + start.height * 2.0
        val minSizeUnits = WorkspacePlacement.MIN_SPAN * 2.0
        val dx = dxHalf.toDouble()
        val dy = dyHalf.toDouble()
        when {
            drag.horizontalEdge < 0 -> left = (left + dx).coerceIn(0.0, right - minSizeUnits)
            drag.horizontalEdge > 0 -> right = (right + dx).coerceIn(left + minSizeUnits, grid.columns * 2.0)
        }
        when {
            drag.verticalEdge < 0 -> top = (top + dy).coerceIn(0.0, bottom - minSizeUnits)
            drag.verticalEdge > 0 -> bottom = (bottom + dy).coerceIn(top + minSizeUnits, grid.rows * 2.0)
        }
        return WorkspacePlacement.fromHalfUnits(left, top, (right - left) / 2.0, (bottom - top) / 2.0)
    }

    private fun rect(placement: WorkspacePlacement, item: WorkspaceItem): RectF {
        val inset = margins[item] ?: original.insetsFor(item)
        return RectF(geometry.bounds(
            placement,
            dp(inset.horizontalDp.toFloat()).roundToInt(),
            dp(inset.verticalDp.toFloat()).roundToInt(),
        ))
    }

    private fun edge(value: Float, low: Float, high: Float): Int {
        val start = abs(value - low)
        val end = abs(value - high)
        val radius = minOf(hitRadius, (high - low) * 0.33f)
        return when {
            minOf(start, end) > radius -> 0
            start <= end -> -1
            else -> 1
        }
    }

    private fun notifyDraftChanged() {
        invalidate()
        onDraftChanged?.invoke()
    }

    private fun dp(value: Float) = value * resources.displayMetrics.density
}
