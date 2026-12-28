package com.miui.home.theme.ios

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kyant.capsule.ContinuousRoundedRectangle
import com.miui.home.R
import com.miui.home.launcher.badgeKey
import com.miui.home.model.AppEntry
import com.miui.home.model.Catalog
import com.miui.home.model.HomeState
import com.miui.home.model.Preference
import com.miui.home.ui.AppIcon
import com.miui.home.ui.Geometry
import com.miui.home.ui.IconLabel
import com.miui.home.ui.Interactions
import com.miui.home.ui.drawerCategories
import com.miui.home.ui.pressScale
import io.github.neoruaa.glasmio.core.LocalGlassAppearance
import io.github.neoruaa.glasmio.glass.LocalBlurBackdrop
import io.github.neoruaa.glasmio.glass.LocalGlassBackdrop
import io.github.neoruaa.glasmio.glass.NavigationGlassMaterial
import io.github.neoruaa.glasmio.glass.createProgressiveBackdropBlurRenderEffect
import io.github.neoruaa.glasmio.glass.render.backdrops.layerBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberCombinedBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberLayerBackdrop
import io.github.neoruaa.glasmio.glass.scrollEdgeContentFade
import io.github.neoruaa.glasmio.glass.trackBackdropPosition
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioSectionIndex
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private data class AppLibraryPod(
    val id: String,
    val title: String,
    val apps: List<AppEntry>,
)

private data class PodSnapshotGeometry(
    val podRect: Rect,
    val slotRects: Map<Int, Rect>,
    val clusterCenter: androidx.compose.ui.geometry.Offset,
)

/**
 * Rightmost Home Screen page replicating iOS 27.2 App Library (`SBHLibraryViewController`,
 * `SBHLibraryPodIconZoomAnimator`, `SBHLibraryPodFolderView`, `SBHLibraryPodZoomSettings`):
 *
 * - Full-bleed edge-to-edge scrolling underneath the top progressive-blur Search Bar & nav bar
 * - Frosted Clear Liquid Glass pods & search bar (`frostRadius = 10.dp`, translucent tint matching
 *   `sbh_applyAppLibraryPodGlass` / `sbh_applyAppLibrarySearchGlass` over `homeScreenOverlay` blur)
 * - Expanded category view (`SBHLibraryPodFolderView`): NO glass container box behind apps — clean
 *   floating bold title & 4-column grid over blurred wallpaper, while background pods & search bar
 *   scale `1.0 -> 0.80` and fade out (`_updateLibraryScaleForZoomFraction:`) and each pod icon flies
 *   with uniform scale directly from its closed pod slot into its 4-column slot (`ζ = 1.0, k = 246.74`).
 */
