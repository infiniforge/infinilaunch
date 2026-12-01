package com.infinilaunch

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.ceil

internal data class WorkspaceGrid(val columns: Int = 6, val rows: Int = 5) {
    init {
        require(columns > 0 && rows > 0)
    }

    companion object {
        fun columnsForWidth(slotSizeDp: Int, density: Float, width: Int): Int {
            if (width <= 0) return 6
            val safeSlotSize = slotSizeDp.coerceAtLeast(1)
            val safeDensity = density.takeIf { it.isFinite() && it > 0f } ?: 1f
            return ceil(width / (safeSlotSize * safeDensity)).toInt().coerceAtLeast(1)
        }

        fun forArea(columns: Int, width: Int, height: Int): WorkspaceGrid {
            val safeColumns = columns.coerceAtLeast(1)
            if (width <= 0 || height <= 0) return WorkspaceGrid(safeColumns, 5)
            // Round up from the square-slot guide to fill the whole area. The
            // rendered cells then stretch slightly across both usable axes.
            val rows = ceil(safeColumns * height.toDouble() / width).toInt().coerceAtLeast(1)
            return WorkspaceGrid(safeColumns, rows)
        }
    }
}

internal enum class WorkspaceOrientation(val key: String) {
    PORTRAIT("portrait"), LANDSCAPE("landscape");

    companion object {
        fun fromArea(width: Int, height: Int) =
            if (height >= width) PORTRAIT else LANDSCAPE
    }
}

internal data class WorkspacePlacement(
    val column: Double,
    val row: Double,
    val width: Double,
    val height: Double,
) {
    constructor(
        column: Int,
        row: Int,
        width: Int,
        height: Int,
        columnOffsetHalf: Int = 0,
        rowOffsetHalf: Int = 0,
    ) : this(
        column + columnOffsetHalf / 2.0,
        row + rowOffsetHalf / 2.0,
        width.toDouble(),
        height.toDouble(),
    )

    init {
        require(column.isFinite() && row.isFinite() && width.isFinite() && height.isFinite())
        require(width > 0.0 && height > 0.0)
    }

    /** Slot-unit coordinates expressed as half-slot editing units. */
    val columnUnits: Double get() = column * 2.0
    val rowUnits: Double get() = row * 2.0

    private fun finiteOrExtreme(value: Double): Double = when {
        value.isNaN() -> 0.0
        value == Double.POSITIVE_INFINITY -> Double.MAX_VALUE
        value == Double.NEGATIVE_INFINITY -> -Double.MAX_VALUE
        else -> value
    }

    fun resolved(grid: WorkspaceGrid) = copy(
        column = finiteOrExtreme(if (column < 0.0) grid.columns + column else column),
        row = finiteOrExtreme(if (row < 0.0) grid.rows + row else row),
    )

    fun fits(grid: WorkspaceGrid): Boolean {
        val position = resolved(grid)
        return position.column >= 0.0 && position.row >= 0.0 &&
            position.column + position.width <= grid.columns && position.row + position.height <= grid.rows
    }

    fun overlaps(other: WorkspacePlacement, grid: WorkspaceGrid): Boolean {
        val first = resolved(grid)
        val second = other.resolved(grid)
        return first.column < second.column + second.width &&
            second.column < first.column + first.width &&
            first.row < second.row + second.height &&
            second.row < first.row + first.height
    }

    fun move(column: Int, row: Int, grid: WorkspaceGrid): WorkspacePlacement =
        copy(column = column.toDouble(), row = row.toDouble()).fitToGrid(grid)

    fun moveByHalf(columnDelta: Int, rowDelta: Int, grid: WorkspaceGrid): WorkspacePlacement {
        val start = fitToGrid(grid).resolved(grid)
        val maxColumn = (grid.columns - start.width).coerceAtLeast(0.0)
        val maxRow = (grid.rows - start.height).coerceAtLeast(0.0)
        val x = (start.columnUnits + columnDelta).coerceIn(0.0, maxColumn * 2.0)
        val y = (start.rowUnits + rowDelta).coerceIn(0.0, maxRow * 2.0)
        return WorkspacePlacement(x / 2.0, y / 2.0, width, height)
    }

    companion object {
        const val MIN_SPAN = 0.5
        val DEFAULT = WorkspacePlacement(3, 3, 3, 2)
        val CLOCK = WorkspacePlacement(3, 0, 3, 1)

        fun fromHalfUnits(columnUnits: Double, rowUnits: Double, width: Double, height: Double) =
            WorkspacePlacement(columnUnits / 2.0, rowUnits / 2.0, width, height)

        fun fromHalfUnits(columnUnits: Int, rowUnits: Int, width: Int, height: Int) =
            fromHalfUnits(columnUnits.toDouble(), rowUnits.toDouble(), width.toDouble(), height.toDouble())
    }
}

