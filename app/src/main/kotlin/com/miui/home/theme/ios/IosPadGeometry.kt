package com.miui.home.theme.ios

import androidx.compose.ui.geometry.Rect
import com.miui.home.model.Grid
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt

internal const val IOS_GRID_HOME_RESPONSE = .39f
internal const val IOS_GRID_RADIUS_DP = 10f
internal const val IOS_GRID_HEADER_GAP_DP = 16f
internal const val IOS_GRID_HEADER_ICON_DP = 29f
internal const val IOS_GRID_SHADOW_RADIUS_DP = 16f
internal const val IOS_GRID_SHADOW_OPACITY = .11f
internal const val IOS_GRID_SHADOW_Y_DP = 8f
internal const val IOS_GRID_TOUCH_SCALE = 1.08f

/** SBGridLayoutSwitcherModifier uses two rows, a pixel-rounded 30% scale and
 * centers the combined snapshot and header area above the visible floating dock. */
internal class IosGridSwitcher(
    width: Float,
    height: Float,
    unit: Float,
    statusBar: Int,
    dockHeight: Float,
) {
    private val portrait = height >= width
    private val long = maxOf(width, height) / unit
    private val large = long >= 1366f
    private val medium = long >= 1112f
    val header = (IOS_GRID_HEADER_ICON_DP + IOS_GRID_HEADER_GAP_DP) * unit
    val gap = unit * when {
        large -> if (portrait) 57f else 58.5f
        medium -> if (portrait) 44.5f else 48f
        else -> if (portrait) 42.5f else 44f
    }
    private val spacing = unit * when {
        large -> if (portrait) 91f else 84f
        medium -> if (portrait) 74f else 68.5f
        else -> if (portrait) 68f else 63f
    }
    val rowGap = spacing - header
    private val available = (height - dockHeight).coerceAtLeast(1f)
    private val maxHeight = ((available - statusBar - header - spacing) * .5f).coerceAtLeast(1f)
    val scale = min((width * .30f).roundToInt() / width, maxHeight / height)
    val top = ((available - 2f * height * scale - spacing - header) * .5f).coerceAtLeast(0f)
}

/** The widget-enabled root grid, expressed as center distances instead of four edge insets. */
private data class PadGrid(
    val pitch: Float,
    val widget: Float,
    val lift: Float,
    val verticalTrim: Float,
)

// SBHGetScreenSpecification, getRootMetrics and _SBHDefaultNonDefaultIconSizes.
private fun padGrid(short: Float, long: Float, landscape: Boolean): PadGrid = when {
    short >= 1192f && long >= 1590f -> PadGrid(if (landscape) 225.6f else 226.67f, 188f, 64f, 0f)
    short >= 1032f && long >= 1376f -> PadGrid(if (landscape) 197.6f else 198.67f, 160f, 64f, 0f)
    short >= 1024f && long >= 1366f -> PadGrid(196f, 160f, 64f, 0f)
    short >= 954f && long >= 1373f -> PadGrid(188f, 162f, if (short >= 970f) 57.5f else 58f, 8f)
    short >= 820f && long >= 1180f -> PadGrid(164f, 136f, if (short >= 834f) 57.5f else 58f, 8f)
    short >= 834f && long >= 1112f -> PadGrid(156f, 132f, 58.5f, 8f)
    short >= 810f && long >= 1080f -> PadGrid(148f, 124f, 59f, 8f)
    long >= 1133f || short < 768f -> PadGrid(140f, 120f, 62f, 4f)
    else -> PadGrid(140f, 120f, 60f, 8f)
}

