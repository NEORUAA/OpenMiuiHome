package com.miui.home.theme.ios

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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
import com.miui.home.ui.setHomeBlur
import io.github.neoruaa.glasmio.core.LocalGlassAppearance
import io.github.neoruaa.glasmio.glass.LocalBlurBackdrop
import io.github.neoruaa.glasmio.glass.LocalGlassBackdrop
import io.github.neoruaa.glasmio.glass.NavigationGlassMaterial
import io.github.neoruaa.glasmio.glass.progressiveBlurBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.layerBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberCombinedBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberLayerBackdrop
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

/**
 * Rightmost Home Screen page replicating iOS 27.2 App Library (`SBHLibraryViewController`,
 * `configureAppLibraryConfiguration`, `SBHLibraryPodOpenSettings`, `SBHLibraryPodCloseSettings`).
 *
 * - Full-bleed edge-to-edge scrolling underneath both the top Search Bar and bottom navigation bar
 * - Top Search Bar backed by Glasmio's progressive edge blur (`Modifier.progressiveBlurBackdrop`)
 * - 2-column Clear Liquid Glass category pods (`Suggestions`, `Recently Added`, `DrawerCategories`)
 * - Hero zoom open & close animation from/to the exact tapped category pod bounds
 * - Respects `Preference.IOS_LIBRARY_BADGES` (`Show in App Library`)
 */
