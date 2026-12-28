package com.miui.home.theme.ios

import android.annotation.SuppressLint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.capsule.ContinuousRoundedRectangle
import com.miui.home.ui.drawWallpaper
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.core.GlassAppearance
import io.github.neoruaa.glasmio.glass.GlassSurface
import io.github.neoruaa.glasmio.glass.GlasmioBackdropProvider
import io.github.neoruaa.glasmio.glass.NavigationGlassMaterial
import io.github.neoruaa.glasmio.glass.render.backdrops.layerBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberStaticLayerBackdrop
import io.github.neoruaa.glasmio.glass.trackBackdropPosition

/** True when the active launcher surface is rendering with the Glasmio iOS 27.2 theme. */
internal val LocalIosAppearance = staticCompositionLocalOf { false }

/**
 * Shared single-record static wallpaper [GraphicsLayer] owned by [IosWallpaperBackdropHost] so
 * `WallpaperSample` (Folder / App Library / Overview blur) reuses the exact same backing layer
 * without allocating or redrawing a second wallpaper backdrop.
 */
internal val LocalIosWallpaperLayer = staticCompositionLocalOf<GraphicsLayer?> { null }

/**
 * Installs Glasmio's [GlasmioTheme] and a single-pass static wallpaper backdrop (`staticContent = true`,
 * `reuseContent = true`) over the live wallpaper bitmap.
 *
 * Performance & power properties:
 * - Wallpaper is drawn and recorded ONCE (`reuseContent = true`) instead of twice per frame.
 * - Because `staticContent = true`, Glasmio's `SharedStaticMipPyramid` builds ONE shared GPU
 *   Gaussian mip pyramid per wallpaper revision, allowing all Dock, Search Pill, Folder, Widget,
 *   and App Library glass surfaces to skip per-surface mip downsample passes during swipes/scrolls.
 * - Reading [wallpaperScale] directly inside [Canvas] ensures zoom transitions invalidate and
 *   update the shared pyramid automatically while resting frames keep a constant revision (0 GPU cost).
 */
@SuppressLint("RestrictedApi")
@Composable
internal fun IosWallpaperBackdropHost(
    wallpaperImage: ImageBitmap?,
    isDark: Boolean,
    wallpaperScale: () -> Float,
    content: @Composable BoxScope.() -> Unit,
) {
    GlasmioTheme(
        isDark = isDark,
        appearance = GlassAppearance(
            liquidGlassEnabled = true,
            // Clear Liquid Glass (`NavigationGlassMaterial.Clear`) uses a single invariant optical
            // recipe (`ClearFills`) and HomeScreen already adapts text ink via `WallpaperPalette`.
            // Keeping per-surface adaptive luminance off avoids 30 Hz GPU-to-CPU `toImageBitmap()`
            // readbacks across every moving Dock/Folder/Widget/Pod card during swipes and scrolls.
            adaptiveColorScheme = false,
        ),
    ) {
        val backdrop = rememberStaticLayerBackdrop()
        GlasmioBackdropProvider(backdrop = backdrop) {
            Box(Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .layerBackdrop(backdrop, reuseContent = true)
                        .trackBackdropPosition(backdrop),
                ) {
                    if (wallpaperImage != null) {
                        Canvas(Modifier.fillMaxSize()) {
                            val s = wallpaperScale()
                            if (s != 1f) {
                                scale(s, s, center) { drawWallpaper(wallpaperImage) }
                            } else {
                                drawWallpaper(wallpaperImage)
                            }
                        }
                    } else {
                        Box(Modifier.fillMaxSize())
                    }
                }
                CompositionLocalProvider(
                    LocalIosAppearance provides true,
                    LocalIosWallpaperLayer provides if (wallpaperImage != null) backdrop.graphicsLayer else null,
                ) {
                    content()
                }
            }
        }
    }
}

/** Shared Clear Liquid Glass surface helper for iOS 27.2 desktop chrome. */
@Composable
internal fun IosGlassChrome(
    modifier: Modifier = Modifier,
    shape: Shape = ContinuousRoundedRectangle(24.dp),
    material: NavigationGlassMaterial = NavigationGlassMaterial.Clear,
    frostRadius: Dp? = null,
    tintColor: Color? = null,
    contentAlignment: Alignment = Alignment.Center,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit = {},
) {
    GlassSurface(
        modifier = modifier,
        shape = shape,
        material = material,
        frostRadius = frostRadius,
        navigationSurfaceColor = tintColor,
        navigationSurfaceAlphaMultiplier = if (tintColor != null) 1f else 1.25f,
        contentAlignment = contentAlignment,
        onClick = onClick,
        content = content,
    )
}

internal const val IOS_ICON_CORNER_RATIO = 0.26f
internal const val IOS_WIDGET_CORNER_RATIO = 0.17f
internal val IOS_FOLDER_EXPANDED_RADIUS: Dp = 38.dp
