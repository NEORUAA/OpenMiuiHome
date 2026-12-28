package com.miui.home.theme.ios

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.kyant.capsule.ContinuousCapsule
import com.kyant.capsule.ContinuousRoundedRectangle
import com.miui.home.R
import com.miui.home.model.Item
import com.miui.home.ui.Interactions
import com.miui.home.ui.LocalHomeInk
import com.miui.home.ui.StackWidgetContent
import com.miui.home.ui.at
import com.miui.home.widget.Weather
import io.github.neoruaa.glasmio.glass.NavigationGlassMaterial
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

/**
 * Pure iOS 27.2 `SBHWidgetStackViewController._updateWidgetViewsWithAnimationUpdateMode:` scale law:
 * - Minimum travel scale: `1.0 - 46.0 / widthPt` (`0x1f8788938`)
 * - Linear interpolation by normalized vertical travel distance `abs(dy) / heightPt` (`0x1f8788c9c`)
 * - Tracking appearance inset: `1.0 - 6.0 / widthPt` (`0x1f8788994`, `0x1f8788cc0`)
 */
internal fun iosStackWidgetScale(
    widgetWidthDp: Float,
    widgetHeightDp: Float,
    distanceFromCenterDp: Float,
    tracking: Boolean,
): Float {
    val safeWidth = widgetWidthDp.coerceAtLeast(60f)
    val safeHeight = widgetHeightDp.coerceAtLeast(1f)
    val minScale = (1f - 46f / safeWidth).coerceIn(0.55f, 0.96f)
    val norm = (abs(distanceFromCenterDp) / safeHeight).coerceIn(0f, 1f)
    val baseScale = (1f + (minScale - 1f) * norm).coerceIn(minScale, 1f)
    val trackingInset = if (tracking) (1f - 6f / safeWidth).coerceIn(0.90f, 1f) else 1f
    return baseScale * trackingInset
}

/**
 * iOS 27.2 Widget Stack (`SBHWidgetStackViewController`, `SBHWidgetSettings`):
 * - Continuous rounded-rect clip (`min(w, h) * 0.17`) with Glasmio Liquid Glass base
 * - Vertical cyclic paging scroll with per-frame `iosStackWidgetScale` breathing & 0.75 overlap alpha
 * - Trailing vertical `GlasmioPageControl` scaled at 0.65 (`stackPageControlScale = 0.65`),
 *   flashing on appearance and auto-hiding after 800 ms (`_restartPageControlTimer = 0.8 s`)
 */