@Composable
internal fun IosAppLibraryPage(
    ui: Interactions,
    state: HomeState,
    catalog: Catalog,
    metrics: Geometry,
    modifier: Modifier = Modifier,
) {
    val dark = isSystemInDarkTheme()
    val podGlassTint = if (dark) Color(0xFF242426).copy(alpha = 0.36f) else Color.White.copy(alpha = 0.30f)
    val searchGlassTint = if (dark) Color(0xFF242426).copy(alpha = 0.32f) else Color.White.copy(alpha = 0.28f)

    val badges by ui.home.badges.collectAsStateWithLifecycle()
    val showBadges = state.enabled(Preference.IOS_LIBRARY_BADGES)
    val visibleApps = remember(catalog, state.hidden) {
        val hidden = state.hidden
        catalog.entries.filter { it.key.key !in hidden }
    }
    val drawerGroups = drawerCategories(catalog)
    val suggestionsTitle = stringResource(R.string.ios_app_library_suggestions)
    val recentTitle = stringResource(R.string.ios_app_library_recently_added)
    val otherTitle = stringResource(R.string.ios_app_library_other)

    val pods = remember(visibleApps, drawerGroups, suggestionsTitle, recentTitle, otherTitle) {
        val usage = ui.home.getSharedPreferences("app_usage", 0).all
        val suggestions = visibleApps
            .sortedByDescending { (usage[it.key.key] as? Long) ?: 0L }
            .take(8)
        val recentlyAdded = visibleApps
            .sortedByDescending { it.info.firstInstallTime }
            .take(8)
        val byKey = visibleApps.associateBy { it.categoryKey }
        val assigned = mutableSetOf<String>()
        val categoryPods = drawerGroups.mapNotNull { group ->
            val members = group.members.mapNotNull { key ->
                byKey[key]?.also { assigned += key }
            }.sortedBy { it.title.lowercase() }
            if (members.isEmpty()) null else AppLibraryPod("cat_${group.id}", group.title, members)
        }
        val uncategorized = visibleApps.filterNot { it.categoryKey in assigned }
            .sortedBy { it.title.lowercase() }
        buildList {
            if (suggestions.isNotEmpty()) add(AppLibraryPod("suggestions", suggestionsTitle, suggestions))
            if (recentlyAdded.isNotEmpty()) add(AppLibraryPod("recent", recentTitle, recentlyAdded))
            addAll(categoryPods)
            if (uncategorized.isNotEmpty()) add(AppLibraryPod("other", otherTitle, uncategorized))
        }
    }

    var expandedPod by remember { mutableStateOf<AppLibraryPod?>(null) }
    var presentedPod by remember { mutableStateOf<AppLibraryPod?>(null) }
    // Central spring (`SBHLibraryPodZoomSettings._defaultCentralAnimationSettings`: ζ = 1.0, k = 157.91)
    // and inner icon zoom spring (`_defaultInnerFolderZoomAnimationSettings`: ζ = 1.0, k = 246.74).
    val libraryZoom = remember { Animatable(0f) }
    val iconZoom = remember { Animatable(0f) }
    val podGeometries = remember { mutableStateMapOf<String, PodSnapshotGeometry>() }
    LaunchedEffect(expandedPod?.id) {
        val target = expandedPod
        if (target != null) {
            presentedPod = target
            launch { libraryZoom.animateTo(1f, spring(dampingRatio = 1f, stiffness = 157.91f)) }
            iconZoom.animateTo(1f, spring(dampingRatio = 1f, stiffness = 246.74f))
        } else if (presentedPod != null) {
            launch { iconZoom.animateTo(0f, spring(dampingRatio = 1f, stiffness = 246.74f)) }
            libraryZoom.animateTo(0f, spring(dampingRatio = 1f, stiffness = 157.91f))
            presentedPod = null
        }
    }

    var searching by remember { mutableStateOf(false) }
    val searchField = rememberTextFieldState()
    val focusManager = LocalFocusManager.current
    val gridState = rememberLazyGridState()
    val listState = rememberLazyListState()

    BackHandler(enabled = expandedPod != null || searching) {
        if (expandedPod != null) {
            expandedPod = null
        } else {
            focusManager.clearFocus()
            searchField.clearText()
            searching = false
        }
    }

    fun launchEntry(entry: AppEntry, bounds: android.graphics.Rect?) {
        ui.activity.launch(entry.item(), bounds)
    }

    fun badgeFor(entry: AppEntry): Int =
        if (showBadges) badges[badgeKey(entry.packageName, entry.key.profile)] ?: 0 else 0

    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val topBarContentHeight = statusBarTop + 74.dp

    val parentBackdrop = LocalGlassBackdrop.current
    val bodyBackdrop = rememberLayerBackdrop()
    val combinedTopBackdrop = rememberCombinedBackdrop(parentBackdrop, bodyBackdrop)
    val usesBackdrop = LocalGlassAppearance.current.usesBackdrop
    val localDensity = LocalDensity.current
    var contentSize by remember { mutableStateOf(Size.Zero) }

    // Scroll-edge progressive blur & content-only alpha fade: ONLY affects scrolled pods/list
    // content passing behind the Search Bar, NEVER fading or repainting the full-screen blurred
    // and dimmed wallpaper underneath.
    val scrollFadeProgress by remember(searching, gridState, listState, metrics.density) {
        derivedStateOf {
            val px = if (searching) {
                if (listState.firstVisibleItemIndex > 0) 96f
                else listState.firstVisibleItemScrollOffset.toFloat()
            } else {
                if (gridState.firstVisibleItemIndex > 0) 96f
                else gridState.firstVisibleItemScrollOffset.toFloat()
            }
            (px / (12f * metrics.density).coerceAtLeast(1f)).coerceIn(0f, 1f)
        }
    }
    val scrollContentBlurActive by remember(searching, gridState, listState) {
        derivedStateOf {
            if (searching) listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0
            else gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > 0
        }
    }
    val topProgressiveBlurEffect = remember(contentSize, statusBarTop, topBarContentHeight, localDensity) {
        if (contentSize.width <= 0f || contentSize.height <= 0f) null
        else with(localDensity) {
            val startY = ((statusBarTop + 26.dp).toPx() / contentSize.height).coerceIn(0f, 0.9f)
            val endY = ((topBarContentHeight + 2.dp).toPx() / contentSize.height).coerceIn(startY + 0.01f, 1f)
            createProgressiveBackdropBlurRenderEffect(
                size = contentSize,
                maxRadius = 10.dp.toPx(),
                startYFraction = startY,
                endYFraction = endY,
                startIntensity = 1f,
                endIntensity = 0f,
            )
        }
    }

    val zoom = libraryZoom.value.coerceIn(0f, 1f)
    // `_updateLibraryScaleForZoomFraction:`: lerp(1.0, 0.8, z); `_updateLibraryAlphaForZoomFraction:`: 1 - z.
    val bgLibraryScale = 1f - 0.20f * zoom
    val bgLibraryAlpha = (1f - zoom * 1.35f).coerceIn(0f, 1f)

    // Full-screen wallpaper blur + dim live in WorkspaceSurface (driven smoothly by libraryProgress),
    // so this page stays transparent around pods with zero vertical seam during horizontal swipes.
    Box(modifier = modifier.fillMaxSize()) {
        // Full-bleed edge-to-edge scrolling body with content-only top progressive blur & fade.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { contentSize = Size(it.width.toFloat(), it.height.toFloat()) }
                .graphicsLayer {
                    if (presentedPod != null) {
                        scaleX = bgLibraryScale
                        scaleY = bgLibraryScale
                        alpha = bgLibraryAlpha
                    }
                    if (usesBackdrop && scrollContentBlurActive && topProgressiveBlurEffect != null) {
                        renderEffect = topProgressiveBlurEffect
                    }
                }
                .scrollEdgeContentFade(
                    progress = { scrollFadeProgress },
                    headerHeight = topBarContentHeight + 2.dp,
                    headerTop = statusBarTop,
                    solidBackgroundColor = Color.Unspecified,
                )
                .then(
                    if (usesBackdrop) {
                        Modifier.layerBackdrop(bodyBackdrop, reuseContent = true)
                            .trackBackdropPosition(bodyBackdrop)
                    } else Modifier,
                ),
        ) {
            if (searching) {
                IosAppLibraryAlphabeticalList(
                    apps = visibleApps,
                    query = searchField.text.toString().trim(),
                    listState = listState,
                    topPadding = topBarContentHeight,
                    bottomPadding = navBarBottom + 24.dp,
                    badgeFor = ::badgeFor,
                    onLaunch = ::launchEntry,
                    modifier = Modifier
                        .fillMaxSize()
                        .imePadding(),
                )
            } else {
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val horizontalPadding = 18.dp
                    val columnGap = 16.dp
                    val podSize = ((maxWidth - horizontalPadding * 2 - columnGap) / 2f).coerceAtLeast(120.dp)
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        state = gridState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = horizontalPadding,
                            end = horizontalPadding,
                            top = topBarContentHeight + 6.dp,
                            bottom = navBarBottom + 32.dp,
                        ),
                        horizontalArrangement = Arrangement.spacedBy(columnGap),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                    ) {
                        items(pods, key = { it.id }) { pod ->
                            val isSelected = presentedPod?.id == pod.id
                            IosCategoryPodCard(
                                pod = pod,
                                podSize = podSize,
                                glassTint = podGlassTint,
                                badgeFor = ::badgeFor,
                                cardAlpha = if (isSelected) 0f else 1f,
                                onMeasured = { geom -> podGeometries[pod.id] = geom },
                                onLaunch = ::launchEntry,
                                onExpand = { expandedPod = pod },
                            )
                        }
                    }
                }
            }
        }

        // Floating top Search Bar (`_updateSearchBarForZoomFraction:`).
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .graphicsLayer {
                    if (presentedPod != null) {
                        scaleX = bgLibraryScale
                        scaleY = bgLibraryScale
                        translationY = (1f - bgLibraryScale) * metrics.size.height * 0.25f
                        alpha = bgLibraryAlpha
                    }
                },
        ) {
            CompositionLocalProvider(
                LocalGlassBackdrop provides if (usesBackdrop) combinedTopBackdrop else parentBackdrop,
                LocalBlurBackdrop provides if (usesBackdrop) combinedTopBackdrop else LocalBlurBackdrop.current,
            ) {
                IosAppLibrarySearchBar(
                    searching = searching,
                    field = searchField,
                    glassTint = searchGlassTint,
                    onActivate = { searching = true },
                    onCancel = {
                        focusManager.clearFocus()
                        searchField.clearText()
                        searching = false
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 18.dp),
                )
            }
        }

        // Expanded category folder (`SBHLibraryPodFolderView` + `SBHLibraryPodIconZoomAnimator`):
        // NO glass box background when open — apps float directly over the blurred wallpaper.
        presentedPod?.let { pod ->
            IosExpandedPodSurface(
                pod = pod,
                sourceGeometry = podGeometries[pod.id],
                podGlassTint = podGlassTint,
                zoomProgress = zoom,
                iconProgress = iconZoom.value.coerceIn(0f, 1f),
                statusBarTop = statusBarTop,
                navBarBottom = navBarBottom,
                metrics = metrics,
                badgeFor = ::badgeFor,
                onLaunch = ::launchEntry,
                onDismiss = { expandedPod = null },
            )
        }
    }
}

