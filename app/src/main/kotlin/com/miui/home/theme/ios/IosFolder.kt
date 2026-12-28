package com.miui.home.theme.ios

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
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
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kyant.capsule.ContinuousCapsule
import com.kyant.capsule.ContinuousRoundedRectangle
import com.miui.home.R
import com.miui.home.launcher.badgeKey
import com.miui.home.model.Catalog
import com.miui.home.model.HomeState
import com.miui.home.model.Item
import com.miui.home.model.Preference
import com.miui.home.ui.AppIcon
import com.miui.home.ui.FolderDropZone
import com.miui.home.ui.FolderMotion
import com.miui.home.ui.Geometry
import com.miui.home.ui.IconLabel
import com.miui.home.ui.Interactions
import com.miui.home.ui.LocalHomeInk
import com.miui.home.ui.itemBounds
import com.miui.home.ui.itemTitle
import com.miui.home.ui.rememberVisibleChildren
import com.miui.home.ui.shortcutPress
import io.github.neoruaa.glasmio.glass.NavigationGlassMaterial
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioPageControl
import io.github.neoruaa.glasmio.ui.GlasmioPageControlBackgroundStyle
import kotlinx.coroutines.launch

/**
 * Closed iOS 27.2 folder icon (`SBFolderIconImageView.applyGlass` +
 * `configureFolderIconConfiguration`: 3x3 mini-grid with 10.25/64 cell & 2.75/64 gap ratios).
 */
