package com.miui.home.theme.ios

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.maxLengthTrim
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kyant.capsule.ContinuousRoundedRectangle
import com.miui.home.R
import com.miui.home.launcher.badgeKey
import com.miui.home.model.Catalog
import com.miui.home.model.HomeState
import com.miui.home.model.Item
import com.miui.home.model.ItemType
import com.miui.home.model.Preference
import com.miui.home.ui.AppIcon
import com.miui.home.ui.FolderDropZone
import com.miui.home.ui.FolderMotion
import com.miui.home.ui.FolderSlots
import com.miui.home.ui.Geometry
import com.miui.home.ui.IconLabel
import com.miui.home.ui.Interactions
import com.miui.home.ui.folderPreview
import com.miui.home.ui.itemBounds
import com.miui.home.ui.itemTitle
import com.miui.home.ui.rememberVisibleChildren
import com.miui.home.ui.shortcutPress
import com.miui.home.ui.workspaceRadius
import io.github.neoruaa.glasmio.glass.NavigationGlassMaterial
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioPageControl
import io.github.neoruaa.glasmio.ui.GlasmioPageControlBackgroundStyle
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * Compact 1x1 iOS 27.2 folder icon (`SBFolderIconImageView.applyGlass` +
 * `configureFolderIconConfiguration`: 3x3 mini-grid on Clear Liquid Glass).
 */
@Composable
internal fun IosFolderIcon(
    folder: Item,
    children: List<Item>,
    catalog: Catalog,
    width: Dp,
    height: Dp,
    modifier: Modifier = Modifier,
    interaction: Interactions? = null,
    badges: Map<String, Int> = emptyMap(),
    onOpen: () -> Unit,
) {
    val density = LocalDensity.current.density
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val side = minOf(width, height)
    val radius = side * IOS_ICON_CORNER_RATIO
    val miniCell = side * (10.25f / 64f)
    val miniGap = side * (2.75f / 64f)
    val gridSpan = miniCell * 3f + miniGap * 2f
    val padding = ((side - gridSpan) / 2f).coerceAtLeast(3.dp)
    if (interaction != null) {
        DisposableEffect(interaction, folder.id, children, width, height, density, rtl) {
            val cellPx = miniCell.value * density
            val gapPx = miniGap.value * density
            val startX = ((width.value - gridSpan.value) * 0.5f).coerceAtLeast(3f) * density
            val startY = ((height.value - gridSpan.value) * 0.5f).coerceAtLeast(3f) * density
            val widthPx = width.value * density
            val positions = buildMap {
                for (idx in 0 until minOf(9, children.size)) {
                    val col = idx % 3
                    val row = idx / 3
                    val rawX = startX + col * (cellPx + gapPx)
                    val x = if (rtl) widthPx - rawX - cellPx else rawX
                    val y = startY + row * (cellPx + gapPx)
                    put(children[idx].id, Rect(x, y, x + cellPx, y + cellPx))
                }
            }
            interaction.folderPreviews[folder.id] = positions
            onDispose { interaction.folderPreviews.remove(folder.id, positions) }
        }
    }
    val totalBadges = remember(children, badges, catalog) {
        if (badges.isEmpty()) 0 else children.mapNotNull { catalog.resolve(it) }
            .distinctBy { it.packageName to it.key.profile }
            .sumOf { badges[badgeKey(it.packageName, it.key.profile)]?.coerceAtMost(1000) ?: 0 }
    }
    val iconShape = remember(radius) { ContinuousRoundedRectangle(radius) }
    Box(modifier.size(width, height)) {
        IosGlassChrome(
            modifier = Modifier.fillMaxSize(),
            shape = iconShape,
            material = NavigationGlassMaterial.Clear,
            onClick = onOpen,
        ) {
            Column(
                modifier = Modifier.padding(padding),
                verticalArrangement = Arrangement.spacedBy(miniGap),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                for (row in 0 until 3) {
                    Row(horizontalArrangement = Arrangement.spacedBy(miniGap)) {
                        for (col in 0 until 3) {
                            val idx = row * 3 + col
                            val child = children.getOrNull(idx)
                            if (child != null) {
                                AppIcon(catalog.resolve(child), miniCell, item = child, dynamic = false)
                            } else {
                                Spacer(Modifier.size(miniCell))
                            }
                        }
                    }
                }
            }
        }
        if (totalBadges > 0) IosNotificationBadge(totalBadges, side)
    }
}