/** SBFloatingDockView.getMetrics fits one common scale across all icon lists. */
internal class IosFloatingDock(
    private val width: Float,
    private val center: Float,
    private val bottom: Float,
    private val unit: Float,
    private val reference: Float,
    private val first: Int,
    private val trailing: Int,
    private val groups: Boolean,
    private val pinned: Int,
) {
    val empty = pinned - first + trailing == 0
    private val count = (pinned - first + trailing).coerceAtLeast(1)
    private val divider = groups && pinned > first
    private val line = if (divider) unit else 0f
    private val gaps = count + 1 + if (divider) 1 else 0
    private val spacing = floor(reference * .28742515f * 2f) / 2f
    private val usable = (width - 16f * unit - line).coerceAtLeast(1f)
    val icon = min(reference * unit, floorToScale(usable / (count + gaps * spacing / reference))).coerceAtLeast(1f)
    val padding = floorToScale(icon * spacing / reference)
    private val span = count * icon + gaps * padding + line
    private val left = (center - span * .5f).roundToInt().toFloat()
    private val base = bottom - 8f * unit
    val rect = Rect(left, base - icon - 2f * padding, left + span, base)
    val radius = icon * IOS_ICON_CORNER_RATIO + padding
    val shadowRadius = floorToScale(22.5f * icon / reference)
    val shadowOffset = (3f * icon / reference * 2f / unit).roundToInt() * unit / 2f
    // translationFromFullyPresentedFrame includes the top shadow outset.
    val hiddenTranslation = bottom - rect.top + shadowRadius - shadowOffset
    val lastIcon: Rect get() {
        val right = rect.right - padding
        return Rect(right - icon, rect.top + padding, right, rect.bottom - padding)
    }

    private fun floorToScale(px: Float) = floor(px * 2f / unit) * unit / 2f

    fun forCount(count: Int) = if (count == pinned) this else
        IosFloatingDock(width, center, bottom, unit, reference, first, trailing, groups, count)

    fun iconX(index: Int): Float {
        val extra = if (divider && index >= pinned) padding + line else 0f
        return left + padding + icon * .5f + (index - first) * (icon + padding) + extra
    }
}

internal fun iosPadMetrics(
    width: Float,
    height: Float,
    unit: Float,
    status: Int,
    grid: Grid,
    largeIcons: Boolean,
    center: Float,
    dockBottom: Float,
    pinned: Int,
    first: Int,
    trailing: Int,
    divider: Boolean,
): IosDesktopMetrics {
    val profile = padGrid(minOf(width, height) / unit, maxOf(width, height) / unit, width > height)
    val large = profile.widget >= 160f && grid.dockCapacity == 26
    val iconDp = if (largeIcons) (if (large) 83.5f else 76f) else 68f
    val pitch = profile.pitch
    val stepY = when (profile.widget) {
        188f -> 224f
        160f -> 196f
        else -> pitch - profile.verticalTrim / (grid.rows - 1)
    }
    // Keep the list centered in its own split stage. Reduce all dimensions together
    // when a window cannot contain the smallest reference grid and its caption lanes.
    val spanY = stepY * (grid.rows - 1) + profile.widget
    val scale = minOf(unit, width / (pitch * (grid.columns - 1) + profile.widget + 32f),
        (height - status) / (spanY + 40f + iconDp * 1.575f + 8f)).coerceAtLeast(.01f)
    val dock = IosFloatingDock(width, center, dockBottom, scale, iconDp, first, trailing, divider, pinned)
    val cell = pitch * scale
    val row = stepY * scale
    val side = profile.widget * scale
    val icon = (iconDp * scale).roundToInt().coerceAtLeast(1).toFloat()
    val desired = height / 2f - profile.lift * scale
    val minimum = status + spanY * scale * .5f
    val maximum = height - (iconDp * 1.575f + 48f + spanY * .5f) * scale
    val centerY = desired.coerceIn(minimum, maxOf(minimum, maximum))
    val top = centerY - row * grid.rows * .5f
    val lastWidgetBottom = centerY + spanY * scale * .5f
    val label = (if (large) 14f else 12f) * scale
    return IosDesktopMetrics(
        iconSize = icon,
        cellWidth = cell,
        rowHeight = row,
        gridLeft = center - cell * grid.columns * .5f,
        gridTop = top,
        dockRect = dock.rect,
        dockCornerRadius = dock.radius,
        dockInnerPadding = dock.padding,
        indicatorCenterY = (lastWidgetBottom + height - (dockBottom - dock.rect.top)) * .5f,
        labelSizePx = label,
        labelGapPx = label / 3f,
        firstIconTop = top + row * .5f + (34f - iconDp) * scale,
        widgetOvershoot = 0f,
        widgetSide = side,
        floatingDock = dock,
    )
}
