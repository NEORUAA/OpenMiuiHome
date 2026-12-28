package com.miui.home.recents

import android.animation.ValueAnimator
import android.graphics.BitmapShader
import android.graphics.Rect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.view.Choreographer
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import com.miui.home.ui.AppIcon
import com.miui.home.ui.continuousPath
import androidx.compose.ui.platform.LocalContext
import com.miui.home.home
import com.miui.home.launcher.WidgetSnapshot
import java.time.LocalDateTime
import android.view.animation.LinearInterpolator
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.core.animation.doOnEnd
import com.miui.home.model.AppEntry
import com.miui.home.model.Catalog
import com.miui.home.model.Workspace

internal data class WindowSample(
    val pose: WindowPose,
    val blur: Float,
    val velocity: WindowPose = WindowPose.ZERO,
    val blurVelocity: Float = 0f,
)

/** Sample applied frames, including a finger-driven drag, in display pixels per second. */
internal class WindowHistory {
    private var time = 0L
    var current: WindowSample? = null
        private set

    fun record(pose: WindowPose, blur: Float, nanos: Long = System.nanoTime()) {
        val last = current
        val seconds = (nanos - time) / 1_000_000_000f
        if (last != null && seconds >= 0f && seconds < .002f) {
            current = last.copy(pose = pose, blur = blur)
            return
        }
        current = if (last == null || seconds !in .002f..0.12f) {
            WindowSample(pose, blur)
        } else {
            val velocity = pose.velocity(last.pose, seconds)
            WindowSample(pose, blur, velocity, (blur - last.blur) / seconds)
        }
        time = nanos
    }

    fun accept(sample: WindowSample) {
        current = sample
        time = System.nanoTime()
    }

    fun snapshot(): WindowSample? {
        val sample = current ?: return null
        if (System.nanoTime() - time < 80_000_000L) return sample
        return WindowSample(sample.pose, sample.blur)
    }
}

/** Convert a sampled frame between the display and its moving desktop parent. */
internal fun WindowSample.scaledAround(cx: Float, cy: Float, scale: Float, scaleVelocity: Float): WindowSample {
    val dx = pose.x - cx
    val dy = pose.y - cy
    return copy(
        pose = pose.copy(x = cx + dx * scale, y = cy + dy * scale,
            width = pose.width * scale, height = pose.height * scale),
        velocity = velocity.copy(
            x = velocity.x * scale + dx * scaleVelocity,
            y = velocity.y * scale + dy * scaleVelocity,
            width = velocity.width * scale + pose.width * scaleVelocity,
            height = velocity.height * scale + pose.height * scaleVelocity,
        ),
    )
}

@Stable
class HomeMotion {
    private class ReturnIcon(val cx: Float, val cy: Float, val target: HomeTransitions.IconTarget?, val animation: ValueAnimator) {
        val history = WindowHistory()
    }

    @Stable
    private class Layer(val token: Any) {
        var taskId = -1
        var itemId by mutableStateOf<Long?>(null)
        var entry by mutableStateOf<AppEntry?>(null)
        var widget by mutableStateOf<WidgetSnapshot?>(null)
        var amount by mutableFloatStateOf(0f)
        var task by mutableStateOf(false)
        var surfaceIcon by mutableStateOf(false)
        var pkg by mutableStateOf<String?>(null)
        var pose by mutableStateOf<WindowPose?>(null)
        var returning by mutableStateOf<ReturnIcon?>(null)
    }

    private val layers = mutableStateListOf<Layer>()
    private var driver: Any? = null
    private var scene = WorkspaceSpring(0f, false)
    private var frameTime = 0L
    private var speed = 1f
    private var sceneBlur by mutableFloatStateOf(0f)
    var scale by mutableFloatStateOf(1f)
        private set
    internal var scrollPixels by mutableFloatStateOf(0f)
    val blur by derivedStateOf { maxOf(sceneBlur, layers.lastOrNull { it.taskId < 0 }?.amount ?: 0f) }
    val taskExpansion by derivedStateOf { layers.lastOrNull { it.task }?.amount ?: 0f }
    val openingTask by derivedStateOf { layers.lastOrNull { it.task }?.taskId }
    val animating get() = layers.isNotEmpty() || sceneBlur != 0f || scale != 1f