@Composable
internal fun IosFolderIcon(
    folder: Item,
    children: List<Item>,
    catalog: Catalog,
    width: Dp,
    height: Dp,
    modifier: Modifier = Modifier,
    badges: Map<String, Int> = emptyMap(),
    onOpen: () -> Unit,
) {
    val side = minOf(width, height)
    val radius = side * IOS_ICON_CORNER_RATIO
    val miniCell = side * (10.25f / 64f)
    val miniGap = side * (2.75f / 64f)
    val gridSpan = miniCell * 3f + miniGap * 2f
    val padding = ((side - gridSpan) / 2f).coerceAtLeast(3.dp)
    val totalBadges = remember(children, badges, catalog) {
        if (badges.isEmpty()) 0 else children.mapNotNull { catalog.resolve(it) }
            .distinctBy { it.packageName to it.key.profile }
            .sumOf { badges[badgeKey(it.packageName, it.key.profile)]?.coerceAtMost(1000) ?: 0 }
    }
    Box(modifier.size(width, height)) {
        IosGlassChrome(
            modifier = Modifier.fillMaxSize(),
            shape = ContinuousRoundedRectangle(radius),
            material = NavigationGlassMaterial.RegularSmall,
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
 * Expanded iOS 27.2 `SBFloatyFolderView`:
 * - Centered 34 pt editable folder title positioned 16 pt above the folder card
 * - Square Liquid Glass folder card with 38 pt continuous corner radius
 * - 3x3 horizontal paged app grid (9 icons per page) with bottom `GlasmioPageControl`
 * - Smooth spring zoom from the folder icon (`SBHFolderOpenSettings`: ζ = 1.0, response = 0.34 s)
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
    val badges by ui.home.badges.collectAsStateWithLifecycle()
    val downloads by ui.home.downloads.collectAsStateWithLifecycle()
    val closing = folder.id != ui.folderId
    val source = remember(folder.id, metrics.size) {
        ui.bounds[folder.id]?.takeIf { !it.isEmpty }
    }
    val screenW = metrics.size.width / metrics.density
    val cardSizeDp = (screenW * 0.84f).coerceIn(280f, 344f).dp
    val iconDp = (metrics.icon / metrics.density).dp
    val rowHeightPx = metrics.icon + metrics.caption + 12f * metrics.unit
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val zone = remember(folder.id, children, rowHeightPx, rtl) {
        FolderDropZone(folder.id, columns = 3, rowHeight = rowHeightPx, children = children, rtl = rtl, iconInset = 0f)
    }
    DisposableEffect(ui, zone) {
        ui.folderZone = zone
        onDispose { if (ui.folderZone === zone) ui.folderZone = null }
    }
    val pages = remember(children) {
        if (children.isEmpty()) listOf(emptyList()) else children.chunked(9)
    }
    val pager = rememberPagerState(initialPage = 0) { pages.size }
    val scope = rememberCoroutineScope()
    val title = itemTitle(folder)
    val progress = motion.plate.coerceIn(0f, 1f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind {
                // `folderExpandedBackgroundHome.materialrecipe` tint alpha = 0.25
                drawRect(Color(0xFF282828).copy(alpha = 0.25f * motion.backdrop.coerceIn(0f, 1f)))
            }
            .onPlaced { zone.surface = it }
            .clickable(interactionSource = null, indication = null) {
                val finish = zone.finishRename
                if (finish != null) finish() else ui.folderId = null
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.graphicsLayer {
                val scale = 0.28f + 0.72f * progress
                scaleX = scale
                scaleY = scale
                alpha = motion.labelAlpha.coerceIn(0f, 1f)
                if (source != null) {
                    val remaining = 1f - progress
                    translationX = (source.center.x - metrics.size.width * 0.5f) * remaining
                    translationY = (source.center.y - metrics.size.height * 0.5f) * remaining
                }
            },
        ) {
            IosFolderTitle(
                ui = ui,
                zone = zone,
                title = title,
                closing = closing,
                modifier = Modifier
                    .width(cardSizeDp)
                    .padding(bottom = 16.dp)
                    .graphicsLayer { alpha = motion.titleAlpha.coerceIn(0f, 1f) },
            )
            IosGlassChrome(
                modifier = Modifier
                    .size(cardSizeDp)
                    .clickable(interactionSource = null, indication = null) {},
                shape = ContinuousRoundedRectangle(IOS_FOLDER_EXPANDED_RADIUS),
                material = NavigationGlassMaterial.RegularLarge,
            ) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    HorizontalPager(
                        state = pager,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .onGloballyPositioned(zone::placeGrid),
                    ) { pageIndex ->
                        val pageItems = pages[pageIndex]
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            for (row in 0 until 3) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceEvenly,
                                ) {
                                    for (col in 0 until 3) {
                                        val item = pageItems.getOrNull(row * 3 + col)
                                        if (item != null) {
                                            val entry = remember(catalog, item) { catalog.resolve(item) }
                                            val badge = if (state.enabled(Preference.BADGES) && entry != null) {
                                                badges[badgeKey(entry.packageName, item.profile)] ?: 0
                                            } else 0
                                            val bounds = if (!closing) Modifier.itemBounds(ui, item) else Modifier
                                            val tap = if (closing) Modifier else Modifier.shortcutPress(ui, item)
                                                .semantics { onLongClick { ui.longPress(item); true } }
                                            Column(
                                                modifier = Modifier
                                                    .width(cardSizeDp / 3f - 14.dp)
                                                    .iosJiggle(ui.editing && !closing, item.id),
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
                                                Spacer(Modifier.height(4.dp))
                                                IconLabel(
                                                    text = itemTitle(item, entry),
                                                    size = metrics.text,
                                                    color = Color.White,
                                                    newInstall = item.isNewInstall,
                                                )
                                            }
                                        } else {
                                            Spacer(Modifier.width(cardSizeDp / 3f - 14.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (pages.size > 1) {
                        Spacer(Modifier.height(4.dp))
                        GlasmioPageControl(
                            numberOfPages = pages.size,
                            currentPage = pager.currentPage,
                            pageOffset = pager.currentPageOffsetFraction,
                            onPageChange = { target -> scope.launch { pager.animateScrollToPage(target) } },
                            backgroundStyle = GlasmioPageControlBackgroundStyle.Minimal,
                            currentPageIndicatorTintColor = Color.White,
                            pageIndicatorTintColor = Color.White.copy(alpha = 0.35f),
                        )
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
