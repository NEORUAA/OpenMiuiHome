package com.miui.home.theme.ios

import android.annotation.SuppressLint
import android.graphics.PixelFormat
import android.os.Build
import android.util.LruCache
import android.view.WindowManager.LayoutParams
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.kyant.capsule.ContinuousRoundedRectangle
import com.miui.home.R
import com.miui.home.launcher.AssistantOverlay
import com.miui.home.launcher.Launcher
import com.miui.home.ui.FolderMotion
import com.miui.home.ui.Geometry
import com.miui.home.ui.WallpaperBlurLayer
import com.miui.home.ui.at
import com.miui.home.ui.blurEffect
import com.miui.home.ui.drawWallpaper
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.core.GlassAppearance
import io.github.neoruaa.glasmio.glass.GlassSurface
import io.github.neoruaa.glasmio.glass.GlasmioBackdropProvider
import io.github.neoruaa.glasmio.glass.LocalGlassBackdrop
import io.github.neoruaa.glasmio.glass.NavigationGlassMaterial
import io.github.neoruaa.glasmio.glass.nativeControlGlass
import io.github.neoruaa.glasmio.glass.rememberSharedGlassBackdrop
import io.github.neoruaa.glasmio.glass.render.Backdrop
import io.github.neoruaa.glasmio.glass.render.BackdropLuminance
import io.github.neoruaa.glasmio.glass.render.backdrops.conditionalLayerBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.layerBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberCanvasBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberCombinedBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberLayerBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberStaticLayerBackdrop
import io.github.neoruaa.glasmio.glass.render.drawBackdrop
import io.github.neoruaa.glasmio.glass.render.effects.blur
import io.github.neoruaa.glasmio.glass.render.effects.colorFilter
import io.github.neoruaa.glasmio.glass.render.effects.lens
import io.github.neoruaa.glasmio.glass.render.highlight.Highlight
import io.github.neoruaa.glasmio.glass.render.highlight.HighlightStyle
import io.github.neoruaa.glasmio.glass.render.rememberBackdropLuminance
import io.github.neoruaa.glasmio.glass.trackBackdropPosition
import kotlin.math.min
import kotlin.math.roundToInt

/** True when the active launcher surface is rendering with the Glasmio iOS 27.2 theme. */
internal val LocalIosAppearance = staticCompositionLocalOf { false }

private val LocalAppWindow = staticCompositionLocalOf { false }

internal enum class IosGlass { Dock, Search, Folder, Library, Widget, CloseBox }

/** UIView+SBH uses the medium dock variant only for the platter, and automatic size for the pill. */
internal data class IosGlassOptics(val radius: Float, val height: Float, val amount: Float, val opacity: Float)

internal fun IosGlass.optics(extent: Float, dark: Boolean): IosGlassOptics = when (this) {
    IosGlass.Dock -> IosGlassOptics(.75f, 20f, 60f, .2f)
    IosGlass.Search -> IosGlassOptics(.75f, min(20f, extent * .2f), min(60f, extent * if (dark) .44f else .4f), .2f)
    IosGlass.Widget -> IosGlassOptics(1f, 20f, 60f, 0f)
    IosGlass.CloseBox -> IosGlassOptics(.75f, 0f, 0f, 0f)
    IosGlass.Folder, IosGlass.Library -> IosGlassOptics(.75f, min(20f, extent * .36f), min(60f, extent * .65f), 0f)
}

/** Convert the Glasmio Clear face to the measured glassBackground luminance and chroma endpoints. */
private fun IosGlass.face(dark: Boolean, expanded: Float, appWindow: Boolean): ColorFilter {
    fun matrix(black: Float, white: Float, saturation: Float, fill: Float = 0f): ColorFilter {
        val gain = 1f - fill
        val luma = (white - black) / (1.08f - .125f)
        val chroma = saturation / 1.06f * gain
        val delta = luma * gain - chroma
        val r = .2126f * delta
        val g = .7152f * delta
        val b = .0722f * delta
        val bias = 255f * (black - .125f * luma) * gain
        // The foreground window only owns the optical overlay. Its live image is below it.
        val coverage = if (appWindow) black else 1f
        return ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(
            r + chroma, g, b, 0f, bias,
            r, g + chroma, b, 0f, bias,
            r, g, b + chroma, 0f, bias,
            0f, 0f, 0f, coverage, 0f,
        )))
    }
    return when (this) {
        IosGlass.Dock, IosGlass.Search ->
            if (dark) matrix(.075f, 1f, 1.06f, .1f) else matrix(.125f, 1.03f, 1.05f)
        IosGlass.Folder -> matrix(.12f + .005f * expanded, .97f + .11f * expanded, 1.06f)
        IosGlass.Library -> matrix(.12f, .97f, 1.06f)
        IosGlass.Widget -> if (dark) matrix(.05f, .3f, .8f) else matrix(.12f, .8f, 1.2f)
        IosGlass.CloseBox -> matrix(.15f, .96f, 1.06f)
    }
}