    // A folder can take its icons back before the workspace has finished springing home.
    private val settleFrames = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (driver !== this) return
            advance(maxOf(frameTime, frameTimeNanos))
            if (scene.settled) driver = null else Choreographer.getInstance().postFrameCallback(this)
        }
    }

    private fun layer(token: Any) = layers.firstOrNull { it.token === token } ?: Layer(token).also(layers::add)

    fun frame(token: Any, amount: Float) {
        layer(token).amount = amount.coerceIn(0f, 1f)
    }

    internal fun begin(token: Any, source: WindowSample, away: Boolean, durationScale: Float,
        fromTask: Boolean = false, overview: Boolean = false, ios: Boolean = false) {
        val now = System.nanoTime()
        if (driver === settleFrames) Choreographer.getInstance().removeFrameCallback(settleFrames)
        if (driver == null) {
            scene = WorkspaceSpring(source.blur, fromTask, ios)
            frameTime = now
        }
        advance(now)
        scene.aim(away, overview)
        speed = durationScale.coerceAtLeast(.01f)
        driver = token
        layer(token)
    }

    private fun advance(now: Long) {
        scene.advance((now - frameTime) / 1_000_000_000f / speed)
        sceneBlur = scene.blur
        scale = scene.scale
        frameTime = now
    }

    internal fun window(token: Any, taskId: Int, pkg: String?, pose: WindowPose, amount: Float, task: Boolean = false,
        surfaceIcon: Boolean = false, target: HomeTransitions.IconTarget? = null) {
        if (driver === token) advance(System.nanoTime())
        val layer = layer(token)
        layer.taskId = taskId
        layer.itemId = target?.itemId
        layer.entry = target?.entry
        layer.widget = if (pkg == null || task) null else target?.widget
        layer.pkg = pkg
        layer.pose = pose
        layer.amount = amount.coerceIn(0f, 1f)
        layer.task = task
        layer.surfaceIcon = surfaceIcon
    }

    /** The old icon now lives inside the scaled, blurred workspace. Keep its screen-space velocity. */
    internal fun finishIcon(token: Any, sample: WindowSample, icon: WindowPose, screen: Rect,
        target: HomeTransitions.IconTarget?, durationScale: Float, ios: Boolean = false) {
        val layer = layers.firstOrNull { it.token === token } ?: return
        if (layer.pkg == null || layer.task) return clear(token)
        val cx = screen.exactCenterX()
        val cy = screen.exactCenterY()
        val motion = TransitionMotion(false, (icon.y - screen.top) / screen.height(), ios = ios)
        val animation = ValueAnimator.ofFloat(0f, motion.duration)
        val returning = ReturnIcon(cx, cy, target, animation)
        val local = sample.scaledAround(cx, cy, 1f / scale, -scene.scaleVelocity / (scale * scale * speed))
        val initial = local.copy(pose = local.pose.copy(alpha = 0f), velocity = local.velocity.copy(alpha = 0f))
        returning.history.accept(initial)
        layer.pose = initial.pose
        layer.returning = returning
        layer.surfaceIcon = false
        animation.duration = (motion.duration * 1000f * durationScale).toLong()
        animation.interpolator = LinearInterpolator()
        animation.addUpdateListener { frame ->
            if (driver === token) advance(System.nanoTime())
            val next = motion.travel(frame.animatedValue as Float, initial, icon, durationScale)
            layer.pose = next
            returning.history.record(next, sceneBlur)
        }
        animation.doOnEnd { clear(token) }
        animation.start()
    }

    fun coversIcon(packageName: String?, itemId: Long) = layers.any { layer ->
        layer.pkg != null && (layer.itemId?.let { it == itemId } ?: (layer.pkg == packageName))
    }

    internal fun coversWidget(itemId: Long) = layers.any {
        it.itemId == itemId && it.widget?.image != null && it.widget?.partialLayer == null
    }

    internal fun hiddenLayer(memberId: Long): String? {
        for (layer in layers) {
            val widget = layer.widget ?: continue
            if (widget.memberId == memberId && widget.image != null) return widget.partialLayer
        }
        return null
    }

    internal fun reclaim(taskId: Int): WindowSample? {
        val layer = layers.lastOrNull { it.taskId == taskId && it.returning != null } ?: return null
        val returning = layer.returning ?: return null
        val local = returning.history.snapshot()
        val sample = local?.let {
            val pose = returning.target?.translated(it.pose) ?: it.pose
            it.copy(pose = pose, blur = sceneBlur,
                blurVelocity = scene.blurVelocity / speed).scaledAround(returning.cx, returning.cy, scale, scene.scaleVelocity / speed)
        }
        clear(layer.token)
        return sample
    }

    fun clear(token: Any) {
        val layer = layers.firstOrNull { it.token === token } ?: return
        layer.returning?.animation?.let {
            it.removeAllListeners()
            it.removeAllUpdateListeners()
            it.cancel()
        }
        layers.remove(layer)
        if (driver === token) {
            driver = null
            sceneBlur = 0f
            scale = 1f
        }
    }

    internal fun finishReturn(token: Any) {
        if (driver === token && !scene.settled) {
            scene.aim(away = false)
            driver = settleFrames
            Choreographer.getInstance().postFrameCallback(settleFrames)
        }
        clear(token)
    }

    internal fun endContinuations() {
        layers.filter { it.returning != null }.forEach { finishReturn(it.token) }
    }

    fun clearAll() {
        if (driver === settleFrames) {
            Choreographer.getInstance().removeFrameCallback(settleFrames)
            driver = null
            sceneBlur = 0f
            scale = 1f
        }
        layers.toList().forEach { clear(it.token) }
    }

    @Composable
    private fun WidgetOverlay(layer: Layer, source: WidgetSnapshot) {
        val bitmap = source.image ?: return
        val density = LocalDensity.current
        val width = with(density) { source.bounds.width().toDp() }
        val height = with(density) { source.bounds.height().toDp() }
        Box(Modifier.fillMaxSize(), contentAlignment = AbsoluteAlignment.TopLeft) {
            Image(remember(bitmap) { bitmap.asImageBitmap() }, null,
                modifier = Modifier.size(width, height).graphicsLayer {
                    val pose = layer.pose ?: return@graphicsLayer
                    val offset = layer.returning?.target?.movement() ?: Offset.Zero
                    translationX = pose.x + offset.x - size.width / 2
                    translationY = pose.y + offset.y - size.height / 2
                    rotationZ = pose.rotation
                    scaleX = pose.width / size.width
                    scaleY = pose.height / size.height
                    alpha = ((1f - pose.alpha) * 2f).coerceIn(0f, 1f)
                }, contentScale = ContentScale.FillBounds)
        }
    }

    @Composable
    fun ReturningIcons(catalog: Catalog, workspace: Workspace, size: Dp, aboveDock: Boolean) {
        for (layer in layers) {
            val returning = layer.returning ?: continue
            if (aboveDock != (returning.target?.aboveDock ?: true)) continue
            val widget = layer.widget
            if (widget != null) {
                key(layer.token) { WidgetOverlay(layer, widget) }
                continue
            }
            key(layer.token) {
                val item = remember(workspace, layer.itemId) { workspace.items.firstOrNull { it.id == layer.itemId } }
                val entry = remember(catalog, item, layer.pkg) {
                    item?.let(catalog::resolve) ?: layer.pkg?.let(catalog::first)
                }
                Box(Modifier.fillMaxSize(), contentAlignment = AbsoluteAlignment.TopLeft) {
                    AppIcon(entry, size, Modifier.graphicsLayer {
                        val pose = layer.pose ?: return@graphicsLayer
                        val offset = returning.target?.movement() ?: Offset.Zero
                        translationX = pose.x + offset.x - this.size.width * .5f
                        translationY = pose.y + offset.y - this.size.height * .5f
                        rotationZ = pose.rotation
                        val side = minOf(pose.width, pose.height)
                        scaleX = side / this.size.width
                        scaleY = side / this.size.height
                    }, item)
                }
            }
        }
    }

    @Composable
    fun IconOverlay(catalog: Catalog, size: Dp) {
        for (layer in layers) {
            if (layer.surfaceIcon || layer.returning != null) continue
            val widget = layer.widget
            if (widget != null) {
                key(layer.token) { WidgetOverlay(layer, widget) }
                continue
            }
            val pkg = layer.pkg ?: continue
            val entry = layer.entry ?: catalog.first(pkg) ?: continue
            key(layer.token) {
                val apps = LocalContext.current.home.apps
                val time = remember(entry) { LocalDateTime.now() }
                val loaded by produceState(apps.cachedIcon(entry, time), entry) {
                    if (value == null) value = apps.icon(entry, time)
                }
                val image = loaded
                if (image != null) {
                    val shader = remember(image) {
                        RuntimeShader(MORPH_ICON).apply {
                            setInputShader("icon", BitmapShader(image, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                                setFilterMode(BitmapShader.FILTER_MODE_LINEAR)
                            })
                            setFloatUniform("source", image.width.toFloat(), image.height.toFloat())
                        }
                    }
                    val brush = remember(shader) { ShaderBrush(shader) }
                    Box(Modifier.fillMaxSize(), contentAlignment = AbsoluteAlignment.TopLeft) {
                        Canvas(Modifier.size(size).graphicsLayer {
                            val pose = layer.pose
                            if (pose == null || this.size.width <= 0) {
                                alpha = 0f
                            } else {
                                alpha = ((1f - pose.alpha) * 2f).coerceIn(0f, 1f)
                                translationX = pose.x - this.size.width * .5f
                                translationY = pose.y - this.size.height * .5f
                                rotationZ = pose.rotation
                                scaleX = pose.width / this.size.width
                                scaleY = pose.height / this.size.height
                            }
                        }) {
                            val pose = layer.pose
                            if (pose != null && pose.alpha < 1f) {
                                val bounds = Size(pose.width, pose.height)
                                val hasGenie = pose.genieTopScale != 1f || pose.genieBotScale != 1f ||
                                    pose.genieTopShift != 0f || pose.genieBotShift != 0f || pose.genieHighlight > 0.001f
                                shader.setFloatUniform("bounds", pose.width, pose.height)
                                shader.setFloatUniform("radius", pose.radius)
                                shader.setFloatUniform("genieScales", pose.genieTopScale, pose.genieMidScale, pose.genieBotScale)
                                shader.setFloatUniform("genieShifts", pose.genieTopShift, pose.genieBotShift, pose.genieHighlight)
                                scale(this.size.width / pose.width, this.size.height / pose.height, Offset.Zero) {
                                    if (hasGenie) {
                                        drawRect(brush, size = bounds)
                                    } else {
                                        val mask = continuousPath(bounds, pose.radius)
                                        clipPath(mask) { drawRect(brush, size = bounds) }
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

// Extend the edge colour into the changing window bounds without stretching the emblem, and
// apply iOS 27.2 Genie 3-row quadratic mesh funnel warp + droplet rim glow when active.
private const val MORPH_ICON = """
uniform shader icon;
uniform float2 source;
uniform float2 bounds;
uniform float radius;
uniform float3 genieScales;
uniform float3 genieShifts;

float sdRoundedRect(float2 p, float2 halfSize, float r) {
    float rr = min(r, min(halfSize.x, halfSize.y));
    float2 q = abs(p) - halfSize + float2(rr);
    return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - rr;
}

half4 main(float2 point) {
    float v = clamp(point.y / max(1.0, bounds.y), 0.0, 1.0);
    float invV = 1.0 - v;
    // Quadratic Bezier across the 3 Genie mesh rows (top, mid, bottom).
    float rowScale = max(0.25, invV * invV * genieScales.x + 2.0 * invV * v * genieScales.y + v * v * genieScales.z);
    float rowShift = mix(genieShifts.x, genieShifts.y, v) * bounds.x;
    float rowWidth = max(1.0, bounds.x * rowScale);
    float localX = (point.x - 0.5 * bounds.x - rowShift) / rowScale;
    float localY = point.y - 0.5 * bounds.y;
    float2 local = float2(localX, localY);

    float warpedMask = 1.0;
    float rim = 0.0;
    bool genieOn = abs(genieScales.x - 1.0) > 0.001 || abs(genieScales.z - 1.0) > 0.001 || genieShifts.z > 0.001;
    if (genieOn) {
        float2 warpedLocal = float2(point.x - 0.5 * bounds.x - rowShift, localY);
        float2 warpedHalf = float2(rowWidth * 0.5, bounds.y * 0.5);
        float d = sdRoundedRect(warpedLocal, warpedHalf, radius * rowScale);
        warpedMask = clamp(0.5 - d, 0.0, 1.0);
        if (warpedMask <= 0.001) return half4(0.0);
        rim = exp(-abs(d) * 0.45) * genieShifts.z * 0.28;
    }

    float side = max(1.0, min(bounds.x, bounds.y));
    float2 uv = clamp(local / side + 0.5, 0.025, 0.975);
    half4 base = icon.eval(uv * source);
    half4 fill = icon.eval(clamp(uv, 0.12, 0.88) * source);
    half4 color = base + fill * (1.0 - base.a);
    color.rgb += half3(rim);
    return color * half(warpedMask);
}
"""