/**
 * Expanded iOS 27.2 `SBFloatyFolderView` (`0x1f8a0d1e8`, `SBFolderBackgroundView.updateGlass`):
 * - Continuous width / height / corner-radius morph of the Clear Liquid Glass card (NO non-uniform
 *   stretch and NO alpha fade discontinuity at close; `alpha = 1f` throughout `0..1`)
 * - Icons travel individually with strictly uniform scale (`scaleX == scaleY`) between their exact
 *   closed folder preview slots and expanded 3x3 grid cells with ZERO inner clip (only the outer
 *   continuously morphing glass container clips them, both during open/close flight and page swipes)
 * - Page indicator centered inside the bottom `pageControlAreaHeight` strip of the folder card
 * - Centered `34 sp` editable folder title above the expanded card
 */
@Composable
internal fun IosFolderSurface(
    ui: Interactions,
    folder: Item,
    state: HomeState,
    catalog: Catalog,
    metrics: Geometry,
    motion: FolderMotion,
) {
    val children = rememberVisibleChildren(state, catalog, folder.id)
    val ordered = folderPreview(folder, children, catalog)
    val badges by ui.home.badges.collectAsStateWithLifecycle()
    val downloads by ui.home.downloads.collectAsStateWithLifecycle()
    val closing = folder.id != ui.folderId
    val density = metrics.density
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    val source = remember(folder.id, metrics.size) {
        val slot = if (ui.editing) null else ui.workspaceBounds(folder)
        (slot ?: ui.bounds[folder.id])?.takeIf { !it.isEmpty }
            ?: metrics.desktopBounds(folder, metrics.showLabel(folder))
    }
    val sourceWidthDp = (source.width / density).dp
    val sourceHeightDp = (source.height / density).dp
    val sourceRadiusDp = workspaceRadius(folder, sourceWidthDp, sourceHeightDp)

    val screenW = metrics.size.width / density
    val cardWidthDp = (screenW - 44f).coerceIn(308f, 366f).dp
    val cardHeightDp = (cardWidthDp.value * 1.06f).dp
    val pageControlStripDp = 28.dp
    val horizontalPadDp = 20.dp
    val topPadDp = 20.dp
    val gridWidthDp = cardWidthDp - horizontalPadDp * 2
    val gridHeightDp = cardHeightDp - topPadDp - pageControlStripDp
    val cellWidthDp = gridWidthDp / 3f
    val cellHeightDp = gridHeightDp / 3f
    val desktopIconDp = (metrics.icon / density).dp
    val iconDp = minOf(desktopIconDp, cellWidthDp * 0.72f, (cellHeightDp - 24.dp).coerceAtLeast(44.dp))
    val iconTopOffsetDp = ((cellHeightDp - iconDp - 20.dp) * 0.5f).coerceAtLeast(2.dp)
    val iconPx = iconDp.value * density
    val iconTopOffsetPx = iconTopOffsetDp.value * density
    val cellWidthPx = cellWidthDp.value * density
    val cellHeightPx = cellHeightDp.value * density
    val horizontalPadPx = horizontalPadDp.value * density
    val topPadPx = topPadDp.value * density
    val rowHeightPx = cellHeightPx

    val zone = remember(folder.id, children, rowHeightPx, rtl) {
        FolderDropZone(folder.id, columns = 3, rowHeight = rowHeightPx, children = children, rtl = rtl, iconInset = 0f)
    }
    DisposableEffect(ui, zone) {
        ui.folderZone = zone
        onDispose { if (ui.folderZone === zone) ui.folderZone = null }
    }

    // Exact closed preview icon slots (in screen px) for continuous uniform-scale icon flight.
    val closedSlotRects = remember(folder.type, source, children.size, metrics.unit, metrics.tablet, metrics.icon, density, rtl) {
        if (folder.type == ItemType.FOLDER) {
            val sidePx = minOf(source.width, source.height)
            val miniCell = sidePx * (10.25f / 64f)
            val miniGap = sidePx * (2.75f / 64f)
            val span = miniCell * 3f + miniGap * 2f
            val startX = ((source.width - span) * 0.5f).coerceAtLeast(3f * density)
            val startY = ((source.height - span) * 0.5f).coerceAtLeast(3f * density)
            List(9) { idx ->
                val col = idx % 3
                val row = idx / 3
                val rawX = startX + col * (miniCell + miniGap)
                val x = if (rtl) source.right - rawX - miniCell else source.left + rawX
                val y = source.top + startY + row * (miniCell + miniGap)
                Rect(x, y, x + miniCell, y + miniCell)
            }
        } else {
            val slots = FolderSlots(
                folder.type, source.width, source.height, children.size,
                metrics.unit, metrics.tablet, metrics.icon,
            )
            List(slots.visible) { idx ->
                val local = slots.icon(idx)
                val x = if (rtl) source.right - local.right else source.left + local.left
                Rect(x, source.top + local.top, x + local.width, source.top + local.bottom)
            }
        }
    }
    val previewIdToSlot = remember(ordered, closedSlotRects) {
        buildMap {
            ordered.forEachIndexed { idx, child ->
                if (idx < closedSlotRects.size) put(child.id, closedSlotRects[idx])
            }
        }
    }
    val fallbackSlot = closedSlotRects.lastOrNull() ?: source

    val pages = remember(children) {
        if (children.isEmpty()) listOf(emptyList()) else children.chunked(9)
    }
    val pageCount = pages.size
    var currentPage by remember(folder.id) { mutableIntStateOf(0) }
    var pagePosition by remember(folder.id) { mutableFloatStateOf(0f) }
    var pageAnimJob by remember(folder.id) { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()
    DisposableEffect(folder.id) { onDispose { pageAnimJob?.cancel() } }
    fun animateToPage(dest: Int) {
        val target = dest.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
        currentPage = target
        pageAnimJob?.cancel()
        pageAnimJob = scope.launch {
            animate(pagePosition, target.toFloat(), animationSpec = spring(dampingRatio = 0.90f, stiffness = 420f)) { v, _ ->
                pagePosition = v
            }
        }
    }
    LaunchedEffect(pageCount) {
        val clamped = currentPage.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
        if (clamped != currentPage) {
            currentPage = clamped
            pageAnimJob?.cancel()
            pagePosition = clamped.toFloat()
        }
    }
    val title = itemTitle(folder)

    val cardCenterX = metrics.size.width * 0.5f
    val cardCenterY = metrics.size.height * 0.5f
    val cardWidthPx = cardWidthDp.value * density
    val cardHeightPx = cardHeightDp.value * density
    val expandedLeftPx = cardCenterX - cardWidthPx * 0.5f
    val expandedTopPx = cardCenterY - cardHeightPx * 0.5f

    // Direct suspend snapTo inside awaitEachGesture avoids per-move coroutine allocation.
    val pageScrollInput = if (!closing && pageCount > 1) {
        Modifier.pointerInput(folder.id, pageCount, cardWidthPx, rtl) {
            val lastIndex = (pageCount - 1).toFloat()
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val tracker = VelocityTracker()
                var dragging = false
                var lastX = down.position.x
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (event.changes.size > 1) break
                    val dx = change.position.x - down.position.x
                    val dy = change.position.y - down.position.y
                    if (!dragging) {
                        if (!change.pressed) break
                        if (abs(dx) >= viewConfiguration.touchSlop && abs(dx) > abs(dy)) {
                            dragging = true
                            lastX = change.position.x
                            pageAnimJob?.cancel()
                        } else if (abs(dy) >= viewConfiguration.touchSlop) {
                            break
                        } else {
                            continue
                        }
                    }
                    val stepPx = change.position.x - lastX
                    lastX = change.position.x
                    tracker.addPosition(change.uptimeMillis, change.position)
                    if (stepPx != 0f) {
                        val delta = (if (rtl) stepPx else -stepPx) / cardWidthPx.coerceAtLeast(1f)
                        val cur = pagePosition
                        val resisted = if ((cur <= 0f && delta < 0f) || (cur >= lastIndex && delta > 0f)) {
                            delta * 0.30f
                        } else delta
                        pagePosition = (cur + resisted).coerceIn(-0.28f, lastIndex + 0.28f)
                    }
                    change.consume()
                    if (!change.pressed) break
                }
                if (dragging) {
                    val velocityPx = tracker.calculateVelocity().x
                    val signedVel = if (rtl) velocityPx else -velocityPx
                    val flingThreshold = 320f * density
                    val target = when {
                        signedVel > flingThreshold -> (currentPage + 1).coerceAtMost(pageCount - 1)
                        signedVel < -flingThreshold -> (currentPage - 1).coerceAtLeast(0)
                        else -> pagePosition.roundToInt().coerceIn(0, pageCount - 1)
                    }
                    animateToPage(target)
                }
            }
        }
    } else Modifier

    val visiblePageRange by remember(pageCount) {
        derivedStateOf {
            val pos = pagePosition
            val start = floor(pos - 0.1f).toInt().coerceAtLeast(0)
            val end = ceil(pos + 0.1f).toInt().coerceAtMost(pageCount - 1)
            start..end
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind {
                // `folderExpandedBackgroundHome.materialrecipe`: tintAlpha = 0.25, white = 0.157
                drawRect(Color(0xFF282828).copy(alpha = 0.25f * motion.backdrop.coerceIn(0f, 1f)))
            }
            .onPlaced { zone.surface = it }
            .clickable(interactionSource = null, indication = null) {
                val finish = zone.finishRename
                if (finish != null) finish() else ui.folderId = null
            },
    ) {
        // Centered 34 sp editable title positioned above the expanded folder card.
        IosFolderTitle(
            ui = ui,
            zone = zone,
            title = title,
            closing = closing,
            modifier = Modifier
                .align(Alignment.TopStart)
                .width(cardWidthDp)
                .offset {
                    val titleTop = (expandedTopPx - 58f * density).roundToInt()
                    IntOffset(expandedLeftPx.roundToInt(), titleTop)
                }
                .graphicsLayer {
                    val titleProgress = motion.titlePosition.coerceIn(0f, 1f)
                    alpha = motion.titleAlpha.coerceIn(0f, 1f)
                    translationY = (1f - titleProgress) * 18f * density
                },
        )

        // Isolate `motion.plate` reads inside `IosFolderMorphShell` so all 9 icons, labels,
        // and page controls NEVER recompose during open/close flight (draw-phase graphicsLayer only).
        IosFolderMorphShell(
            motion = motion,
            source = source,
            sourceWidthDp = sourceWidthDp,
            sourceHeightDp = sourceHeightDp,
            sourceRadiusDp = sourceRadiusDp,
            cardWidthDp = cardWidthDp,
            cardHeightDp = cardHeightDp,
            cardCenterX = cardCenterX,
            cardCenterY = cardCenterY,
            expandedLeftPx = expandedLeftPx,
            expandedTopPx = expandedTopPx,
            density = density,
            modifier = Modifier.align(Alignment.TopStart),
        ) {
            Column(modifier = Modifier.fillMaxSize().then(pageScrollInput)) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    pages.forEachIndexed { pageIndex, pageItems ->
                        if (pageIndex in visiblePageRange) {
                            val gridPlacement = if (pageIndex == currentPage) {
                                Modifier.onGloballyPositioned(zone::placeGrid)
                            } else Modifier
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        val shift = (pageIndex - pagePosition) * cardWidthPx
                                        translationX = if (rtl) -shift else shift
                                    }
                                    .padding(start = horizontalPadDp, end = horizontalPadDp, top = topPadDp)
                                    .then(gridPlacement),
                            ) {
                                for (row in 0 until 3) {
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxWidth(),
                                        verticalAlignment = Alignment.Top,
                                    ) {
                                        for (col in 0 until 3) {
                                            val cellIdx = row * 3 + col
                                            val item = pageItems.getOrNull(cellIdx)
                                            val cellCenterX = expandedLeftPx +
                                                horizontalPadPx +
                                                (if (rtl) 2.5f - col else col + 0.5f) * cellWidthPx
                                            val targetIconCenterY = expandedTopPx +
                                                topPadPx +
                                                row * cellHeightPx +
                                                iconTopOffsetPx +
                                                iconPx * 0.5f
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxHeight(),
                                                contentAlignment = Alignment.TopCenter,
                                            ) {
                                                if (item != null) {
                                                    val entry = remember(catalog, item) { catalog.resolve(item) }
                                                    val badge = if (state.enabled(Preference.BADGES) && entry != null) {
                                                        badges[badgeKey(entry.packageName, item.profile)] ?: 0
                                                    } else 0
                                                    val originRect = previewIdToSlot[item.id]
                                                    val hasDirectOrigin = pageIndex == 0 && originRect != null
                                                    val slot = when {
                                                        hasDirectOrigin -> originRect
                                                        pageIndex > 0 -> closedSlotRects.getOrElse(cellIdx) { fallbackSlot }
                                                        else -> fallbackSlot
                                                    }
                                                    val bounds = if (!closing) Modifier.itemBounds(ui, item) else Modifier
                                                    val tap = if (closing) Modifier else Modifier.shortcutPress(ui, item)
                                                        .semantics { onLongClick { ui.longPress(item); true } }
                                                    val jiggle = if (ui.editing && !closing) Modifier.iosJiggle(true, item.id) else Modifier
                                                    Column(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(start = 3.dp, end = 3.dp, top = iconTopOffsetDp)
                                                            .then(jiggle)
                                                            .graphicsLayer {
                                                                val p = motion.position(row, col).coerceIn(0f, 1f)
                                                                val remaining = 1f - p
                                                                translationX = (slot.center.x - cellCenterX) * remaining
                                                                translationY = (slot.center.y - targetIconCenterY) * remaining
                                                                val startScale = (slot.width / iconPx).coerceIn(0.18f, 1.25f)
                                                                val uniformScale = startScale + (1f - startScale) * p
                                                                transformOrigin = TransformOrigin(
                                                                    0.5f,
                                                                    (iconPx * 0.5f) / size.height.coerceAtLeast(1f),
                                                                )
                                                                scaleX = uniformScale
                                                                scaleY = uniformScale
                                                                alpha = if (hasDirectOrigin) 1f else motion.extraAlpha(cellIdx, col)
                                                            },
                                                        horizontalAlignment = Alignment.CenterHorizontally,
                                                    ) {
                                                        Box(Modifier.size(iconDp)) {
                                                            AppIcon(
                                                                entry = entry,
                                                                size = iconDp,
                                                                modifier = bounds.then(tap),
                                                                item = item,
                                                                badge = badge,
                                                                progress = downloads[entry?.packageName]?.percent,
                                                            )
                                                            if (ui.editing && !closing) {
                                                                IosEditRemoveBadge(
                                                                    modifier = Modifier.align(Alignment.TopStart).offset((-7).dp, (-7).dp),
                                                                ) { ui.remove(setOf(item.id)) }
                                                            }
                                                        }
                                                        Spacer(Modifier.height(5.dp))
                                                        IconLabel(
                                                            text = itemTitle(item, entry),
                                                            size = metrics.text,
                                                            modifier = Modifier.graphicsLayer {
                                                                alpha = motion.labelAlpha.coerceIn(0f, 1f)
                                                            },
                                                            color = Color.White,
                                                            newInstall = item.isNewInstall,
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                // `SBFloatyFolderView._layoutSubviews`: pageControl centered inside bottom strip of scalingView.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(pageControlStripDp)
                        .graphicsLayer { alpha = motion.titleAlpha.coerceIn(0f, 1f) },
                    contentAlignment = Alignment.Center,
                ) {
                    if (pageCount > 1) {
                        IosFolderPageDots(
                            pageCount = pageCount,
                            pagePosition = { pagePosition },
                            onPageChange = ::animateToPage,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun IosFolderMorphShell(
    motion: FolderMotion,
    source: Rect,
    sourceWidthDp: Dp,
    sourceHeightDp: Dp,
    sourceRadiusDp: Dp,
    cardWidthDp: Dp,
    cardHeightDp: Dp,
    cardCenterX: Float,
    cardCenterY: Float,
    expandedLeftPx: Float,
    expandedTopPx: Float,
    density: Float,
    modifier: Modifier = Modifier,
    interior: @Composable () -> Unit,
) {
    val plate = motion.plate.coerceIn(0f, 1f)
    val currentW = (sourceWidthDp.value + (cardWidthDp.value - sourceWidthDp.value) * plate).dp
    val currentH = (sourceHeightDp.value + (cardHeightDp.value - sourceHeightDp.value) * plate).dp
    val currentRadius = (sourceRadiusDp.value + (IOS_FOLDER_EXPANDED_RADIUS.value - sourceRadiusDp.value) * plate).dp
    val currentCenterX = source.center.x + (cardCenterX - source.center.x) * plate
    val currentCenterY = source.center.y + (cardCenterY - source.center.y) * plate
    val currentLeftPx = currentCenterX - currentW.value * density * 0.5f
    val currentTopPx = currentCenterY - currentH.value * density * 0.5f
    val morphShape = ContinuousRoundedRectangle(currentRadius)

    // Continuously morphing Clear Liquid Glass folder plate (alpha = 1f for seamless handoff).
    Box(
        modifier = modifier
            .offset { IntOffset(currentLeftPx.roundToInt(), currentTopPx.roundToInt()) }
            .size(currentW, currentH),
    ) {
        IosGlassChrome(
            modifier = Modifier
                .fillMaxSize()
                .clickable(interactionSource = null, indication = null) {},
            shape = morphShape,
            material = NavigationGlassMaterial.Clear,
        ) {}
    }

    // Clipped folder interior: ONLY this outer morphing glass shape clips icons.
    Box(
        modifier = modifier
            .offset { IntOffset(currentLeftPx.roundToInt(), currentTopPx.roundToInt()) }
            .size(currentW, currentH)
            .clip(morphShape),
    ) {
        Box(
            modifier = Modifier
                .wrapContentSize(Alignment.TopStart, unbounded = true)
                .offset {
                    IntOffset(
                        (expandedLeftPx - currentLeftPx).roundToInt(),
                        (expandedTopPx - currentTopPx).roundToInt(),
                    )
                }
                .requiredSize(cardWidthDp, cardHeightDp),
        ) {
            interior()
        }
    }
}

@Composable
private fun IosFolderPageDots(
    pageCount: Int,
    pagePosition: () -> Float,
    onPageChange: (Int) -> Unit,
) {
    val clamped = pagePosition().coerceIn(0f, (pageCount - 1).toFloat())
    val base = clamped.toInt().coerceIn(0, pageCount - 1)
    GlasmioPageControl(
        numberOfPages = pageCount,
        currentPage = base,
        pageOffset = clamped - base,
        onPageChange = onPageChange,
        backgroundStyle = GlasmioPageControlBackgroundStyle.Minimal,
        currentPageIndicatorTintColor = Color.White,
        pageIndicatorTintColor = Color.White.copy(alpha = 0.36f),
    )
}

@Composable
private fun IosFolderTitle(
    ui: Interactions,
    zone: FolderDropZone,
    title: String,
    closing: Boolean,
    modifier: Modifier = Modifier,
) {
    val input = rememberTextFieldState(title)
    val focus = LocalFocusManager.current
    val requester = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    val textStyle = TextStyle(
        fontSize = 34.sp,
        fontWeight = FontWeight.Medium,
        color = Color.White,
        textAlign = TextAlign.Center,
    )
    if (!ui.editing || closing) {
        Text(
            text = title,
            style = textStyle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = modifier,
        )
        return
    }
    Row(
        modifier = modifier
            .background(Color.White.copy(alpha = if (focused) 0.18f else 0.12f), ContinuousRoundedRectangle(14.dp))
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicTextField(
            state = input,
            modifier = Modifier
                .weight(1f)
                .focusRequester(requester)
                .onFocusChanged { status ->
                    focused = status.isFocused
                    if (status.isFocused) {
                        zone.finishRename = { focus.clearFocus() }
                    } else if (zone.finishRename != null) {
                        zone.finishRename = null
                        val next = input.text.toString().trim()
                        if (next.isBlank()) input.edit { replace(0, length, title) }
                        else if (next != title) ui.layout { it.rename(zone.folder, next) }
                    }
                },
            textStyle = textStyle,
            cursorBrush = SolidColor(Color(0xFF0A84FF)),
            lineLimits = TextFieldLineLimits.SingleLine,
            inputTransformation = InputTransformation.maxLengthTrim(80),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            onKeyboardAction = { focus.clearFocus() },
        )
        if (focused && input.text.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clickable { input.edit { replace(0, length, "") } },
                contentAlignment = Alignment.Center,
            ) {
                SfIcon(
                    systemName = "xmark.circle.fill",
                    contentDescription = stringResource(R.string.clear),
                    size = 18.dp,
                    tint = Color.White.copy(alpha = 0.7f),
                )
            }
        }
    }
}