private val clearEdge = Highlight.Default.copy(style = HighlightStyle.Default(
    clear = true, blendMode = if (Build.VERSION.SDK_INT >= 36) BlendMode.SrcOver else BlendMode.Plus,
))

/** Shared Glasmio capture, SDF lens and coverage. The scene owns wallpaper blur and dimming. */
@Composable
internal fun IosDesktopGlass(
    modifier: Modifier,
    shape: Shape,
    kind: IosGlass,
    expanded: Float = 0f,
    luminance: BackdropLuminance? = null,
    contentAlignment: Alignment = Alignment.Center,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit = {},
) {
    val backdrop = LocalGlassBackdrop.current
    val dark = GlasmioTheme.colors.isDark
    val appWindow = LocalAppWindow.current
    val layer = remember(backdrop, shape, kind, dark, expanded, luminance, appWindow) {
        val face = kind.face(dark, expanded, appWindow)
        Modifier.drawBackdrop(
            backdrop = backdrop,
            luminanceState = luminance,
            shape = { shape },
            samplingScale = { _, _ -> if (kind == IosGlass.Widget) .25f else .5f },
            effects = {
                val profile = kind.optics(size.minDimension / density, dark)
                nativeControlGlass(dark, 1f, material = NavigationGlassMaterial.Clear) {
                    blur(profile.radius * density)
                    lens(profile.height * density, profile.amount * density, refractionOpacity = profile.opacity)
                }
                colorFilter(face)
            },
            shadow = null,
            highlight = { clearEdge },
        )
    }
    val action = if (onClick == null) Modifier else Modifier.clickable(
        interactionSource = null, indication = null, onClick = onClick,
    )
    Box(modifier.then(layer).then(action), contentAlignment = contentAlignment, content = content)
}

private data class HighlightGeometry(
    val shape: Shape,
    val size: androidx.compose.ui.geometry.Size,
    val density: Float,
    val fontScale: Float,
    val direction: LayoutDirection,
)

// Invoke only Glasmio's draw routine. Its shader and vibrant blender can be reused
// for equal outlines while each invocation still blends into the current artwork.
private class ArtworkHighlights : LruCache<HighlightGeometry, DrawModifierNode>(16) {
    @Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")
    override fun create(key: HighlightGeometry): DrawModifierNode {
        val provider = io.github.neoruaa.glasmio.glass.render.internal.ShapeProvider { key.shape }
        return io.github.neoruaa.glasmio.glass.render.highlight.HighlightElement(provider) { clearEdge }.create()
    }
}

private val LocalArtworkHighlights = staticCompositionLocalOf<ArtworkHighlights?> { null }

@Composable
internal fun Modifier.iosGlassHighlight(shape: Shape, clipContent: Boolean = true): Modifier {
    val highlights = LocalArtworkHighlights.current ?: remember { ArtworkHighlights() }
    return then(remember(shape, clipContent, highlights) {
        val surface = Modifier.drawWithCache {
            val painter = highlights.get(HighlightGeometry(shape, size, density, fontScale, layoutDirection))
            onDrawWithContent { with(painter) { draw() } }
        }
        if (clipContent) surface.clip(shape) else surface
    })
}

/**
 * Shared single-record static wallpaper [GraphicsLayer] owned by [IosWallpaperBackdropHost] so
 * `WallpaperSample` (Folder / App Library / Overview blur) reuses the exact same backing layer
 * without allocating or redrawing a second wallpaper backdrop.
 */
internal class IosWallpaperSource(val layer: GraphicsLayer) {
    var covered by mutableStateOf<State<Boolean>?>(null)
}

internal val LocalIosWallpaper = staticCompositionLocalOf<IosWallpaperSource?> { null }
internal val LocalIosPillLuminance = compositionLocalOf<BackdropLuminance?> { null }

/** Window type 2997 floats above another task. SurfaceFlinger owns the live underlay,
 * and the local platter supplies Glasmio's lens and accessory views with a common source. */
