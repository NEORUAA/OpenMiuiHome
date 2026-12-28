package com.miui.home.theme.ios

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntSize
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure iOS 27.2 (`SpringBoardHome`) phone geometry derived from `SBHDefaultIconListLayoutProvider`
 * and `_SBHDefaultDockMetricsWithHorizontalListInset`.
 *
 * Uses the host workspace's column/row count without mutating persisted coordinates so switching
 * back to `miuix` preserves every item, folder, widget, and stack unchanged.
 */
internal data class IosDesktopMetrics(
    val iconSize: Float,
    val cellWidth: Float,
    val rowHeight: Float,
    val gridLeft: Float,
    val gridTop: Float,
    val dockRect: Rect,
    val dockCornerRadius: Float,
    val dockInnerPadding: Float,
    val dockCenterY: Float,
    val indicatorCenterY: Float,
    val labelSizePx: Float,
    val labelGapPx: Float,
) {
    val iconCornerRadius: Float get() = iconSize * IOS_ICON_CORNER_RATIO

    fun dockIconX(index: Int, count: Int): Float {
        val slots = count.coerceAtLeast(1)
        val innerLeft = dockRect.left + dockInnerPadding
        val innerWidth = (dockRect.width - dockInnerPadding * 2f).coerceAtLeast(iconSize)
        if (slots == 1) return dockRect.center.x
        val step = if (slots <= 4) {
            (innerWidth - iconSize) / (slots - 1).coerceAtLeast(1)
        } else {
            innerWidth / slots
        }
        return if (slots <= 4) {
            innerLeft + iconSize * 0.5f + index * step
        } else {
            innerLeft + (index + 0.5f) * step
        }
    }

    fun dockIconSize(count: Int): Float {
        val slots = count.coerceAtLeast(1)
        if (slots <= 4) return iconSize
        val innerWidth = (dockRect.width - dockInnerPadding * 2f).coerceAtLeast(1f)
        val maxFit = (innerWidth - (slots - 1) * 8f) / slots
        return min(iconSize, maxFit.coerceAtLeast(1f))
    }

    companion object {
        /**
         * Resolves iOS 27.2 phone metrics (`SBHDefaultIconSizeBucket`: 56 / 60 / 64 / 68 pt)
         * and concentric Dock platter geometry (`_SBHDefaultDockMetricsWithHorizontalListInset`).
         */
        fun compute(
            size: IntSize,
            unit: Float,
            statusBar: Int,
            navigationBar: Int,
            columns: Int,
            rows: Int,
            displayCornerRadiusPx: Float = 44f * unit,
        ): IosDesktopMetrics {
            val widthDp = size.width / unit.coerceAtLeast(1f)
            val baseIconDp = when {
                widthDp >= 428f -> 68f
                widthDp >= 388f -> 64f
                widthDp >= 360f -> 60f
                else -> 56f
            }
            val dockSideMargin = 12f * unit
            val dockBottomMargin = if (navigationBar > 0) navigationBar + 8f * unit else dockSideMargin
            val dockInnerPad = (baseIconDp * 0.235f * unit).coerceIn(13f * unit, 16f * unit)
            val firstIconLeft = dockSideMargin + dockInnerPad
            val innerSpan = (size.width - firstIconLeft * 2f).coerceAtLeast(1f)

            val safeCols = columns.coerceAtLeast(1)
            val safeRows = rows.coerceAtLeast(1)
            val maxIconForCols = if (safeCols <= 4) {
                (innerSpan / safeCols) * 0.80f
            } else {
                (innerSpan - (safeCols - 1) * 10f * unit) / safeCols
            }
            val iconSize = floor(min(baseIconDp * unit, maxIconForCols)).coerceAtLeast(1f)
            val colSpacing = if (safeCols > 1) {
                ((innerSpan - safeCols * iconSize) / (safeCols - 1)).coerceAtLeast(0f)
            } else 0f
            val cellWidth = iconSize + colSpacing
            // Align desktop column 0 and last column flush with the Dock's outer icons.
            val gridLeft = firstIconLeft - colSpacing * 0.5f

            val dockHeight = iconSize + dockInnerPad * 2f
            val dockBottom = size.height - dockBottomMargin
            val dockTop = dockBottom - dockHeight
            val dockRect = Rect(dockSideMargin, dockTop, size.width - dockSideMargin, dockBottom)

            // Concentric Dock corner radius from _SBHDefaultDockMetricsWithHorizontalListInset (0x1f8790b1c):
            // max(displayCornerRadius - dockHorizontalInset, iconSize * 0.26 + dockInnerPad)
            val concentricDisplay = (displayCornerRadiusPx - dockSideMargin).coerceAtLeast(0f)
            val concentricIcon = iconSize * IOS_ICON_CORNER_RATIO + dockInnerPad
            val dockCornerRadius = min(dockHeight * 0.5f, max(concentricDisplay, concentricIcon))

            val searchAreaHeight = 44f * unit
            val topInset = statusBar + 18f * unit
            val gridBottomLimit = dockTop - searchAreaHeight
            val availableGridHeight = (gridBottomLimit - topInset).coerceAtLeast(iconSize * safeRows)
            val idealRowHeight = iconSize + 30f * unit
            val rowHeight = min(idealRowHeight, availableGridHeight / safeRows)
            val gridHeight = rowHeight * safeRows
            val gridTop = topInset + ((availableGridHeight - gridHeight) * 0.35f).coerceAtLeast(0f)
            val indicatorCenterY = (gridTop + gridHeight + dockTop) * 0.5f

            return IosDesktopMetrics(
                iconSize = iconSize,
                cellWidth = cellWidth,
                rowHeight = rowHeight,
                gridLeft = gridLeft,
                gridTop = gridTop,
                dockRect = dockRect,
                dockCornerRadius = dockCornerRadius,
                dockInnerPadding = dockInnerPad,
                dockCenterY = dockRect.center.y,
                indicatorCenterY = indicatorCenterY,
                labelSizePx = 12f * unit,
                labelGapPx = (4f * unit).roundToInt().toFloat(),
            )
        }
    }
}