internal fun WorkspacePlacement.withAnchorModes(
    grid: WorkspaceGrid,
    columnFromRight: Boolean,
    rowFromBottom: Boolean,
): WorkspacePlacement {
    val fitted = fitToGrid(grid)
    val resolved = fitted.resolved(grid)
    return fitted.copy(
        column = if (columnFromRight) resolved.column - grid.columns else resolved.column,
        row = if (rowFromBottom) resolved.row - grid.rows else resolved.row,
    )
}

internal fun WorkspacePlacement.fitToGrid(grid: WorkspaceGrid): WorkspacePlacement {
    val fittedWidth = width.coerceIn(WorkspacePlacement.MIN_SPAN, grid.columns.toDouble())
    val fittedHeight = height.coerceIn(WorkspacePlacement.MIN_SPAN, grid.rows.toDouble())
    val resolved = resolved(grid)
    fun fitPosition(raw: Double, value: Double, size: Double, extent: Int): Double {
        val fitted = value.coerceIn(0.0, (extent - size).coerceAtLeast(0.0))
        return if (fitted == value) raw else fitted
    }
    return copy(
        column = fitPosition(column, resolved.column, fittedWidth, grid.columns),
        row = fitPosition(row, resolved.row, fittedHeight, grid.rows),
        width = fittedWidth,
        height = fittedHeight,
    )
}

private fun WorkspaceInsets.fitToBounds() = copy(
    horizontalDp = horizontalDp.coerceIn(-WorkspaceInsets.MAX_DP, WorkspaceInsets.MAX_DP),
    verticalDp = verticalDp.coerceIn(-WorkspaceInsets.MAX_DP, WorkspaceInsets.MAX_DP),
)

internal sealed interface WorkspaceItem {
    data object Programs : WorkspaceItem
    data object Clock : WorkspaceItem
    data class App(val id: Int) : WorkspaceItem
    data class FolderBrowser(val id: String) : WorkspaceItem
    data class Launcher(val filename: String) : WorkspaceItem

    val minimumSpan: Int get() = if (this == Programs || this is FolderBrowser) 2 else 1
}

internal data class WidgetBinding(val id: Int, val provider: String) {
    init {
        require(id > 0 && provider.length in 1..256 && '/' in provider)
    }
}

internal data class HostedWidget(val binding: WidgetBinding, val placement: WorkspacePlacement)

internal enum class FolderWidgetRoot(val wireName: String) {
    PROGRAMS("programs"),
    INTERNAL_STORAGE("internal-storage"),
    VIRTUAL_ROOT("virtual-root"),
    CUSTOM("custom");

    companion object {
        fun fromWire(value: String): FolderWidgetRoot? = entries.firstOrNull { it.wireName == value }
    }
}

internal data class FolderBrowserWidget(
    val id: String,
    val root: FolderWidgetRoot,
    val uri: String? = null,
    val placement: WorkspacePlacement,
) {
    init {
        require(id.matches(Regex("[A-Za-z0-9._-]{1,80}")))
        require(root != FolderWidgetRoot.CUSTOM || !uri.isNullOrBlank())
    }

    fun item() = WorkspaceItem.FolderBrowser(id)
}

internal data class WorkspaceInsets(val horizontalDp: Int = 0, val verticalDp: Int = 0) {
    init {
        require(horizontalDp in -MAX_DP..MAX_DP && verticalDp in -MAX_DP..MAX_DP)
    }

    companion object {
        const val MAX_DP = 512
    }
}

/** The item slots saved for one screen orientation. */
internal data class WorkspaceArrangement(
    val grid: WorkspaceGrid,
    val placements: Map<WorkspaceItem, WorkspacePlacement>,
    val itemInsets: Map<WorkspaceItem, WorkspaceInsets>,
    val layerOrder: List<WorkspaceItem>,
    val slotSizeDp: Int? = null,
)