@SuppressLint("RestrictedApi")
@Composable
internal fun IosAppDockHost(
    metrics: Geometry,
    dark: Boolean,
    offsetY: () -> Float,
    library: IosLibraryMotion?,
    libraryContent: @Composable (IosLibraryMotion) -> Unit,
    content: @Composable () -> Unit,
) {
    val dock = requireNotNull(metrics.iosMetrics?.floatingDock)
    val radius = (dock.radius / metrics.density).dp
    val shape = remember(radius) { ContinuousRoundedRectangle(radius) }
    val backdrop = rememberLayerBackdrop()
    val appearance = remember { GlassAppearance(liquidGlassEnabled = true, adaptiveColorScheme = false) }
    GlasmioTheme(isDark = dark, appearance = appearance) {
        CompositionLocalProvider(
            LocalIosAppearance provides true,
            LocalArtworkHighlights provides remember { ArtworkHighlights() },
            LocalAppWindow provides true,
        ) {
            if (library != null) {
                WallpaperBlurLayer(0.dp, Modifier.fillMaxSize()) { 30f * library.background }
                Spacer(Modifier.fillMaxSize().drawBehind {
                    drawRect(Color.Black, alpha = .25f * library.background)
                })
            }
            GlasmioBackdropProvider(backdrop) {
                Box(Modifier.fillMaxSize().graphicsLayer {
                    translationY = offsetY() + dock.hiddenTranslation * (library?.dock ?: 0f)
                }) {
                    if (!dock.empty) {
                        Box(Modifier.at(dock.rect, metrics).dropShadow(shape) {
                            this.radius = dock.shadowRadius
                            offset = Offset(0f, dock.shadowOffset)
                            color = Color.Black
                            alpha = .15f
                        }) {
                            WallpaperBlurLayer(24.dp, radius, Modifier.matchParentSize())
                            val tint = if (dark) Color(0x42373739) else Color(0x2897979D)
                            Spacer(Modifier.matchParentSize().layerBackdrop(backdrop)
                                .trackBackdropPosition(backdrop).background(tint, shape))
                        }
                    }
                    content()
                }
            }
            if (library != null) {
                // Only the highlights and Clear tint are local. The compositor supplies the live task.
                GlasmioBackdropProvider(rememberCanvasBackdrop(Color.White)) { libraryContent(library) }
            }
        }
    }
}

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
        val wallpaper = remember(backdrop) { IosWallpaperSource(backdrop.graphicsLayer) }
        // The resting pill covers a fixed wallpaper region. Invalidate its sample only when
        // the wallpaper or display configuration changes, even if the pager disposes the Dock.
        val pillLuminance = if (wallpaperImage != null) {
            key(wallpaperImage, LocalConfiguration.current) { rememberBackdropLuminance() }
        } else null
        GlasmioBackdropProvider(backdrop = backdrop) {
            Box(Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            // The filter already draws this opaque source. Keep it recorded for
                            // the glass and the Assistant without a second full-screen blend.
                            alpha = if (wallpaper.covered?.value == true) 0f else 1f
                        }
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
                    LocalArtworkHighlights provides remember { ArtworkHighlights() },
                    LocalIosWallpaper provides wallpaper.takeIf { wallpaperImage != null },
                    LocalIosPillLuminance provides pillLuminance,
                ) {
                    content()
                }
            }
        }
    }
}

internal class IosScene(val capture: Modifier, val backdrop: Backdrop)

/**
 * Personal Assistant can apply its blur across the entire display, including the exposed
 * part of Home. Replay only that slice above the service while the two pages share the screen.
 * The service keeps focus and touch ownership throughout the slide.
 */
@Composable
internal fun Modifier.iosAssistantHomeSlice(launcher: Launcher, assistant: AssistantOverlay): Modifier {
    val sliding by remember(assistant) {
        derivedStateOf { assistant.progress > 0f && assistant.progress < 1f }
    }
    if (!sliding || assistant.blurMode == AssistantOverlay.Blur.NONE) return this
    val wallpaper = LocalIosWallpaper.current?.layer ?: return this
    val foreground = rememberLayerBackdrop()
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    LifecycleStartEffect(launcher, wallpaper, rtl) {
        val manager = launcher.windowManager
        val page = ComposeView(launcher).apply {
            setViewTreeLifecycleOwner(launcher)
            setViewTreeSavedStateRegistryOwner(launcher)
            setContent {
                Canvas(Modifier.fillMaxSize()) {
                    val layer = foreground.graphicsLayer
                    if (layer.isReleased || wallpaper.isReleased || layer.size == IntSize.Zero) return@Canvas
                    val edge = assistant.progress * size.width
                    clipRect(left = if (rtl) 0f else edge, right = if (rtl) size.width - edge else size.width) {
                        drawLayer(wallpaper)
                        drawLayer(layer)
                    }
                }
            }
        }
        val params = LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT, LayoutParams.TYPE_APPLICATION,
            LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_NOT_TOUCHABLE or
                LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS or
                LayoutParams.FLAG_HARDWARE_ACCELERATED or LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            fitInsetsTypes = 0
            softInputMode = LayoutParams.SOFT_INPUT_ADJUST_NOTHING
            layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            windowAnimations = 0
            title = launcher.getString(R.string.app_name)
        }
        val attached = runCatching { manager.addView(page, params) }.isSuccess
        onStopOrDispose {
            if (attached) manager.removeViewImmediate(page)
        }
    }
    return layerBackdrop(foreground, reuseContent = true)
}