@Composable
internal fun IosWidgetStack(
    ui: Interactions,
    stack: Item,
    front: Item,
    width: Dp,
    height: Dp,
    now: LocalDateTime,
    weather: Weather?,
    modifier: Modifier,
) {
    val members = ui.launcherState.workspace.children(stack.id)
    if (ui.stackPanel?.id == stack.id) return
    if (members.isEmpty()) return
    val shape = remember(width, height) { ContinuousRoundedRectangle(minOf(width, height) * IOS_WIDGET_CORNER_RATIO) }
    if (members.size == 1) {
        Box(Modifier.at(ui.geometry.cellBounds(stack), ui.geometry)) {
            IosGlassChrome(
                modifier = modifier,
                shape = shape,
                material = NavigationGlassMaterial.Clear,
            ) {
                Box(Modifier.fillMaxSize().clip(shape)) {
                    StackWidgetContent(ui, members.first(), width, height, now, weather)
                }
            }
        }
        return
    }

    val ids = remember(members) { members.map { it.id } }
    var activeId by remember(stack.id, ids) { mutableLongStateOf(front.id.takeIf { it in ids } ?: ids.first()) }
    LaunchedEffect(front.id) {
        if (front.id in ids) activeId = front.id
    }
    val activeIndex = ids.indexOf(activeId).coerceAtLeast(0)

    val scope = rememberCoroutineScope()
    var scrollOffset by remember(stack.id) { mutableFloatStateOf(0f) }
    var scrollJob by remember(stack.id) { mutableStateOf<Job?>(null) }
    var tracking by remember(stack.id) { mutableStateOf(false) }
    var pageControlVisible by remember(stack.id) { mutableStateOf(false) }
    var hideJob by remember(stack.id) { mutableStateOf<Job?>(null) }
    var flashTick by remember(stack.id) { mutableIntStateOf(0) }
    DisposableEffect(stack.id) {
        onDispose {
            scrollJob?.cancel()
            hideJob?.cancel()
        }
    }

    fun flashPageControl() {
        pageControlVisible = true
        hideJob?.cancel()
        hideJob = scope.launch {
            // Exact iOS 27.2 `_restartPageControlTimer`: 0.8 seconds
            delay(800L)
            if (!tracking) pageControlVisible = false
        }
    }

    val pageActive = ui.activePage == stack.cell.screen
    LaunchedEffect(pageActive, ids, flashTick) {
        if (pageActive) flashPageControl()
    }

    val cardHeightPx = (height.value * ui.geometry.density).coerceAtLeast(1f)
    val unit = ui.geometry.unit

    fun commitStep(step: Int, velocityY: Float) {
        scrollJob?.cancel()
        scrollJob = scope.launch {
            if (step != 0) {
                val targetY = -step * cardHeightPx
                animate(
                    initialValue = scrollOffset,
                    targetValue = targetY,
                    initialVelocity = velocityY,
                    animationSpec = spring(dampingRatio = 0.88f, stiffness = 420f),
                ) { v, _ -> scrollOffset = v }
                val nextIndex = (activeIndex + step).mod(ids.size)
                val nextId = ids[nextIndex]
                activeId = nextId
                scrollOffset = 0f
                ui.home.edit { it.selectStackWidget(stack.id, nextId) }
            } else {
                animate(
                    initialValue = scrollOffset,
                    targetValue = 0f,
                    initialVelocity = velocityY,
                    animationSpec = spring(dampingRatio = 0.845f, stiffness = 340f),
                ) { v, _ -> scrollOffset = v }
            }
            flashPageControl()
        }
    }

    val dragModifier = Modifier.pointerInput(stack.id, ids, ui.editing, ui.menu?.id, cardHeightPx, unit) {
        if (ui.editing || ui.menu != null) return@pointerInput
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (ui.inModal || ui.showingDrawer || ui.folderId != null) return@awaitEachGesture
            val tracker = VelocityTracker()
            val slop = 14f * unit
            var started = false
            var startY = down.position.y
            var released = false
            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val touch = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (touch.isConsumed || event.changes.size > 1) break
                    val dx = touch.position.x - down.position.x
                    val dy = touch.position.y - down.position.y
                    if (!started) {
                        if (!touch.pressed || abs(dx) > maxOf(abs(dy), viewConfiguration.touchSlop)) break
                        if (abs(dy) >= slop) {
                            started = true
                            tracking = true
                            pageControlVisible = true
                            hideJob?.cancel()
                            scrollJob?.cancel()
                            startY = touch.position.y - scrollOffset
                        } else {
                            continue
                        }
                    }
                    tracker.addPosition(touch.uptimeMillis, touch.position)
                    touch.consume()
                    val nextOffset = (touch.position.y - startY).coerceIn(-cardHeightPx, cardHeightPx)
                    scrollOffset = nextOffset
                    if (!touch.pressed) {
                        val vy = tracker.calculateVelocity().y
                        val threshold = cardHeightPx * 0.34f
                        val step = when {
                            abs(nextOffset) >= threshold -> -sign(nextOffset).toInt()
                            abs(vy) >= 750f * unit && abs(nextOffset) >= 12f * unit -> -sign(vy).toInt()
                            else -> 0
                        }
                        tracking = false
                        released = true
                        commitStep(step, vy)
                        break
                    }
                }
            } finally {
                if (started && !released) {
                    tracking = false
                    commitStep(0, 0f)
                }
            }
        }
    }

    val nextAction = stringResource(R.string.next_widget)
    val prevAction = stringResource(R.string.previous_widget)
    val expandAction = stringResource(R.string.expand_stack)
    val pageControlAlpha by animateFloatAsState(
        targetValue = if (pageControlVisible || ui.editing) 1f else 0f,
        animationSpec = tween(durationMillis = if (pageControlVisible) 180 else 280),
        label = "iOS stack page control alpha",
    )

    val showNeighbor by remember(ids, activeIndex) {
        derivedStateOf {
            val off = scrollOffset
            val step = if (off < 0f) 1 else -1
            abs(off) > 0.5f && (activeIndex + step).mod(ids.size) != activeIndex
        }
    }
    val neighborStep by remember(ids) {
        derivedStateOf { if (scrollOffset < 0f) 1 else -1 }
    }
    val neighborIndex = (activeIndex + neighborStep).mod(ids.size)
    val density = ui.geometry.density

    val cell = ui.geometry.cellBounds(stack)
    Box(
        modifier = Modifier
            .at(cell, ui.geometry)
            .zIndex(if (tracking) 2f else 0.01f)
            .then(dragModifier)
            .semantics {
                customActions = listOf(
                    CustomAccessibilityAction(nextAction) { commitStep(1, 0f); true },
                    CustomAccessibilityAction(prevAction) { commitStep(-1, 0f); true },
                    CustomAccessibilityAction(expandAction) { ui.showStack(stack, true); true },
                )
            },
    ) {
        Box(modifier) {
            IosGlassChrome(
                modifier = Modifier.fillMaxSize(),
                shape = shape,
                material = NavigationGlassMaterial.Clear,
            ) {
                Box(Modifier.fillMaxSize().clip(shape)) {
                    // Incoming adjacent widget during vertical swipe: reads scrollOffset only in graphicsLayer.
                    if (showNeighbor) {
                        val neighbor = members[neighborIndex]
                        key(neighbor.id) {
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        val off = scrollOffset
                                        val step = if (off < 0f) 1 else -1
                                        val centerOff = off + step * cardHeightPx
                                        val s = iosStackWidgetScale(
                                            widgetWidthDp = width.value,
                                            widgetHeightDp = height.value,
                                            distanceFromCenterDp = centerOff / density,
                                            tracking = tracking,
                                        )
                                        val travelFrac = (abs(off) / cardHeightPx).coerceIn(0f, 1f)
                                        translationY = centerOff
                                        scaleX = s
                                        scaleY = s
                                        alpha = 0.75f + 0.25f * travelFrac
                                    }
                                    .clip(shape),
                            ) {
                                StackWidgetContent(ui, neighbor, width, height, now, weather, visible = true)
                            }
                        }
                    }

                    // Active front widget: reads scrollOffset only in graphicsLayer (zero recompositions on drag).
                    val current = members[activeIndex]
                    key(current.id) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    val off = scrollOffset
                                    val s = iosStackWidgetScale(
                                        widgetWidthDp = width.value,
                                        widgetHeightDp = height.value,
                                        distanceFromCenterDp = off / density,
                                        tracking = tracking,
                                    )
                                    val travelFrac = (abs(off) / cardHeightPx).coerceIn(0f, 1f)
                                    translationY = off
                                    scaleX = s
                                    scaleY = s
                                    alpha = 1f - 0.25f * travelFrac
                                }
                                .clip(shape),
                        ) {
                            StackWidgetContent(ui, current, width, height, now, weather, visible = true)
                        }
                    }
                }
            }
        }

        // Trailing vertical iOS 27.2 Smart Stack indicator: bare floating vertical dots with no
        // glass capsule (`SBHWidgetStackViewController._updatePageControl`), placed outside
        // `captureWidget` so it is never clipped to the widget silhouette.
        if (pageControlAlpha > 0.01f) {
            val metrics = ui.geometry
            val widgetRect = metrics.desktopBounds(stack, metrics.showLabel(stack)).translate(-cell.topLeft)
            val dotSize = 5.5.dp
            val dotGap = 5.dp
            val visibleCount = members.size.coerceAtMost(8)
            val columnHeightPx = (visibleCount * dotSize.value + (visibleCount - 1) * dotGap.value) * density
            val columnWidthPx = dotSize.value * density
            val indicatorCenterX = minOf(
                widgetRect.right + 7f * density,
                metrics.size.width - cell.left - columnWidthPx * 0.5f - 4f * density,
            )
            Column(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (indicatorCenterX - columnWidthPx * 0.5f).roundToInt(),
                            (widgetRect.center.y - columnHeightPx * 0.5f).roundToInt(),
                        )
                    }
                    .graphicsLayer { alpha = pageControlAlpha },
                verticalArrangement = Arrangement.spacedBy(dotGap),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                repeat(visibleCount) { idx ->
                    val selected = idx == activeIndex.coerceIn(0, visibleCount - 1)
                    Box(
                        Modifier
                            .size(dotSize)
                            .shadow(if (selected) 2.dp else 1.dp, CircleShape, clip = false)
                            .background(
                                Color.White.copy(alpha = if (selected) 1f else 0.44f),
                                CircleShape,
                            ),
                    )
                }
            }
        }
    }
}
