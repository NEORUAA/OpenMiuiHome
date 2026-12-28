package com.miui.home.theme.ios

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.maxLengthTrim
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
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
import kotlinx.coroutines.launch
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
    Box(modifier.size(width, height)) {
        IosGlassChrome(
            modifier = Modifier.fillMaxSize(),
            shape = ContinuousRoundedRectangle(radius),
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
 *   closed folder preview slots and expanded 3x3 grid cells
 * - Page indicator centered inside the bottom `pageControlAreaHeight` strip of the folder card
 * - Centered `34 sp` editable folder title `16 dp` above the expanded card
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
        ui.bounds[folder.id]?.takeIf { !it.isEmpty } ?: metrics.desktopBounds(folder, metrics.showLabel(folder))
    }
    val sourceWidthDp = (source.width / density).dp
    val sourceHeightDp = (source.height / density).dp
    val sourceRadiusDp = workspaceRadius(folder, sourceWidthDp, sourceHeightDp)

    val screenW = metrics.size.width / density
    val screenH = metrics.size.height / density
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
    val iconPx = iconDp.value * density
    val rowHeightPx = cellHeightDp.value * density

    val zone = remember(folder.id, children, rowHeightPx, rtl) {
        FolderDropZone(folder.id, columns = 3, rowHeight = rowHeightPx, children = children, rtl = rtl, iconInset = 0f)
    }
    DisposableEffect(ui, zone) {
        ui.folderZone = zone
        onDispose { if (ui.folderZone === zone) ui.folderZone = null }
    }

    // Exact closed preview icon slots (in screen px) for continuous uniform-scale icon flight.
    val closedSlotRects = remember(folder.type, source, children.size, metrics.unit, metrics.tablet, metrics.icon, rtl) {
        if (folder.type == ItemType.FOLDER) {
            val sidePx = minOf(source.width, source.height)
            val miniCell = sidePx * (10.25f / 64f)
            val miniGap = sidePx * (2.75f / 64f)
            val span = miniCell * 3f + miniGap * 2f
            val startX = (source.width - span) * 0.5f
            val startY = (source.height - span) * 0.5f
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
    val pager = rememberPagerState(initialPage = 0) { pages.size }
    val scope = rememberCoroutineScope()
    val title = itemTitle(folder)

    // Continuous morph progress (0 = exact closed folder on desktop, 1 = expanded floaty folder).
    val plate = motion.plate.coerceIn(0f, 1f)
    val cardCenterX = metrics.size.width * 0.5f
    val cardCenterY = metrics.size.height * 0.5f
    val cardWidthPx = cardWidthDp.value * density
    val cardHeightPx = cardHeightDp.value * density
    val expandedLeftPx = cardCenterX - cardWidthPx * 0.5f
    val expandedTopPx = cardCenterY - cardHeightPx * 0.5f

    val currentW = (sourceWidthDp.value + (cardWidthDp.value - sourceWidthDp.value) * plate).dp
    val currentH = (sourceHeightDp.value + (cardHeightDp.value - sourceHeightDp.value) * plate).dp
    val currentRadius = (sourceRadiusDp.value + (IOS_FOLDER_EXPANDED_RADIUS.value - sourceRadiusDp.value) * plate).dp
    val currentCenterX = source.center.x + (cardCenterX - source.center.x) * plate
    val currentCenterY = source.center.y + (cardCenterY - source.center.y) * plate
    val currentLeftPx = currentCenterX - currentW.value * density * 0.5f
    val currentTopPx = currentCenterY - currentH.value * density * 0.5f
    val morphShape = ContinuousRoundedRectangle(currentRadius)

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
        // Centered 34 sp editable title positioned 16 dp above the expanded folder card.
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

        // Continuously morphing Clear Liquid Glass folder plate (alpha = 1f for seamless handoff).
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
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

        // Clipped folder interior: icons fly with strictly uniform scale (never stretched).
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .offset { IntOffset(currentLeftPx.roundToInt(), currentTopPx.roundToInt()) }
                .size(currentW, currentH)
                .clip(morphShape),
        ) {
            Box(
                modifier = Modifier
                    .size(cardWidthDp, cardHeightDp)
                    .offset {
                        IntOffset(
                            (expandedLeftPx - currentLeftPx).roundToInt(),
                            (expandedTopPx - currentTopPx).roundToInt(),
                        )
                    },
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    HorizontalPager(
                        state = pager,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(start = horizontalPadDp, end = horizontalPadDp, top = topPadDp)
                            .onGloballyPositioned(zone::placeGrid),
                    ) { pageIndex ->
                        val pageItems = pages[pageIndex]
                        Column(modifier = Modifier.fillMaxSize()) {
                            for (row in 0 until 3) {
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    for (col in 0 until 3) {
                                        val item = pageItems.getOrNull(row * 3 + col)
                                        val cellCenterX = expandedLeftPx +
                                            horizontalPadDp.value * density +
                                            (if (rtl) 2 - col else col + 0.5f - (if (rtl) 0.5f else 0f)).let {
                                                (if (rtl) 2.5f - col else col + 0.5f) * cellWidthDp.value * density
                                            }
                                        val cellCenterY = expandedTopPx +
                                            topPadDp.value * density +
                                            (row + 0.5f) * cellHeightDp.value * density
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight(),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            if (item != null) {
                                                val entry = remember(catalog, item) { catalog.resolve(item) }
                                                val badge = if (state.enabled(Preference.BADGES) && entry != null) {
                                                    badges[badgeKey(entry.packageName, item.profile)] ?: 0
                                                } else 0
                                                val originRect = previewIdToSlot[item.id]
                                                val hasDirectOrigin = pageIndex == 0 && originRect != null
                                                val slot = originRect ?: fallbackSlot
                                                val bounds = if (!closing) Modifier.itemBounds(ui, item) else Modifier
                                                val tap = if (closing) Modifier else Modifier.shortcutPress(ui, item)
                                                    .semantics { onLongClick { ui.longPress(item); true } }
                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 3.dp)
                                                        .iosJiggle(ui.editing && !closing, item.id)
                                                        .graphicsLayer {
                                                            val p = motion.position(row, col).coerceIn(0f, 1f)
                                                            val remaining = 1f - p
                                                            val iconTargetCenterY = cellCenterY - 10f * density
                                                            translationX = (slot.center.x - cellCenterX) * remaining
                                                            translationY = (slot.center.y - iconTargetCenterY) * remaining
                                                            val startScale = (slot.width / iconPx).coerceIn(0.18f, 1.25f)
                                                            val uniformScale = startScale + (1f - startScale) * p
                                                            transformOrigin = TransformOrigin(0.5f, (iconPx * 0.5f) / size.height.coerceAtLeast(1f))
                                                            scaleX = uniformScale
                                                            scaleY = uniformScale
                                                            alpha = if (hasDirectOrigin) 1f else motion.extraAlpha(row * 3 + col, col)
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
                    // `SBFloatyFolderView._layoutSubviews`: pageControl centered inside bottom strip of scalingView.
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(pageControlStripDp)
                            .graphicsLayer { alpha = motion.titleAlpha.coerceIn(0f, 1f) },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (pages.size > 1) {
                            GlasmioPageControl(
                                numberOfPages = pages.size,
                                currentPage = pager.currentPage,
                                pageOffset = pager.currentPageOffsetFraction,
                                onPageChange = { target -> scope.launch { pager.animateScrollToPage(target) } },
                                backgroundStyle = GlasmioPageControlBackgroundStyle.Minimal,
                                currentPageIndicatorTintColor = Color.White,
                                pageIndicatorTintColor = Color.White.copy(alpha = 0.36f),
                            )
                        }
                    }
                }
            }
        }
    }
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