@Composable
internal fun IosAppLibraryPage(
    ui: Interactions,
    state: HomeState,
    catalog: Catalog,
    metrics: Geometry,
    modifier: Modifier = Modifier,
) {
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
    val podProgress = remember { Animatable(0f) }
    val podBounds = remember { mutableStateMapOf<String, Rect>() }
    LaunchedEffect(expandedPod?.id) {
        val target = expandedPod
        if (target != null) {
            presentedPod = target
            // `SBHLibraryPodOpenSettings`: mass = 1.0, stiffness = 323.401, damping = 28.78 (ζ ≈ 0.80)
            podProgress.animateTo(1f, spring(dampingRatio = 0.80f, stiffness = 323.4f))
        } else if (presentedPod != null) {
            // `SBHLibraryPodCloseSettings`: mass = 1.0, stiffness = 298.54, damping = 29.72 (ζ ≈ 0.86)
            podProgress.animateTo(0f, spring(dampingRatio = 0.86f, stiffness = 298.5f))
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

    val topBlurAlpha by remember(searching, gridState, listState) {
        derivedStateOf {
            val offset = if (searching) {
                if (listState.firstVisibleItemIndex > 0) 1f
                else (listState.firstVisibleItemScrollOffset / 48f).coerceIn(0f, 1f)
            } else {
                if (gridState.firstVisibleItemIndex > 0) 1f
                else (gridState.firstVisibleItemScrollOffset / 48f).coerceIn(0f, 1f)
            }
            0.55f + 0.45f * offset
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        // Full-bleed edge-to-edge scrolling body sampled by the top progressive blur header.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val blur = 18f * podProgress.value.coerceIn(0f, 1f)
                    setHomeBlur(blur)
                }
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
                            val podAlpha = if (presentedPod?.id == pod.id) {
                                (1f - podProgress.value * 4f).coerceIn(0f, 1f)
                            } else 1f
                            IosCategoryPodCard(
                                pod = pod,
                                podSize = podSize,
                                badgeFor = ::badgeFor,
                                cardAlpha = podAlpha,
                                onMeasured = { rect -> podBounds[pod.id] = rect },
                                onLaunch = ::launchEntry,
                                onExpand = { expandedPod = pod },
                            )
                        }
                    }
                }
            }
        }

        // Top floating Search Bar over Glasmio's progressive top-edge blur.
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .graphicsLayer {
                    alpha = (1f - podProgress.value * 2.5f).coerceIn(0f, 1f)
                },
        ) {
            if (usesBackdrop) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .progressiveBlurBackdrop(
                            backdrop = combinedTopBackdrop,
                            active = true,
                            alpha = { topBlurAlpha },
                            bottomEdge = false,
                        ),
                )
            }
            CompositionLocalProvider(
                LocalGlassBackdrop provides if (usesBackdrop) combinedTopBackdrop else parentBackdrop,
                LocalBlurBackdrop provides if (usesBackdrop) combinedTopBackdrop else LocalBlurBackdrop.current,
            ) {
                IosAppLibrarySearchBar(
                    searching = searching,
                    field = searchField,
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

        // Expanded category pod with iOS 27 hero zoom morph from/to the tapped pod bounds.
        presentedPod?.let { pod ->
            IosExpandedPodSurface(
                pod = pod,
                sourceBounds = podBounds[pod.id],
                progress = podProgress.value,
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
    badgeFor: (AppEntry) -> Int,
    cardAlpha: Float,
    onMeasured: (Rect) -> Unit,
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

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(podSize)
            .graphicsLayer { alpha = cardAlpha },
    ) {
        IosGlassChrome(
            modifier = Modifier
                .size(podSize)
                .onGloballyPositioned { coords -> onMeasured(coords.boundsInRoot()) },
            shape = ContinuousRoundedRectangle(cornerRadius),
            material = NavigationGlassMaterial.Clear,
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
                    PodAppSlot(pod.apps.getOrNull(0), cellSize, badgeFor, onLaunch)
                    PodAppSlot(pod.apps.getOrNull(1), cellSize, badgeFor, onLaunch)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(gap),
                ) {
                    PodAppSlot(pod.apps.getOrNull(2), cellSize, badgeFor, onLaunch)
                    if (hasMore) {
                        Column(
                            modifier = Modifier
                                .size(cellSize)
                                .pressScale(onExpand),
                            verticalArrangement = Arrangement.spacedBy(miniGap),
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(miniGap)) {
                                pod.apps.getOrNull(3)?.let { AppIcon(it, miniSize, dynamic = false) }
                                    ?: Spacer(Modifier.size(miniSize))
                                pod.apps.getOrNull(4)?.let { AppIcon(it, miniSize, dynamic = false) }
                                    ?: Spacer(Modifier.size(miniSize))
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(miniGap)) {
                                pod.apps.getOrNull(5)?.let { AppIcon(it, miniSize, dynamic = false) }
                                    ?: Spacer(Modifier.size(miniSize))
                                pod.apps.getOrNull(6)?.let { AppIcon(it, miniSize, dynamic = false) }
                                    ?: Spacer(Modifier.size(miniSize))
                            }
                        }
                    } else {
                        PodAppSlot(pod.apps.getOrNull(3), cellSize, badgeFor, onLaunch)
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
private fun PodAppSlot(
    entry: AppEntry?,
    size: Dp,
    badgeFor: (AppEntry) -> Int,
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
 * Expanded iOS 27.2 App Library category folder (`SBHLibraryCategoryPodBackgroundView` /
 * `SBHLibraryPodOpenSettings`): zooms smoothly out of and back into the tapped pod card
 * into an open Clear Liquid Glass rounded container with category title above and 4-column grid.
 */
@Composable
private fun IosExpandedPodSurface(
    pod: AppLibraryPod,
    sourceBounds: Rect?,
    progress: Float,
    metrics: Geometry,
    badgeFor: (AppEntry) -> Int,
    onLaunch: (AppEntry, android.graphics.Rect?) -> Unit,
    onDismiss: () -> Unit,
) {
    val clamped = progress.coerceIn(0f, 1f)
    val screenW = metrics.size.width / metrics.density
    val screenH = metrics.size.height / metrics.density
    val cardWidthDp = (screenW - 44f).coerceIn(310f, 366f).dp
    val rowCount = ((pod.apps.size + 3) / 4).coerceIn(2, 4)
    val cardHeightDp = (rowCount * 96f + 44f).coerceIn(cardWidthDp.value * 0.92f, screenH * 0.58f).dp
    val cellW = (cardWidthDp - 40.dp) / 4f
    val iconDp = minOf((metrics.icon / metrics.density).dp, (cellW * 0.78f).coerceAtMost(58.dp))
    val cardWidthPx = cardWidthDp.value * metrics.density
    val cardHeightPx = cardHeightDp.value * metrics.density
    val startScaleX = sourceBounds?.let { (it.width / cardWidthPx).coerceIn(0.25f, 0.9f) } ?: 0.48f
    val startScaleY = sourceBounds?.let { (it.height / cardHeightPx).coerceIn(0.25f, 0.9f) } ?: 0.48f
    val titleAlpha = ((clamped - 0.15f) / 0.65f).coerceIn(0f, 1f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.18f * clamped))
            .clickable(interactionSource = null, indication = null, onClick = onDismiss),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .width(cardWidthDp)
                .graphicsLayer {
                    scaleX = startScaleX + (1f - startScaleX) * clamped
                    scaleY = startScaleY + (1f - startScaleY) * clamped
                    alpha = (clamped / 0.14f).coerceIn(0f, 1f)
                    if (sourceBounds != null) {
                        val remaining = 1f - clamped
                        translationX = (sourceBounds.center.x - metrics.size.width * 0.5f) * remaining
                        translationY = (sourceBounds.center.y - metrics.size.height * 0.5f) * remaining
                    }
                },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = pod.title,
                color = Color.White,
                fontSize = 34.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Start,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp)
                    .padding(bottom = 14.dp)
                    .graphicsLayer { alpha = titleAlpha },
            )
            IosGlassChrome(
                modifier = Modifier
                    .size(cardWidthDp, cardHeightDp)
                    .clickable(interactionSource = null, indication = null) {},
                shape = ContinuousRoundedRectangle(IOS_FOLDER_EXPANDED_RADIUS),
                material = NavigationGlassMaterial.Clear,
                frostRadius = 3.dp,
            ) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    items(pod.apps, key = { it.key.key }) { entry ->
                        var iconRect by remember(entry.key) { mutableStateOf<android.graphics.Rect?>(null) }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.pressScale { onLaunch(entry, iconRect) },
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(iconDp)
                                    .onGloballyPositioned { coords ->
                                        val b = coords.boundsInRoot()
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
                                modifier = Modifier.graphicsLayer { alpha = titleAlpha },
                                color = Color.White,
                            )
                        }
                    }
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
