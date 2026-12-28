package com.miui.home.theme.ios

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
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
import io.github.neoruaa.glasmio.glass.NavigationGlassMaterial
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
 * `configureAppLibraryConfiguration`, `SBHLibraryWaveOpenSettings`).
 *
 * - Top Liquid Glass search bar (`searchContinuousCornerRadius = 24 pt`) switching to A-Z list
 *   with Glasmio's `GlasmioSectionIndex`
 * - 2-column Liquid Glass category pods (`Suggestions`, `Recently Added`, and `DrawerCategories`)
 * - 2x2 interior grid: up to 3 directly launchable icons + 4th slot either 4th direct icon or
 *   2x2 mini-icon cluster expanding the category pod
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
    var searching by remember { mutableStateOf(false) }
    val searchField = rememberTextFieldState()
    val focusManager = LocalFocusManager.current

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

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.14f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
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
                    .padding(horizontal = 20.dp, vertical = 12.dp),
            )
            if (searching) {
                IosAppLibraryAlphabeticalList(
                    apps = visibleApps,
                    query = searchField.text.toString().trim(),
                    badgeFor = ::badgeFor,
                    onLaunch = ::launchEntry,
                    modifier = Modifier.weight(1f).fillMaxWidth().imePadding(),
                )
            } else {
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                    val horizontalPad = 20.dp
                    val colGap = 16.dp
                    val podWidth = ((maxWidth - horizontalPad * 2 - colGap) / 2f).coerceAtLeast(120.dp)
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = horizontalPad,
                            end = horizontalPad,
                            top = 6.dp,
                            bottom = 28.dp,
                        ),
                        horizontalArrangement = Arrangement.spacedBy(colGap),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                    ) {
                        items(pods, key = { it.id }) { pod ->
                            IosCategoryPodCard(
                                pod = pod,
                                podSize = podWidth,
                                badgeFor = ::badgeFor,
                                onLaunch = ::launchEntry,
                                onExpand = { expandedPod = pod },
                            )
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = expandedPod != null,
            enter = fadeIn(spring(dampingRatio = 0.80f, stiffness = 323.4f)),
            exit = fadeOut(spring(dampingRatio = 0.86f, stiffness = 298.5f)),
        ) {
            val activePod = expandedPod
            if (activePod != null) {
                IosExpandedPodOverlay(
                    pod = activePod,
                    metrics = metrics,
                    badgeFor = ::badgeFor,
                    onLaunch = { entry, rect ->
                        expandedPod = null
                        launchEntry(entry, rect)
                    },
                    onDismiss = { expandedPod = null },
                )
            }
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
            material = NavigationGlassMaterial.RegularSmall,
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
                    tint = Color.White.copy(alpha = 0.72f),
                )
                Spacer(Modifier.width(6.dp))
                if (searching) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (field.text.isEmpty()) {
                            Text(
                                text = stringResource(R.string.ios_app_library),
                                color = Color.White.copy(alpha = 0.56f),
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
                                tint = Color.White.copy(alpha = 0.65f),
                            )
                        }
                    }
                } else {
                    Text(
                        text = stringResource(R.string.ios_app_library),
                        color = Color.White.copy(alpha = 0.76f),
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
        modifier = Modifier.width(podSize),
    ) {
        IosGlassChrome(
            modifier = Modifier.size(podSize),
            shape = ContinuousRoundedRectangle(cornerRadius),
            material = NavigationGlassMaterial.RegularMedium,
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
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 4.dp),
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
    var rect by remember(entry.key) { mutableStateOf<android.graphics.Rect?>(null) }
    AppIcon(
        entry = entry,
        size = size,
        badge = badgeFor(entry),
        modifier = Modifier
            .onGloballyPositioned { coords ->
                val b = coords.boundsInRoot()
                rect = android.graphics.Rect(
                    b.left.roundToInt(), b.top.roundToInt(), b.right.roundToInt(), b.bottom.roundToInt(),
                )
            }
            .pressScale { onLaunch(entry, rect) },
    )
}

@Composable
private fun IosExpandedPodOverlay(
    pod: AppLibraryPod,
    metrics: Geometry,
    badgeFor: (AppEntry) -> Int,
    onLaunch: (AppEntry, android.graphics.Rect?) -> Unit,
    onDismiss: () -> Unit,
) {
    val scale by animateFloatAsState(
        targetValue = 1f,
        animationSpec = spring(dampingRatio = 0.80f, stiffness = 323.4f),
        label = "Pod open scale",
    )
    val iconDp = (metrics.icon / metrics.density).dp
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.44f))
            .clickable(interactionSource = null, indication = null, onClick = onDismiss)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = pod.title,
                color = Color.White,
                fontSize = 32.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(bottom = 18.dp),
            )
            IosGlassChrome(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(420.dp)
                    .clickable(interactionSource = null, indication = null) {},
                shape = ContinuousRoundedRectangle(IOS_FOLDER_EXPANDED_RADIUS),
                material = NavigationGlassMaterial.RegularLarge,
            ) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(18.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    items(pod.apps, key = { it.key.key }) { entry ->
                        var rect by remember(entry.key) { mutableStateOf<android.graphics.Rect?>(null) }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .onGloballyPositioned { coords ->
                                    val b = coords.boundsInRoot()
                                    rect = android.graphics.Rect(
                                        b.left.roundToInt(), b.top.roundToInt(), b.right.roundToInt(), b.bottom.roundToInt(),
                                    )
                                }
                                .pressScale { onLaunch(entry, rect) },
                        ) {
                            AppIcon(entry = entry, size = iconDp.coerceAtMost(56.dp), badge = badgeFor(entry))
                            Spacer(Modifier.height(4.dp))
                            IconLabel(
                                text = entry.title,
                                size = metrics.text,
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
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    Box(modifier) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 28.dp, top = 4.dp, bottom = 28.dp),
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
                    var rect by remember(entry.key) { mutableStateOf<android.graphics.Rect?>(null) }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .onGloballyPositioned { coords ->
                                val b = coords.boundsInRoot()
                                rect = android.graphics.Rect(
                                    b.left.roundToInt(), b.top.roundToInt(), b.right.roundToInt(), b.bottom.roundToInt(),
                                )
                            }
                            .clickable { onLaunch(entry, rect) }
                            .padding(vertical = 8.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        AppIcon(entry = entry, size = 44.dp, badge = badgeFor(entry))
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
                    .padding(end = 4.dp, top = 16.dp, bottom = 16.dp),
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