/** Apply the group opacity and color transform to the same layer that owns the blur.
 * A separate alpha or color-filter layer would rasterize the entire scene twice. */
internal fun Modifier.iosSceneBlur(
    radius: () -> Float,
    opacity: () -> Float = { 1f },
    filter: (() -> ColorFilter?)? = null,
) = drawWithCache {
    val reduced = obtainGraphicsLayer()
    val width = size.width
    val height = size.height
    onDrawWithContent {
        val px = radius() * density
        val alpha = opacity().coerceIn(0f, 1f)
        val color = filter?.invoke()
        if (width < 1f || height < 1f || (px < 1f && alpha == 1f && color == null)) {
            drawContent()
            return@onDrawWithContent
        }
        val divisor = when {
            px < 4f -> 1f
            px < 12f -> 2f
            else -> 4f
        }
        val sample = IntSize((width / divisor).roundToInt().coerceAtLeast(1), (height / divisor).roundToInt().coerceAtLeast(1))
        val sx = sample.width / width
        val sy = sample.height / height
        reduced.record(size = sample) {
            scale(sx, sy, Offset.Zero) { this@onDrawWithContent.drawContent() }
        }
        reduced.renderEffect = if (px >= 1f) blurEffect(px / divisor) else null
        reduced.alpha = alpha
        reduced.colorFilter = color
        scale(1f / sx, 1f / sy, Offset.Zero) { drawLayer(reduced) }
    }
}

/** Modal glass samples the rendered icons as well as the wallpaper, outside its own layer. */
@SuppressLint("RestrictedApi")
@Composable
internal fun rememberIosScene(
    underlay: IosScene? = null,
    captureHeight: Dp = Dp.Unspecified,
    opaque: State<Boolean>? = null,
): IosScene {
    val icons = rememberLayerBackdrop()
    val base = underlay?.backdrop ?: LocalGlassBackdrop.current
    val visibleBase = if (opaque == null) base else rememberBackdrop(base) { drawBase ->
        if (!opaque.value) drawBase()
    }
    val backdrop = rememberSharedGlassBackdrop(visibleBase, icons)
    return remember(icons, backdrop, captureHeight) {
        val capture = Modifier.conditionalLayerBackdrop(
            icons, captureEnabled = true, maxCaptureHeight = captureHeight, reuseContent = true,
        ).trackBackdropPosition(icons)
        IosScene(capture, backdrop)
    }
}

@Composable
internal fun WithIosScene(scene: IosScene?, content: @Composable () -> Unit) {
    if (scene == null) content() else GlasmioBackdropProvider(scene.backdrop, content)
}

/** SBFolderIconImageView samples the wallpaper. SBFolderBackgroundView sees the blurred
 * workspace as it opens. Mix those sources before a single clear lens, including reversals. */
@Composable
internal fun WithFolderScene(scene: IosScene?, motion: FolderMotion, content: @Composable () -> Unit) {
    if (scene == null) {
        content()
        return
    }
    val wallpaper = LocalGlassBackdrop.current
    val workspace = rememberBackdrop(scene.backdrop) { drawScene ->
        val alpha = (motion.backdrop * 255f).roundToInt()
        if (alpha == 255) {
            drawScene()
        } else if (alpha > 0) {
            val canvas = drawContext.canvas.nativeCanvas
            val checkpoint = canvas.saveLayerAlpha(null, alpha)
            drawScene()
            canvas.restoreToCount(checkpoint)
        }
    }
    GlasmioBackdropProvider(rememberCombinedBackdrop(wallpaper, workspace), content)
}

/** Shared Clear Liquid Glass surface helper for iOS 27.2 desktop chrome. */
@Composable
internal fun IosGlassChrome(
    modifier: Modifier = Modifier,
    shape: Shape = ContinuousRoundedRectangle(24.dp),
    material: NavigationGlassMaterial = NavigationGlassMaterial.Clear,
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
