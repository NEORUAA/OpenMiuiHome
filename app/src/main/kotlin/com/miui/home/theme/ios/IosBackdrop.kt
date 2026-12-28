package com.miui.home.theme.ios

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.capsule.ContinuousRoundedRectangle
import com.miui.home.ui.drawWallpaper
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.glass.GlassSurface
import io.github.neoruaa.glasmio.glass.GlasmioBackdropHost
import io.github.neoruaa.glasmio.glass.NavigationGlassMaterial

/** True when the active launcher surface is rendering with the Glasmio iOS 27.2 theme. */
internal val LocalIosAppearance = staticCompositionLocalOf { false }

/**
 * Installs Glasmio's [GlasmioTheme] and [GlasmioBackdropHost] over the live wallpaper bitmap
 * so Dock, Search Pill, Folders, Widgets, App Library pods, and Context Menus sample and refract
 * the actual wallpaper pixels through Glasmio's AGSL Liquid Glass pipeline.
 */
@Composable
internal fun IosWallpaperBackdropHost(
    wallpaperImage: ImageBitmap?,
    isDark: Boolean,
    wallpaperScale: () -> Float,
    content: @Composable BoxScope.() -> Unit,
) {
    GlasmioTheme(isDark = isDark) {
        GlasmioBackdropHost(
            modifier = Modifier.fillMaxSize(),
            sampledContent = {
                if (wallpaperImage != null) {
                    Canvas(
                        Modifier.fillMaxSize().graphicsLayer {
                            val s = wallpaperScale()
                            scaleX = s
                            scaleY = s
                        },
                    ) {
                        drawWallpaper(wallpaperImage)
                    }
                } else {
                    val colors = if (isDark) {
                        listOf(Color(0xFF141824), Color(0xFF1E263A), Color(0xFF10131C))
                    } else {
                        listOf(Color(0xFF6B8DD6), Color(0xFF8E9EAB), Color(0xFF4B6CB7))
                    }
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(colors)))
                }
            },
            overlayContent = {
                CompositionLocalProvider(LocalIosAppearance provides true) {
                    content()
                }
            },
        )
    }
}

/** Shared Liquid Glass surface helper for iOS 27.2 desktop chrome. */
@Composable
internal fun IosGlassChrome(
    modifier: Modifier = Modifier,
    shape: Shape = ContinuousRoundedRectangle(24.dp),
    material: NavigationGlassMaterial = NavigationGlassMaterial.RegularMedium,
    contentAlignment: Alignment = Alignment.Center,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit = {},
) {
    GlassSurface(
        modifier = modifier,
        shape = shape,
        material = material,
        contentAlignment = contentAlignment,
        onClick = onClick,
        content = content,
    )
}

internal const val IOS_ICON_CORNER_RATIO = 0.26f
internal const val IOS_WIDGET_CORNER_RATIO = 0.17f
internal val IOS_FOLDER_EXPANDED_RADIUS: Dp = 38.dp
