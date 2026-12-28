package com.miui.home.theme.ios

import android.annotation.SuppressLint
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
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
import io.github.neoruaa.glasmio.glass.progressiveBlurBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.conditionalLayerBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberCombinedBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberLayerBackdrop
import io.github.neoruaa.glasmio.glass.trackBackdropPosition
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioSectionIndex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private data class AppLibraryPod(
    val id: String,
    val title: String,
    val apps: List<AppEntry>,
)

/** Mutable in-place geometry holder updated during layout without Compose state churn or map copies. */
private class PodGeometryHolder {
    var podRect: Rect = Rect.Zero
    var clusterCenter: Offset = Offset.Zero
    val slotRects: Array<Rect?> = arrayOfNulls(7)

    fun snapshot(): PodSnapshotGeometry? {
        if (podRect.isEmpty) return null
        val center = if (clusterCenter == Offset.Zero) podRect.center else clusterCenter
        val map = HashMap<Int, Rect>(7)
        for (i in slotRects.indices) slotRects[i]?.let { map[i] = it }
        return PodSnapshotGeometry(podRect, map, center)
    }
}

private data class PodSnapshotGeometry(
    val podRect: Rect,
    val slotRects: Map<Int, Rect>,
    val clusterCenter: Offset,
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
@SuppressLint("RestrictedApi")
@Composable
internal fun IosAppLibraryPage(
    ui: Interactions,
    state: HomeState,
    catalog: Catalog,
    metrics: Geometry,
    modifier: Modifier = Modifier,
) {
    val dark = isSystemInDarkTheme()
    val podGlassTint = remember(dark) {
        if (dark) Color(0xFF242426).copy(alpha = 0.36f) else Color.White.copy(alpha = 0.30f)
    }
    val searchGlassTint = remember(dark) {
        if (dark) Color(0xFF242426).copy(alpha = 0.32f) else Color.White.copy(alpha = 0.28f)
    }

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

    // Load usage frequencies off the main thread so eager page composition never stalls frames.
    val usage by produceState<Map<String, Long>>(emptyMap(), ui.home, visibleApps.size) {
        value = withContext(Dispatchers.IO) {
            ui.home.getSharedPreferences("app_usage", 0).all.mapNotNull { (k, v) ->
                (v as? Long)?.let { k to it }
            }.toMap()
        }
    }

    val pods = remember(visibleApps, drawerGroups, usage, suggestionsTitle, recentTitle, otherTitle) {
        val suggestions = visibleApps
            .sortedByDescending { usage[it.key.key] ?: 0L }
            .take(8)
        val recentlyAdded = visibleApps
            .sortedByDescending { it.info.firstInstallTime }
            .take(8)
        val byKey = visibleApps.associateBy { it.categoryKey }
        val assigned = HashSet<String>(visibleApps.size)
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
    var presentedGeometry by remember { mutableStateOf<PodSnapshotGeometry?>(null) }
    // Central spring (`SBHLibraryPodZoomSettings._defaultCentralAnimationSettings`: ζ = 1.0, k = 157.91)
    // and inner icon zoom spring (`_defaultInnerFolderZoomAnimationSettings`: ζ = 1.0, k = 246.74).
    val libraryZoom = remember { Animatable(0f) }
    val iconZoom = remember { Animatable(0f) }
    val podGeometries = remember { HashMap<String, PodGeometryHolder>() }
    LaunchedEffect(expandedPod?.id) {
        val target = expandedPod
        if (target != null) {
            presentedGeometry = podGeometries[target.id]?.snapshot()
            presentedPod = target
            launch { libraryZoom.animateTo(1f, spring(dampingRatio = 1f, stiffness = 157.91f)) }
            iconZoom.animateTo(1f, spring(dampingRatio = 1f, stiffness = 246.74f))
        } else if (presentedPod != null) {
            launch { iconZoom.animateTo(0f, spring(dampingRatio = 1f, stiffness = 246.74f)) }
            libraryZoom.animateTo(0f, spring(dampingRatio = 1f, stiffness = 157.91f))
            presentedPod = null
            presentedGeometry = null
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

    val onLaunchEntry = remember(ui) {
        { entry: AppEntry, bounds: android.graphics.Rect? ->
            ui.activity.launch(entry.item(), bounds)
        }
    }
    val onExpandPod = remember { { pod: AppLibraryPod -> expandedPod = pod } }
    val badgeFor = remember(showBadges, badges) {
        { entry: AppEntry ->
            if (showBadges) badges[badgeKey(entry.packageName, entry.key.profile)] ?: 0 else 0
        }
    }

    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val topBarContentHeight = statusBarTop + 74.dp

    val parentBackdrop = LocalGlassBackdrop.current
    val bodyBackdrop = rememberLayerBackdrop()
    val combinedTopBackdrop = rememberCombinedBackdrop(parentBackdrop, bodyBackdrop)
    val usesBackdrop = LocalGlassAppearance.current.usesBackdrop

    // Scroll-edge progressive blur & content-only alpha fade:
    // Captures ONLY the top strip (~110 dp) of the transparent scrolling body when actively scrolled,
    // shading ~1/8th the area of a full-screen RenderEffect while never fading wallpaper or dim.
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

    val bodyFadeLayer = rememberGraphicsLayer()

    // Full-screen wallpaper blur + dim live in WorkspaceSurface (driven smoothly by libraryProgress),
    // so this page stays transparent around pods with zero vertical seam during horizontal swipes.
    Box(modifier = modifier.fillMaxSize()) {
        // Full-bleed edge-to-edge scrolling body; reads `libraryZoom.value` only in graphicsLayer
        // (zero recompositions during pod expand/close) and fades ONLY the top ~110 dp header band
        // using a bounded header-height saveLayer (9x smaller than a full-screen offscreen layer).
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    if (presentedPod != null) {
                        val z = libraryZoom.value.coerceIn(0f, 1f)
                        val s = 1f - 0.20f * z
                        scaleX = s
                        scaleY = s
                        alpha = (1f - z * 1.35f).coerceIn(0f, 1f)
                    }
                }
                .conditionalLayerBackdrop(
                    backdrop = bodyBackdrop,
                    captureEnabled = usesBackdrop && scrollContentBlurActive,
                    maxCaptureHeight = topBarContentHeight + 36.dp,
                    reuseContent = true,
                )
                .trackBackdropPosition(bodyBackdrop)
                .drawWithContent {
                    val reveal = scrollFadeProgress.coerceIn(0f, 1f)
                    if (reveal <= 0f) {
                        drawContent()
                        return@drawWithContent
                    }
                    val headerPx = (topBarContentHeight + 2.dp).toPx().coerceAtMost(size.height)
                    val topPx = statusBarTop.toPx().coerceIn(0f, (headerPx - 1f).coerceAtLeast(0f))
                    bodyFadeLayer.record { this@drawWithContent.drawContent() }
                    // Bottom ~88% of viewport draws directly to screen with zero offscreen saveLayer.
                    if (headerPx < size.height) {
                        clipRect(0f, headerPx, size.width, size.height) {
                            drawLayer(bodyFadeLayer)
                        }
                    }
                    // Only the top ~12% header band allocates a small bounded saveLayer for DstIn fade.
                    if (headerPx > 0f) {
                        val nativeCanvas = drawContext.canvas.nativeCanvas
                        val save = nativeCanvas.saveLayer(0f, 0f, size.width, headerPx, null)
                        try {
                            clipRect(0f, 0f, size.width, headerPx) {
                                drawLayer(bodyFadeLayer)
                            }
                            drawRect(
                                brush = Brush.verticalGradient(
                                    colors = listOf(Color.White.copy(alpha = 1f - reveal * 0.75f), Color.White),
                                    startY = topPx,
                                    endY = headerPx,
                                ),
                                size = Size(size.width, headerPx),
                                blendMode = BlendMode.DstIn,
                            )
                        } finally {
                            nativeCanvas.restoreToCount(save)
                        }
                    }
                },
        ) {
            if (searching) {
                IosAppLibraryAlphabeticalList(
                    apps = visibleApps,
                    query = searchField.text.toString().trim(),
                    listState = listState,
                    topPadding = topBarContentHeight,
                    bottomPadding = navBarBottom + 24.dp,
                    badgeFor = badgeFor,
                    onLaunch = onLaunchEntry,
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
                            val holder = remember(pod.id) {
                                podGeometries.getOrPut(pod.id) { PodGeometryHolder() }
                            }
                            IosCategoryPodCard(
                                pod = pod,
                                podSize = podSize,
                                glassTint = podGlassTint,
                                badgeFor = badgeFor,
                                cardAlpha = if (isSelected) 0f else 1f,
                                geometryHolder = holder,
                                onLaunch = onLaunchEntry,
                                onExpand = onExpandPod,
                            )
                        }
                    }
                }
            }
        }

        // Top-strip progressive blur over scrolled pods/list ONLY (`bodyBackdrop` has transparent
        // background, so it NEVER fades or brightens the full-screen blurred/dimmed wallpaper behind).
        if (usesBackdrop) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(topBarContentHeight + 24.dp)
                    .graphicsLayer {
                        if (presentedPod != null) {
                            val z = libraryZoom.value.coerceIn(0f, 1f)
                            alpha = (1f - z * 1.35f).coerceIn(0f, 1f)
                        }
                    }
                    .progressiveBlurBackdrop(
                        backdrop = bodyBackdrop,
                        active = scrollContentBlurActive,
                        alpha = { scrollFadeProgress },
                        maxRadius = 10.dp,
                        bottomEdge = false,
                    ),
            )
        }

        // Floating top Search Bar (`_updateSearchBarForZoomFraction:`): samples static wallpaper
        // pyramid directly at rest (`SharedStaticMipPyramid`), and combined top strip when scrolled.
        val searchBackdrop = if (usesBackdrop && scrollContentBlurActive) combinedTopBackdrop else parentBackdrop
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .graphicsLayer {
                    if (presentedPod != null) {
                        val z = libraryZoom.value.coerceIn(0f, 1f)
                        val s = 1f - 0.20f * z
                        scaleX = s
                        scaleY = s
                        translationY = (1f - s) * metrics.size.height * 0.25f
                        alpha = (1f - z * 1.35f).coerceIn(0f, 1f)
                    }
                },
        ) {
            CompositionLocalProvider(
                LocalGlassBackdrop provides searchBackdrop,
                LocalBlurBackdrop provides if (usesBackdrop && scrollContentBlurActive) combinedTopBackdrop else LocalBlurBackdrop.current,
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
                sourceGeometry = presentedGeometry ?: podGeometries[pod.id]?.snapshot(),
                podGlassTint = podGlassTint,
                zoomProgress = { libraryZoom.value },
                iconProgress = { iconZoom.value },
                statusBarTop = statusBarTop,
                navBarBottom = navBarBottom,
                metrics = metrics,
                badgeFor = badgeFor,
                onLaunch = onLaunchEntry,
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
    val searchShape = remember { ContinuousRoundedRectangle(24.dp) }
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
            shape = searchShape,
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
    geometryHolder: PodGeometryHolder,
    onLaunch: (AppEntry, android.graphics.Rect?) -> Unit,
    onExpand: (AppLibraryPod) -> Unit,
) {
    val cornerRadius = podSize * IOS_WIDGET_CORNER_RATIO
    val podShape = remember(cornerRadius) { ContinuousRoundedRectangle(cornerRadius) }
    val expandThis = remember(pod, onExpand) { { onExpand(pod) } }
    val pad = (podSize * 0.088f).coerceIn(10.dp, 16.dp)
    val gap = (podSize * 0.072f).coerceIn(8.dp, 13.dp)
    val cellSize = ((podSize - pad * 2 - gap) / 2f).coerceAtLeast(36.dp)
    val miniGap = (cellSize * 0.09f).coerceAtLeast(3.dp)
    val miniSize = ((cellSize - miniGap) / 2f).coerceAtLeast(14.dp)
    val hasMore = pod.apps.size > 4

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
                    geometryHolder.podRect = coords.boundsInRoot()
                },
            shape = podShape,
            material = NavigationGlassMaterial.Clear,
            frostRadius = 10.dp,
            tintColor = glassTint,
            onClick = expandThis,
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(pad),
                verticalArrangement = Arrangement.spacedBy(gap),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(gap),
                ) {
                    PodAppSlot(pod.apps.getOrNull(0), cellSize, badgeFor, { geometryHolder.slotRects[0] = it }, onLaunch)
                    PodAppSlot(pod.apps.getOrNull(1), cellSize, badgeFor, { geometryHolder.slotRects[1] = it }, onLaunch)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(gap),
                ) {
                    PodAppSlot(pod.apps.getOrNull(2), cellSize, badgeFor, { geometryHolder.slotRects[2] = it }, onLaunch)
                    if (hasMore) {
                        Column(
                            modifier = Modifier
                                .size(cellSize)
                                .onGloballyPositioned { coords ->
                                    geometryHolder.clusterCenter = coords.boundsInRoot().center
                                }
                                .pressScale(expandThis),
                            verticalArrangement = Arrangement.spacedBy(miniGap),
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(miniGap)) {
                                PodMiniSlot(pod.apps.getOrNull(3), miniSize) { geometryHolder.slotRects[3] = it }
                                PodMiniSlot(pod.apps.getOrNull(4), miniSize) { geometryHolder.slotRects[4] = it }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(miniGap)) {
                                PodMiniSlot(pod.apps.getOrNull(5), miniSize) { geometryHolder.slotRects[5] = it }
                                PodMiniSlot(pod.apps.getOrNull(6), miniSize) { geometryHolder.slotRects[6] = it }
                            }
                        }
                    } else {
                        PodAppSlot(pod.apps.getOrNull(3), cellSize, badgeFor, { geometryHolder.slotRects[3] = it }, onLaunch)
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
    zoomProgress: () -> Float,
    iconProgress: () -> Float,
    statusBarTop: Dp,
    navBarBottom: Dp,
    metrics: Geometry,
    badgeFor: (AppEntry) -> Int,
    onLaunch: (AppEntry, android.graphics.Rect?) -> Unit,
    onDismiss: () -> Unit,
) {
    val density = metrics.density
    val screenW = metrics.size.width / density
    val horizontalPad = 24.dp
    val colGap = 14.dp
    val cellW = (screenW.dp - horizontalPad * 2 - colGap * 3) / 4f
    val iconDp = minOf((metrics.icon / density).dp, cellW.coerceAtMost(64.dp))
    val iconPx = iconDp.value * density
    val sourceRect = sourceGeometry?.podRect
    val clusterCenter = sourceGeometry?.clusterCenter ?: sourceRect?.center ?: Offset(
        metrics.size.width * 0.5f, metrics.size.height * 0.5f,
    )
    val showPodPlate by remember(sourceRect) {
        derivedStateOf { sourceRect != null && zoomProgress() < 0.46f }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(interactionSource = null, indication = null, onClick = onDismiss),
    ) {
        if (sourceRect != null && showPodPlate) {
            val startW = sourceRect.width / density
            val startH = sourceRect.height / density
            val startCorner = minOf(startW, startH) * IOS_WIDGET_CORNER_RATIO
            val plateShape = remember(startCorner) { ContinuousRoundedRectangle(startCorner.dp) }
            val targetScaleX = ((screenW - startW) * 0.45f) / startW.coerceAtLeast(1f)
            val targetScaleY = ((screenW - startH) * 0.45f) / startH.coerceAtLeast(1f)
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset {
                        IntOffset(sourceRect.left.roundToInt(), sourceRect.top.roundToInt())
                    }
                    .size(startW.dp, startH.dp)
                    .graphicsLayer {
                        val z = zoomProgress().coerceIn(0f, 1f)
                        alpha = (1f - z * 2.2f).coerceIn(0f, 1f)
                        scaleX = 1f + targetScaleX * z
                        scaleY = 1f + targetScaleY * z
                        translationX = (metrics.size.width * 0.5f - sourceRect.center.x) * z * 0.45f
                        translationY = (metrics.size.height * 0.42f - sourceRect.center.y) * z * 0.45f
                    },
            ) {
                IosGlassChrome(
                    modifier = Modifier.fillMaxSize(),
                    shape = plateShape,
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
                            val p = iconProgress().coerceIn(0f, 1f)
                            alpha = ((p - 0.15f) / 0.70f).coerceIn(0f, 1f)
                            if (firstOrigin != null) {
                                translationY = (1f - p) * 24f * density
                            }
                        },
                )
            }
            itemsIndexed(pod.apps, key = { _, e -> e.key.key }) { index, entry ->
                var iconRect by remember(entry.key) { mutableStateOf<android.graphics.Rect?>(null) }
                var targetCenter by remember(entry.key) { mutableStateOf<Offset?>(null) }
                val originSlot = sourceGeometry?.slotRects?.get(index)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .graphicsLayer {
                            val p = iconProgress().coerceIn(0f, 1f)
                            val remaining = 1f - p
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
                        modifier = Modifier.graphicsLayer { alpha = iconProgress().coerceIn(0f, 1f) },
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