@Composable
private fun IosAppLibrarySearchBar(
    searching: Boolean,
    field: androidx.compose.foundation.text.input.TextFieldState,
    glassTint: Color,
    onActivate: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val requester = remember { FocusRequester() }
    LaunchedEffect(searching) {
        if (searching) requester.requestFocus()
    }
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // `configureAppLibraryConfiguration`: searchContinuousCornerRadius = 24.0 pt
        IosGlassChrome(
            modifier = Modifier
                .weight(1f)
                .height(48.dp),
            shape = ContinuousRoundedRectangle(24.dp),
            material = NavigationGlassMaterial.Clear,
            frostRadius = 10.dp,
            tintColor = glassTint,
            contentAlignment = if (searching) Alignment.CenterStart else Alignment.Center,
            onClick = if (searching) null else onActivate,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (searching) Arrangement.Start else Arrangement.Center,
            ) {
                SfIcon(
                    systemName = "magnifyingglass",
                    contentDescription = null,
                    size = 16.dp,
                    tint = Color.White.copy(alpha = 0.80f),
                )
                Spacer(Modifier.width(6.dp))
                if (searching) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (field.text.isEmpty()) {
                            Text(
                                text = stringResource(R.string.ios_app_library),
                                color = Color.White.copy(alpha = 0.60f),
                                fontSize = 16.sp,
                                maxLines = 1,
                            )
                        }
                        BasicTextField(
                            state = field,
                            modifier = Modifier.fillMaxWidth().focusRequester(requester),
                            textStyle = TextStyle(color = Color.White, fontSize = 16.sp),
                            cursorBrush = SolidColor(Color(0xFF0A84FF)),
                            lineLimits = TextFieldLineLimits.SingleLine,
                        )
                    }
                    if (field.text.isNotEmpty()) {
                        Box(
                            modifier = Modifier.size(24.dp).clickable { field.clearText() },
                            contentAlignment = Alignment.Center,
                        ) {
                            SfIcon(
                                systemName = "xmark.circle.fill",
                                contentDescription = stringResource(R.string.clear),
                                size = 16.dp,
                                tint = Color.White.copy(alpha = 0.70f),
                            )
                        }
                    }
                } else {
                    Text(
                        text = stringResource(R.string.ios_app_library),
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Normal,
                        maxLines = 1,
                    )
                }
            }
        }
        if (searching) {
            Text(
                text = stringResource(R.string.cancel),
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clickable(interactionSource = null, indication = null, onClick = onCancel)
                    .padding(horizontal = 4.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun IosCategoryPodCard(
    pod: AppLibraryPod,
    podSize: Dp,
    glassTint: Color,
    badgeFor: (AppEntry) -> Int,
    cardAlpha: Float,
    onMeasured: (PodSnapshotGeometry) -> Unit,
    onLaunch: (AppEntry, android.graphics.Rect?) -> Unit,
    onExpand: () -> Unit,
) {
    val cornerRadius = podSize * IOS_WIDGET_CORNER_RATIO
    val pad = (podSize * 0.088f).coerceIn(10.dp, 16.dp)
    val gap = (podSize * 0.072f).coerceIn(8.dp, 13.dp)
    val cellSize = ((podSize - pad * 2 - gap) / 2f).coerceAtLeast(36.dp)
    val miniGap = (cellSize * 0.09f).coerceAtLeast(3.dp)
    val miniSize = ((cellSize - miniGap) / 2f).coerceAtLeast(14.dp)
    val hasMore = pod.apps.size > 4
    val slotRects = remember(pod.id) { mutableMapOf<Int, Rect>() }
    var clusterCenter by remember(pod.id) { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    var podRect by remember(pod.id) { mutableStateOf(Rect.Zero) }

    fun publish() {
        if (!podRect.isEmpty) {
            val center = if (clusterCenter == androidx.compose.ui.geometry.Offset.Zero) podRect.center else clusterCenter
            onMeasured(PodSnapshotGeometry(podRect, slotRects.toMap(), center))
        }
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(podSize)
            .graphicsLayer { alpha = cardAlpha },
    ) {
        IosGlassChrome(
            modifier = Modifier
                .size(podSize)
                .onGloballyPositioned { coords ->
                    podRect = coords.boundsInRoot()
                    publish()
                },
            shape = ContinuousRoundedRectangle(cornerRadius),
            material = NavigationGlassMaterial.Clear,
            frostRadius = 10.dp,
            tintColor = glassTint,
            onClick = onExpand,
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(pad),
                verticalArrangement = Arrangement.spacedBy(gap),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(gap),
                ) {
                    PodAppSlot(pod.apps.getOrNull(0), cellSize, badgeFor, { slotRects[0] = it; publish() }, onLaunch)
                    PodAppSlot(pod.apps.getOrNull(1), cellSize, badgeFor, { slotRects[1] = it; publish() }, onLaunch)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(gap),
                ) {
                    PodAppSlot(pod.apps.getOrNull(2), cellSize, badgeFor, { slotRects[2] = it; publish() }, onLaunch)
                    if (hasMore) {
                        Column(
                            modifier = Modifier
                                .size(cellSize)
                                .onGloballyPositioned { coords ->
                                    clusterCenter = coords.boundsInRoot().center
                                    publish()
                                }
                                .pressScale(onExpand),
                            verticalArrangement = Arrangement.spacedBy(miniGap),
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(miniGap)) {
                                PodMiniSlot(pod.apps.getOrNull(3), miniSize) { slotRects[3] = it; publish() }
                                PodMiniSlot(pod.apps.getOrNull(4), miniSize) { slotRects[4] = it; publish() }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(miniGap)) {
                                PodMiniSlot(pod.apps.getOrNull(5), miniSize) { slotRects[5] = it; publish() }
                                PodMiniSlot(pod.apps.getOrNull(6), miniSize) { slotRects[6] = it; publish() }
                            }
                        }
                    } else {
                        PodAppSlot(pod.apps.getOrNull(3), cellSize, badgeFor, { slotRects[3] = it; publish() }, onLaunch)
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = pod.title,
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun PodMiniSlot(entry: AppEntry?, size: Dp, onPositioned: (Rect) -> Unit) {
    if (entry != null) {
        Box(
            modifier = Modifier
                .size(size)
                .onGloballyPositioned { onPositioned(it.boundsInRoot()) },
        ) {
            AppIcon(entry, size, dynamic = false)
        }
    } else {
        Spacer(Modifier.size(size))
    }
}

@Composable
private fun PodAppSlot(
    entry: AppEntry?,
    size: Dp,
    badgeFor: (AppEntry) -> Int,
    onPositioned: (Rect) -> Unit,
    onLaunch: (AppEntry, android.graphics.Rect?) -> Unit,
) {
    if (entry == null) {
        Spacer(Modifier.size(size))
        return
    }
    var bounds by remember(entry.key) { mutableStateOf<android.graphics.Rect?>(null) }
    Box(
        modifier = Modifier
            .size(size)
            .onGloballyPositioned { coords ->
                val b = coords.boundsInRoot()
                onPositioned(b)
                bounds = android.graphics.Rect(
                    b.left.roundToInt(), b.top.roundToInt(), b.right.roundToInt(), b.bottom.roundToInt(),
                )
            }
            .pressScale { onLaunch(entry, bounds) },
    ) {
        AppIcon(entry = entry, size = size, badge = badgeFor(entry))
    }
}

/**
 * Expanded iOS 27.2 App Library category folder (`SBHLibraryPodFolderView` +
 * `SBHLibraryPodIconZoomAnimator`):
 * - No glass container card when open: bold category title + 4-column grid float directly over the
 *   blurred wallpaper.
 * - During transition, the closed pod's glass plate crossfades out (`1 - zoom * 2.2`) while its
 *   icons fly individually with uniform scale directly from their exact pod slot coordinates into
 *   the 4-column grid (and reverse seamlessly on close).
 */
@Composable
private fun IosExpandedPodSurface(
    pod: AppLibraryPod,
    sourceGeometry: PodSnapshotGeometry?,
    podGlassTint: Color,
    zoomProgress: Float,
    iconProgress: Float,
    statusBarTop: Dp,
    navBarBottom: Dp,
    metrics: Geometry,
    badgeFor: (AppEntry) -> Int,
    onLaunch: (AppEntry, android.graphics.Rect?) -> Unit,
    onDismiss: () -> Unit,
) {
    val z = zoomProgress.coerceIn(0f, 1f)
    val p = iconProgress.coerceIn(0f, 1f)
    val density = metrics.density
    val screenW = metrics.size.width / density
    val horizontalPad = 24.dp
    val colGap = 14.dp
    val cellW = (screenW.dp - horizontalPad * 2 - colGap * 3) / 4f
    val iconDp = minOf((metrics.icon / density).dp, cellW.coerceAtMost(64.dp))
    val iconPx = iconDp.value * density
    val titleAlpha = ((p - 0.15f) / 0.70f).coerceIn(0f, 1f)
    val sourceRect = sourceGeometry?.podRect
    val clusterCenter = sourceGeometry?.clusterCenter ?: sourceRect?.center ?: androidx.compose.ui.geometry.Offset(
        metrics.size.width * 0.5f, metrics.size.height * 0.5f,
    )

    // Fading closed-pod glass silhouette during open/close handoff (completely gone when z >= 0.45).
    val podPlateAlpha = (1f - z * 2.2f).coerceIn(0f, 1f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(interactionSource = null, indication = null, onClick = onDismiss),
    ) {
        if (sourceRect != null && podPlateAlpha > 0.005f) {
            val startW = sourceRect.width / density
            val startH = sourceRect.height / density
            val startCorner = minOf(startW, startH) * IOS_WIDGET_CORNER_RATIO
            val curW = (startW + (screenW - startW) * z * 0.45f).dp
            val curH = (startH + (screenW - startH) * z * 0.45f).dp
            val curCenterX = sourceRect.center.x + (metrics.size.width * 0.5f - sourceRect.center.x) * z * 0.45f
            val curCenterY = sourceRect.center.y + (metrics.size.height * 0.42f - sourceRect.center.y) * z * 0.45f
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset {
                        IntOffset(
                            (curCenterX - curW.value * density * 0.5f).roundToInt(),
                            (curCenterY - curH.value * density * 0.5f).roundToInt(),
                        )
                    }
                    .size(curW, curH)
                    .graphicsLayer { alpha = podPlateAlpha },
            ) {
                IosGlassChrome(
                    modifier = Modifier.fillMaxSize(),
                    shape = ContinuousRoundedRectangle((startCorner * (1f - z)).coerceAtLeast(0f).dp),
                    material = NavigationGlassMaterial.Clear,
                    frostRadius = 10.dp,
                    tintColor = podGlassTint,
                ) {}
            }
        }

        // Vertically centered title + 4-column grid (`SBHLibraryPodFolderView` podScrollView):
        // full-screen viewport keeps flying icons unclipped while contentPadding vertically centers
        // compact categories and falls back to safeTop scrolling for very large categories.
        val screenH = (metrics.size.height / density).dp
        val safeTop = statusBarTop + 34.dp
        val safeBottom = navBarBottom + 36.dp
        val availableH = (screenH - safeTop - safeBottom).coerceAtLeast(0.dp)
        val rows = ((pod.apps.size + 3) / 4).coerceAtLeast(1)
        val rowH = iconDp + 24.dp
        val titleBlockH = 66.dp
        val totalContentH = titleBlockH + rowH * rows + 20.dp * (rows - 1)
        val centeredTop = safeTop + ((availableH - totalContentH) * 0.46f).coerceAtLeast(0.dp)
        val firstOrigin = sourceGeometry?.slotRects?.get(0) ?: sourceRect

        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            modifier = Modifier
                .fillMaxSize()
                .clickable(interactionSource = null, indication = null, onClick = onDismiss),
            contentPadding = PaddingValues(
                start = horizontalPad,
                end = horizontalPad,
                top = centeredTop,
                bottom = safeBottom,
            ),
            horizontalArrangement = Arrangement.spacedBy(colGap),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            item(key = "header_${pod.id}", span = { GridItemSpan(4) }) {
                Text(
                    text = pod.title,
                    color = Color.White,
                    fontSize = 34.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                        .graphicsLayer {
                            alpha = titleAlpha
                            if (firstOrigin != null) {
                                translationY = (1f - p) * 24f * density
                            }
                        },
                )
            }
            itemsIndexed(pod.apps, key = { _, e -> e.key.key }) { index, entry ->
                var iconRect by remember(entry.key) { mutableStateOf<android.graphics.Rect?>(null) }
                var targetCenter by remember(entry.key) { mutableStateOf<androidx.compose.ui.geometry.Offset?>(null) }
                val originSlot = sourceGeometry?.slotRects?.get(index)
                val remaining = 1f - p
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .graphicsLayer {
                            val target = targetCenter
                            if (originSlot != null && target != null) {
                                // Direct pod icon / mini-cluster icon flies smoothly from exact slot.
                                translationX = (originSlot.center.x - target.x) * remaining
                                translationY = (originSlot.center.y - target.y) * remaining
                                val startScale = (originSlot.width / iconPx).coerceIn(0.22f, 1.15f)
                                val s = startScale + (1f - startScale) * p
                                transformOrigin = TransformOrigin(0.5f, (iconPx * 0.5f) / size.height.coerceAtLeast(1f))
                                scaleX = s
                                scaleY = s
                                alpha = 1f
                            } else if (target != null) {
                                // Overflow icons emerge radially from the mini-cluster (`_UILerp(0.1, 1.0)`).
                                translationX = (clusterCenter.x - target.x) * remaining
                                translationY = (clusterCenter.y - target.y) * remaining
                                val s = 0.10f + 0.90f * p
                                transformOrigin = TransformOrigin(0.5f, (iconPx * 0.5f) / size.height.coerceAtLeast(1f))
                                scaleX = s
                                scaleY = s
                                alpha = p
                            } else {
                                alpha = p
                            }
                        }
                        .pressScale { onLaunch(entry, iconRect) },
                ) {
                    Box(
                        modifier = Modifier
                            .size(iconDp)
                            .onGloballyPositioned { coords ->
                                val b = coords.boundsInRoot()
                                if (targetCenter == null) targetCenter = b.center
                                iconRect = android.graphics.Rect(
                                    b.left.roundToInt(), b.top.roundToInt(), b.right.roundToInt(), b.bottom.roundToInt(),
                                )
                            },
                    ) {
                        AppIcon(entry = entry, size = iconDp, badge = badgeFor(entry))
                    }
                    Spacer(Modifier.height(5.dp))
                    IconLabel(
                        text = entry.title,
                        size = metrics.text,
                        modifier = Modifier.graphicsLayer { alpha = p },
                        color = Color.White,
                    )
                }
            }
        }
    }
}

@Composable
private fun IosAppLibraryAlphabeticalList(
    apps: List<AppEntry>,
    query: String,
    listState: LazyListState,
    topPadding: Dp,
    bottomPadding: Dp,
    badgeFor: (AppEntry) -> Int,
    onLaunch: (AppEntry, android.graphics.Rect?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val filtered = remember(apps, query) {
        val list = if (query.isEmpty()) apps else apps.filter { it.matches(query) }
        list.sortedWith(compareBy<AppEntry> { it.initial == '#' }.thenBy { it.initial }.thenBy { it.title.lowercase() })
    }
    val sections = remember(filtered) {
        filtered.groupBy { it.initial.toString() }.entries.toList()
    }
    val sectionLabels = remember(sections) { sections.map { it.key } }
    val sectionOffsets = remember(sections) {
        var cursor = 0
        sections.map { entry ->
            val start = cursor
            cursor += 1 + entry.value.size
            start
        }
    }
    val scope = rememberCoroutineScope()

    Box(modifier) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 28.dp, top = topPadding + 4.dp, bottom = bottomPadding),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            sections.forEach { (letter, entries) ->
                item(key = "hdr_$letter") {
                    Text(
                        text = letter,
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(top = 12.dp, bottom = 6.dp, start = 4.dp),
                    )
                }
                items(entries, key = { it.key.key }) { entry ->
                    var iconRect by remember(entry.key) { mutableStateOf<android.graphics.Rect?>(null) }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onLaunch(entry, iconRect) }
                            .padding(vertical = 8.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .onGloballyPositioned { coords ->
                                    val b = coords.boundsInRoot()
                                    iconRect = android.graphics.Rect(
                                        b.left.roundToInt(), b.top.roundToInt(), b.right.roundToInt(), b.bottom.roundToInt(),
                                    )
                                },
                        ) {
                            AppIcon(entry = entry, size = 44.dp, badge = badgeFor(entry))
                        }
                        Text(
                            text = entry.title,
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
        if (sectionLabels.size > 1) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .padding(end = 4.dp, top = topPadding + 8.dp, bottom = bottomPadding),
                contentAlignment = Alignment.Center,
            ) {
                GlasmioSectionIndex(
                    sections = sectionLabels,
                    onSectionSelected = { index ->
                        val target = sectionOffsets.getOrNull(index) ?: return@GlasmioSectionIndex
                        scope.launch { listState.scrollToItem(target) }
                    },
                )
            }
        }
    }
}