internal data class WorkspaceLayout(
    val programs: WorkspacePlacement? = WorkspacePlacement.DEFAULT,
    val clock: WidgetBinding? = null,
    val hosted: List<HostedWidget> = emptyList(),
    val folderWidgets: List<FolderBrowserWidget> = emptyList(),
    val grid: WorkspaceGrid = WorkspaceGrid(),
    val clockPlacement: WorkspacePlacement? = WorkspacePlacement.CLOCK,
    val launchers: Map<String, WorkspacePlacement> = emptyMap(),
    val itemInsets: Map<WorkspaceItem, WorkspaceInsets> = emptyMap(),
    /** Item order from back to front. */
    val layerOrder: List<WorkspaceItem> = emptyList(),
    /** Base slot width and fallback for orientations without a saved value. */
    val slotSizeDp: Int? = null,
    /** Effective slot width for the active orientation. */
    val orientationSlotSizeDp: Int? = null,
    /** Portrait and landscape layouts live together in the workspace descriptor. */
    val arrangements: Map<WorkspaceOrientation, WorkspaceArrangement> = emptyMap(),
    /** Orientation represented by the top-level fields, which Folder may update during drops. */
    val activeOrientation: WorkspaceOrientation? = null,
    /** True when loaded bounds needed an in-memory repair; never serialized. */
    val boundsRecoveredInMemory: Boolean = false,
    /** The root configured for the original Programs browser slot. */
    val programsRoot: FolderWidgetRoot = FolderWidgetRoot.PROGRAMS,
    /** Custom URI for the original Programs browser slot when programsRoot is CUSTOM. */
    val folderUri: String? = null,
) {
    fun insetsFor(item: WorkspaceItem): WorkspaceInsets = itemInsets[item] ?: WorkspaceInsets()

    fun itemsBackToFront(): List<WorkspaceItem> {
        val placed = placements().keys
        val ordered = layerOrder.filter { it in placed }.distinct()
        return ordered + placed.filterNot(ordered.toSet()::contains)
    }

    fun withLayerOrder(order: List<WorkspaceItem>): WorkspaceLayout {
        val placed = placements().keys
        val ordered = order.filter { it in placed }.distinct()
        return copy(layerOrder = ordered + placed.filterNot(ordered.toSet()::contains))
    }

    fun bringToFront(item: WorkspaceItem): WorkspaceLayout =
        if (item !in placements()) this else withLayerOrder(itemsBackToFront().filterNot { it == item } + item)

    fun withInsets(item: WorkspaceItem, value: WorkspaceInsets): WorkspaceLayout {
        if (item !in placements()) return this
        val updated = if (value == WorkspaceInsets()) itemInsets - item else itemInsets + (item to value)
        return copy(itemInsets = updated)
    }

    fun placements(): Map<WorkspaceItem, WorkspacePlacement> = buildMap {
        programs?.let { put(WorkspaceItem.Programs, it) }
        clockPlacement?.let { put(WorkspaceItem.Clock, it) }
        hosted.forEach { put(WorkspaceItem.App(it.binding.id), it.placement) }
        folderWidgets.forEach { put(it.item(), it.placement) }
        launchers.forEach { (filename, placement) -> put(WorkspaceItem.Launcher(filename), placement) }
    }

    fun arrangement() = WorkspaceArrangement(
        grid = grid,
        placements = placements(),
        itemInsets = itemInsets,
        layerOrder = itemsBackToFront(),
        slotSizeDp = orientationSlotSizeDp ?: slotSizeDp,
    )

    fun withArrangement(orientation: WorkspaceOrientation, arrangement: WorkspaceArrangement) =
        copy(
            arrangements = arrangements + (orientation to arrangement),
            activeOrientation = orientation,
        )

    private fun applyArrangement(
        arrangement: WorkspaceArrangement,
        includeUnplaced: Boolean = true,
    ): WorkspaceLayout {
        val saved = arrangement.placements
        val current = placements()
        fun placement(item: WorkspaceItem) = saved[item] ?: if (includeUnplaced) current[item] else null
        val items = if (includeUnplaced) current.keys else saved.keys.intersect(current.keys)
        val insets = items.associateWith { item ->
            arrangement.itemInsets[item] ?: itemInsets[item] ?: WorkspaceInsets()
        }.filterValues { it != WorkspaceInsets() }
        val base = copy(
            programs = placement(WorkspaceItem.Programs),
            clockPlacement = placement(WorkspaceItem.Clock),
            hosted = hosted.mapNotNull { widget ->
                placement(WorkspaceItem.App(widget.binding.id))?.let { widget.copy(placement = it) }
            },
            folderWidgets = folderWidgets.mapNotNull { widget ->
                placement(widget.item())?.let { widget.copy(placement = it) }
            },
            launchers = launchers.mapNotNull { (filename, old) ->
                placement(WorkspaceItem.Launcher(filename))?.let { filename to it }
            }.toMap(),
            grid = arrangement.grid,
            itemInsets = insets,
            layerOrder = arrangement.layerOrder,
            orientationSlotSizeDp = arrangement.slotSizeDp ?: slotSizeDp,
        )
        return base.withLayerOrder(base.itemsBackToFront())
    }

    fun invalidItems(): Set<WorkspaceItem> {
        val current = placements()
        val invalid = mutableSetOf<WorkspaceItem>()
        for ((item, position) in current) {
            val resolved = position.resolved(grid)
            if (!position.fits(grid) || resolved.width < WorkspacePlacement.MIN_SPAN ||
                resolved.height < WorkspacePlacement.MIN_SPAN) {
                invalid.add(item)
            }
        }
        return invalid
    }

    fun isValid() = invalidItems().isEmpty()

    fun withPlacement(item: WorkspaceItem, position: WorkspacePlacement?): WorkspaceLayout = when (item) {
        WorkspaceItem.Programs -> copy(programs = position,
            itemInsets = if (position == null) itemInsets - item else itemInsets,
            layerOrder = if (position == null) layerOrder - item else layerOrder)
        WorkspaceItem.Clock -> copy(clock = clock.takeIf { position != null }, clockPlacement = position,
            itemInsets = if (position == null) itemInsets - item else itemInsets,
            layerOrder = if (position == null) layerOrder - item else layerOrder)
        is WorkspaceItem.App -> copy(hosted = hosted.mapNotNull {
            if (it.binding.id != item.id) it else position?.let { position -> it.copy(placement = position) }
        }, itemInsets = if (position == null) itemInsets - item else itemInsets,
            layerOrder = if (position == null) layerOrder - item else layerOrder)
        is WorkspaceItem.FolderBrowser -> copy(folderWidgets = folderWidgets.mapNotNull {
            if (it.id != item.id) it else position?.let { position -> it.copy(placement = position) }
        }, itemInsets = if (position == null) itemInsets - item else itemInsets,
            layerOrder = if (position == null) layerOrder - item else layerOrder)
        is WorkspaceItem.Launcher -> copy(launchers = if (position == null) launchers - item.filename
            else launchers + (item.filename to position),
            itemInsets = if (position == null) itemInsets - item else itemInsets,
            layerOrder = if (position == null) layerOrder - item else layerOrder)
    }

    fun forDesktop(
        files: List<String>,
        width: Int,
        height: Int,
        density: Float,
        defaultSlotSizeDp: Int,
        orientation: WorkspaceOrientation = WorkspaceOrientation.fromArea(width, height),
        requestedSlotSizeDp: Int? = null,
    ): WorkspaceLayout {
        val base = normalizedToGrid()
        val savedArrangement = base.arrangements[orientation]
        val isActiveOrientation = base.activeOrientation == orientation
        val source = if (isActiveOrientation) base
            else savedArrangement?.let { base.applyArrangement(it) } ?: base
        val orientationSlotSizeDp = when {
            requestedSlotSizeDp != null -> requestedSlotSizeDp
            isActiveOrientation -> base.orientationSlotSizeDp ?: base.slotSizeDp
            savedArrangement != null -> savedArrangement.slotSizeDp ?: base.slotSizeDp
            else -> base.slotSizeDp
        }
        val effectiveSlotSizeDp = (orientationSlotSizeDp ?: defaultSlotSizeDp)
            .coerceIn(MIN_SLOT_DP, MAX_SLOT_DP)
        val columns = WorkspaceGrid.columnsForWidth(effectiveSlotSizeDp, density, width)
        val sizedSource = source.copy(orientationSlotSizeDp = effectiveSlotSizeDp)
        val known = files.toSet()
        var visible = sizedSource.copy(
            launchers = sizedSource.launchers.filterKeys { it in known },
            itemInsets = sizedSource.itemInsets.filterKeys { it !is WorkspaceItem.Launcher || it.filename in known },
            layerOrder = sizedSource.layerOrder.filter { it !is WorkspaceItem.Launcher || it.filename in known },
            arrangements = base.arrangements,
            activeOrientation = base.activeOrientation,
        ).forArea(width, height, columns)
        val missing = files.filterNot(visible.launchers::containsKey)
        val placements = visible.launchers.toMutableMap()
        val occupied = visible.placements().values.toMutableList()
        val totalCells = visible.grid.columns.toLong() * visible.grid.rows.toLong()
        val scanLimit = minOf(totalCells, (occupied.size + missing.size + 64).toLong())
        var cursor = 0L
        for (file in missing) {
            var cell: WorkspacePlacement? = null
            while (cursor < scanLimit && cell == null) {
                val index = cursor++
                val candidate = WorkspacePlacement(
                    (index % visible.grid.columns).toInt(),
                    (index / visible.grid.columns).toInt(), 1, 1,
                )
                if (occupied.none { candidate.overlaps(it, visible.grid) }) cell = candidate
            }
            val chosen = cell ?: run {
                val index = if (totalCells > 0L) cursor.coerceAtMost(totalCells - 1L) else 0L
                WorkspacePlacement(
                    (index % visible.grid.columns).toInt(),
                    (index / visible.grid.columns).toInt(), 1, 1,
                )
            }
            placements[file] = chosen
            occupied.add(chosen)
        }
        visible = visible.copy(launchers = placements)
            .withLayerOrder(visible.itemsBackToFront() + missing.map { WorkspaceItem.Launcher(it) })
        return visible.withArrangement(orientation, visible.arrangement())
    }

    fun forArea(width: Int, height: Int, columns: Int = grid.columns): WorkspaceLayout {
        val gridForArea = WorkspaceGrid.forArea(columns, width, height)
        return withGrid(gridForArea)
    }

    fun correctedToGrid(): WorkspaceLayout = normalizedToGrid()

    private fun normalizedToGrid(): WorkspaceLayout {
        val safeGrid = WorkspaceGrid(grid.columns.coerceAtLeast(1), grid.rows.coerceAtLeast(1))
        var normalized = copy(
            grid = safeGrid,
            slotSizeDp = slotSizeDp?.coerceIn(MIN_SLOT_DP, MAX_SLOT_DP),
            orientationSlotSizeDp = orientationSlotSizeDp?.coerceIn(MIN_SLOT_DP, MAX_SLOT_DP),
            itemInsets = itemInsets.mapValues { it.value.fitToBounds() },
        )
        var recoveredBounds = boundsRecoveredInMemory
        for ((item, placement) in placements()) {
            val fitted = placement.fitToGrid(safeGrid)
            if (fitted != placement) recoveredBounds = true
            normalized = normalized.withPlacement(item, fitted)
        }
        val safeArrangements = arrangements.mapValues { (_, saved) ->
            val arrangementGrid = WorkspaceGrid(saved.grid.columns.coerceAtLeast(1), saved.grid.rows.coerceAtLeast(1))
            val placements = saved.placements.mapValues { (item, placement) ->
                val fitted = placement.fitToGrid(arrangementGrid)
                if (fitted != placement) recoveredBounds = true
                fitted
            }
            saved.copy(
                grid = arrangementGrid,
                placements = placements,
                itemInsets = saved.itemInsets.mapValues { it.value.fitToBounds() },
                layerOrder = saved.layerOrder.filter { it in placements }.distinct(),
                slotSizeDp = saved.slotSizeDp?.coerceIn(MIN_SLOT_DP, MAX_SLOT_DP),
            )
        }
        return normalized.copy(arrangements = safeArrangements, boundsRecoveredInMemory = recoveredBounds)
            .withLayerOrder(normalized.itemsBackToFront())
    }

    private fun withGrid(requestedGrid: WorkspaceGrid): WorkspaceLayout {
        val source = normalizedToGrid()
        val newGrid = WorkspaceGrid(requestedGrid.columns.coerceAtLeast(1), requestedGrid.rows.coerceAtLeast(1))
        if (newGrid == source.grid) return source
        var resized = source.copy(grid = newGrid)
        for ((item, original) in source.placements()) {
            val old = original.fitToGrid(source.grid)
            val resolved = old.resolved(source.grid)
            val column = if (old.column < 0.0) old.column
                else project(resolved.column, source.grid.columns.toDouble(), newGrid.columns.toDouble())
            val row = if (old.row < 0.0) old.row
                else project(resolved.row, source.grid.rows.toDouble(), newGrid.rows.toDouble())
            val width = if (old.column < 0.0) old.width
                else project(resolved.width, source.grid.columns.toDouble(), newGrid.columns.toDouble())
            val height = if (old.row < 0.0) old.height
                else project(resolved.height, source.grid.rows.toDouble(), newGrid.rows.toDouble())
            resized = resized.withPlacement(item, WorkspacePlacement(column, row, width, height).fitToGrid(newGrid))
        }
        return resized.normalizedToGrid()
    }

    fun encode(): String {
        val source = normalizedToGrid()
        val document = JSONObject(source.encodeCore())
        val savedArrangements = JSONObject()
        val orientations = source.activeOrientation?.let { source.arrangements + (it to source.arrangement()) }
            ?: source.arrangements
        orientations.forEach { (orientation, arrangement) ->
            val variant = source.applyArrangement(arrangement, includeUnplaced = false).copy(
                arrangements = emptyMap(),
                activeOrientation = null,
            ).normalizedToGrid()
            val orientationDocument = variant.copy(
                slotSizeDp = variant.orientationSlotSizeDp ?: variant.slotSizeDp,
            )
            savedArrangements.put(orientation.key, JSONObject(orientationDocument.encodeCore()))
        }
        if (source.activeOrientation != null) document.put("activeOrientation", source.activeOrientation.key)
        document.put("orientations", savedArrangements)
        return document.toString()
    }

    private fun encodeCore(): String {
        val widgets = JSONArray()
        programs?.let { position ->
            val value = JSONObject().put("type", "programs").put("root", programsRoot.wireName)
                .setPlacement(position).putInsets(insetsFor(WorkspaceItem.Programs))
            if (programsRoot == FolderWidgetRoot.CUSTOM) folderUri?.let { value.put("uri", it) }
            widgets.put(value)
        }
        clockPlacement?.let { position ->
            val value = JSONObject().put("type", "clock").setPlacement(position)
                .putInsets(insetsFor(WorkspaceItem.Clock))
            clock?.let { value.put("binding", it.id).put("provider", it.provider) }
            widgets.put(value)
        }
        hosted.forEach { widget ->
            widgets.put(JSONObject().put("type", "app-widget").put("binding", widget.binding.id)
                .put("provider", widget.binding.provider).setPlacement(widget.placement)
                .putInsets(insetsFor(WorkspaceItem.App(widget.binding.id))))
        }
        folderWidgets.forEach { widget ->
            val value = JSONObject().put("type", "folder-browser").put("id", widget.id)
                .put("root", widget.root.wireName).setPlacement(widget.placement)
                .putInsets(insetsFor(widget.item()))
            if (widget.root == FolderWidgetRoot.CUSTOM) widget.uri?.let { value.put("uri", it) }
            widgets.put(value)
        }
        val files = JSONArray()
        launchers.forEach { (filename, placement) ->
            files.put(JSONObject().put("file", filename).setPlacement(placement)
                .putInsets(insetsFor(WorkspaceItem.Launcher(filename))))
        }
        val layers = JSONArray()
        itemsBackToFront().forEach { layers.put(it.layerRecord()) }
        val document = JSONObject().put("version", 1)
            .put("grid", JSONObject().put("columns", grid.columns).put("rows", grid.rows))
            .put("widgets", widgets).put("launchers", files).put("layerOrder", layers)
        slotSizeDp?.let { document.put("slotSizeDp", it) }
        return document.toString()
    }

    private fun JSONObject.setPlacement(value: WorkspacePlacement) = apply {
        fun putMeasure(key: String, offsetKey: String, amount: Double) {
            val whole = kotlin.math.floor(amount)
            put(key, whole.toLong())
            val fraction = amount - whole
            if (fraction > 0.0) put(offsetKey, fraction)
        }
        putMeasure("column", "columnOffsetSlots", value.column)
        putMeasure("row", "rowOffsetSlots", value.row)
        putMeasure("width", "widthOffsetSlots", value.width)
        putMeasure("height", "heightOffsetSlots", value.height)
    }

    private fun JSONObject.putInsets(value: WorkspaceInsets) = apply {
        if (value.horizontalDp != 0) put("marginHorizontalDp", value.horizontalDp)
        if (value.verticalDp != 0) put("marginVerticalDp", value.verticalDp)
    }

    private fun WorkspaceItem.layerRecord(): JSONObject = when (this) {
        WorkspaceItem.Programs -> JSONObject().put("type", "programs")
        WorkspaceItem.Clock -> JSONObject().put("type", "clock")
        is WorkspaceItem.App -> JSONObject().put("type", "app-widget").put("binding", id)
        is WorkspaceItem.FolderBrowser -> JSONObject().put("type", "folder-browser").put("id", id)
        is WorkspaceItem.Launcher -> JSONObject().put("type", "launcher").put("file", filename)
    }

    companion object {
        const val MAX_HOSTED = 12
        const val MIN_SLOT_DP = 32
        const val MAX_SLOT_DP = 192
        const val DEFAULT_SLOT_SIZE_DP = 64
        const val PREVIOUS_DEFAULT_SLOT_SIZE_DP = 96

        private fun project(value: Double, old: Double, new: Double): Double = value * new / old

        private fun JSONObject.bindingOrNull(): WidgetBinding? {
            val id = optLong("binding", -1L).takeIf { it in 1L..Int.MAX_VALUE.toLong() }?.toInt()
                ?: return null
            val provider = optString("provider").takeIf { it.length in 1..256 && '/' in it }
                ?: return null
            return runCatching { WidgetBinding(id, provider) }.getOrNull()
        }

        fun decode(raw: String?): WorkspaceLayout {
            if (raw == null) return WorkspaceLayout()
            val document = JSONObject(raw)
            val legacyFolderUri = document.optString("folderUri").takeIf(String::isNotBlank)
            val base = decodeCore(document, legacyFolderUri)
            val orientations = document.optJSONObject("orientations")
            var recoveredBounds = base.boundsRecoveredInMemory
            val arrangements = buildMap {
                orientations?.let { saved ->
                    for (orientation in WorkspaceOrientation.entries) {
                        saved.optJSONObject(orientation.key)?.let { value ->
                            val decoded = decodeCore(value, legacyFolderUri)
                            recoveredBounds = recoveredBounds || decoded.boundsRecoveredInMemory
                            put(orientation, decoded.arrangement())
                        }
                    }
                }
            }
            val activeOrientation = document.optString("activeOrientation").let { key ->
                WorkspaceOrientation.entries.firstOrNull { it.key == key }
            }
            val activeSlotSizeDp = activeOrientation?.let { arrangements[it]?.slotSizeDp }
                ?: base.orientationSlotSizeDp ?: base.slotSizeDp
            return base.copy(
                arrangements = arrangements,
                activeOrientation = activeOrientation,
                orientationSlotSizeDp = activeSlotSizeDp,
                boundsRecoveredInMemory = recoveredBounds,
            )
        }

        private fun decodeCore(document: JSONObject, legacyFolderUri: String? = null): WorkspaceLayout {
            val size = document.optJSONObject("grid")
            val legacy = size == null && !document.has("grid")
            var recoveredBounds = false
            val grid = size?.let {
                val savedColumns = it.optLong("columns", 6L)
                val savedRows = it.optLong("rows", 5L)
                val columns = savedColumns.coerceIn(1L, Int.MAX_VALUE.toLong()).toInt()
                val rows = savedRows.coerceIn(1L, Int.MAX_VALUE.toLong()).toInt()
                if (columns.toLong() != savedColumns || rows.toLong() != savedRows) recoveredBounds = true
                WorkspaceGrid(columns, rows)
            } ?: WorkspaceGrid()
            val widgets = document.optJSONArray("widgets") ?: JSONArray()
            val bindings = mutableSetOf<Int>()
            val hosted = mutableListOf<HostedWidget>()
            var programs: WorkspacePlacement? = null
            var programsRoot = if (legacyFolderUri != null) FolderWidgetRoot.CUSTOM else FolderWidgetRoot.PROGRAMS
            var programsUri = legacyFolderUri
            var clock: WidgetBinding? = null
            var clockPosition: WorkspacePlacement? = if (legacy) WorkspacePlacement.CLOCK else null
            val folderWidgets = mutableListOf<FolderBrowserWidget>()
            val itemInsets = mutableMapOf<WorkspaceItem, WorkspaceInsets>()

            fun readInsets(item: WorkspaceItem, source: JSONObject) {
                val insets = WorkspaceInsets(
                    source.optLong("marginHorizontalDp", 0L)
                        .coerceIn(-WorkspaceInsets.MAX_DP.toLong(), WorkspaceInsets.MAX_DP.toLong()).toInt(),
                    source.optLong("marginVerticalDp", 0L)
                        .coerceIn(-WorkspaceInsets.MAX_DP.toLong(), WorkspaceInsets.MAX_DP.toLong()).toInt(),
                )
                if (insets != WorkspaceInsets()) itemInsets[item] = insets
            }

            fun position(source: JSONObject, item: WorkspaceItem): WorkspacePlacement {
                fun slotOffset(key: String, legacyHalfKey: String): Double {
                    val value = if (source.has(key)) source.optDouble(key, 0.0)
                        else source.optDouble(legacyHalfKey, 0.0) / 2.0
                    if (!value.isFinite() || value < 0.0 || value >= 1.0) {
                        if (source.has(key) || source.has(legacyHalfKey)) recoveredBounds = true
                        return 0.0
                    }
                    return value
                }
                val rawColumn = source.optDouble("column", 0.0)
                val rawRow = source.optDouble("row", 0.0)
                val rawWidth = source.optDouble("width", 1.0)
                val rawHeight = source.optDouble("height", 1.0)
                val columnOffset = slotOffset("columnOffsetSlots", "columnOffsetHalf")
                val rowOffset = slotOffset("rowOffsetSlots", "rowOffsetHalf")
                val widthOffset = slotOffset("widthOffsetSlots", "widthOffsetHalf")
                val heightOffset = slotOffset("heightOffsetSlots", "heightOffsetHalf")
                if (listOf("column", "row", "width", "height").any {
                        source.optBoolean("${it}ScreenFraction", false)
                    }) recoveredBounds = true
                val sourceColumn = (if (rawColumn.isFinite()) rawColumn else 0.0) + columnOffset
                val sourceRow = (if (rawRow.isFinite()) rawRow else 0.0) + rowOffset
                val widthValue = rawWidth + widthOffset
                val heightValue = rawHeight + heightOffset
                val sourceWidth = if (rawWidth.isFinite() && widthValue.isFinite() && widthValue > 0.0)
                    widthValue else WorkspacePlacement.MIN_SPAN
                val sourceHeight = if (rawHeight.isFinite() && heightValue.isFinite() && heightValue > 0.0)
                    heightValue else WorkspacePlacement.MIN_SPAN
                if (!rawColumn.isFinite() || !rawRow.isFinite() || !rawWidth.isFinite() || !rawHeight.isFinite() ||
                    widthValue <= 0.0 || heightValue <= 0.0
                ) recoveredBounds = true
                val saved = WorkspacePlacement(sourceColumn, sourceRow, sourceWidth, sourceHeight)
                // Older grids reserved a separate band above their four rows for Clock.
                val shifted = if (legacy && saved.row >= 0.0) {
                    saved.copy(row = saved.row + 1.0)
                } else saved
                val fitted = shifted.fitToGrid(grid)
                if (fitted != shifted) recoveredBounds = true
                return fitted
            }

            for (index in 0 until widgets.length()) {
                val widget = widgets.optJSONObject(index) ?: continue
                when (widget.optString("type")) {
                    "programs" -> {
                        programs = position(widget, WorkspaceItem.Programs)
                        val root = FolderWidgetRoot.fromWire(widget.optString("root"))
                            ?: if (legacyFolderUri != null) FolderWidgetRoot.CUSTOM else FolderWidgetRoot.PROGRAMS
                        val savedUri = widget.optString("uri").takeIf(String::isNotBlank) ?: legacyFolderUri
                        programsRoot = if (root == FolderWidgetRoot.CUSTOM && savedUri == null) {
                            FolderWidgetRoot.PROGRAMS
                        } else root
                        programsUri = savedUri.takeIf { programsRoot == FolderWidgetRoot.CUSTOM }
                        readInsets(WorkspaceItem.Programs, widget)
                    }
                    "clock" -> {
                        widget.bindingOrNull()?.takeIf { bindings.add(it.id) }?.let { clock = it }
                        if (!legacy) clockPosition = position(widget, WorkspaceItem.Clock)
                        readInsets(WorkspaceItem.Clock, widget)
                    }
                    "app-widget" -> {
                        val binding = widget.bindingOrNull()
                        if (binding != null && bindings.add(binding.id)) {
                            hosted.add(HostedWidget(binding, position(widget, WorkspaceItem.App(binding.id))))
                            readInsets(WorkspaceItem.App(binding.id), widget)
                        }
                    }
                    "folder-browser" -> {
                        val id = widget.optString("id").takeIf { it.matches(Regex("[A-Za-z0-9._-]{1,80}")) }
                        val root = FolderWidgetRoot.fromWire(widget.optString("root"))
                        val uri = widget.optString("uri").takeIf(String::isNotBlank)
                        if (id != null && root != null && folderWidgets.none { it.id == id } &&
                            (root != FolderWidgetRoot.CUSTOM || uri != null)
                        ) {
                            val item = WorkspaceItem.FolderBrowser(id)
                            folderWidgets.add(FolderBrowserWidget(id, root, uri, position(widget, item)))
                            readInsets(item, widget)
                        }
                    }
                }
            }
            val files = document.optJSONArray("launchers")
            val launchers = buildMap {
                if (files != null) {
                    // Keep all saved entries. The live directory listing remains the source of truth.
                    for (index in 0 until files.length()) {
                        val entry = files.optJSONObject(index) ?: continue
                        val filename = entry.optString("file")
                        if (filename.isEmpty() || filename == "." || filename == ".." ||
                            '/' in filename || filename in this
                        ) continue
                        val placement = position(entry, WorkspaceItem.Launcher(filename))
                        put(filename, placement)
                        readInsets(WorkspaceItem.Launcher(filename), entry)
                    }
                }
            }
            val baseLayout = WorkspaceLayout(
                programs = programs,
                clock = clock,
                hosted = hosted,
                folderWidgets = folderWidgets,
                grid = grid,
                clockPlacement = clockPosition,
                launchers = launchers,
                itemInsets = itemInsets,
                programsRoot = programsRoot,
                folderUri = programsUri,
            )
            val layers = document.optJSONArray("layerOrder")
            val layerOrder = buildList {
                val seenLayers = mutableSetOf<WorkspaceItem>()
                if (layers != null) for (index in 0 until layers.length()) {
                    val entry = layers.optJSONObject(index) ?: continue
                    val item = when (entry.optString("type")) {
                        "programs" -> WorkspaceItem.Programs
                        "clock" -> WorkspaceItem.Clock
                        "app-widget" -> entry.optLong("binding", -1L)
                            .takeIf { it in 1L..Int.MAX_VALUE.toLong() }?.toInt()?.let { WorkspaceItem.App(it) }
                        "folder-browser" -> entry.optString("id")
                            .takeIf { it.matches(Regex("[A-Za-z0-9._-]{1,80}")) }?.let { WorkspaceItem.FolderBrowser(it) }
                        "launcher" -> entry.optString("file").takeIf(String::isNotEmpty)?.let { WorkspaceItem.Launcher(it) }
                        else -> null
                    } ?: continue
                    if (item in baseLayout.placements() && seenLayers.add(item)) add(item)
                }
            }
            val slotSizeDp = if (document.has("slotSizeDp")) {
                val saved = document.optLong("slotSizeDp", DEFAULT_SLOT_SIZE_DP.toLong())
                    .coerceIn(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong()).toInt()
                val migrated = if (document.optInt("version", 1) == 2 &&
                    saved == PREVIOUS_DEFAULT_SLOT_SIZE_DP
                ) DEFAULT_SLOT_SIZE_DP else saved
                migrated.coerceIn(MIN_SLOT_DP, MAX_SLOT_DP)
            } else null
            val layout = baseLayout.copy(
                slotSizeDp = slotSizeDp,
                orientationSlotSizeDp = slotSizeDp,
                boundsRecoveredInMemory = recoveredBounds,
            ).withLayerOrder(layerOrder)
            return layout.normalizedToGrid()
        }
    }
}
