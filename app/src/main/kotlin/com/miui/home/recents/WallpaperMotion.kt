package com.miui.home.recents

import android.app.KeyguardManager
import android.app.WallpaperManager
import android.database.ContentObserver
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import android.view.Choreographer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.miui.home.BuildConfig
import com.miui.home.HomeApplication
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// BaseWallpaperElement supplies the lock screen's resting scale. The platform
// accepts the inverse zoom fraction, with a maximum magnification of 1.2.
internal fun wallpaperZoom(base: Float, position: Float): Float =
    if (base == 1f) position else (6f - base * (6f - position)).coerceIn(0f, 1f)

class WallpaperMotion(private val app: HomeApplication) {
    private data class Frame(val zoom: Float? = HOME, val scroll: Boolean = false, val x: Float = 0f, val step: Float = 0f)
    private var baseScale by mutableFloatStateOf(1f)

    // The full-screen AOD wallpaper is already scaled around the keyguard pivot.
    // A centered preview cannot replace that surface, even at the same scale.
    internal val systemBackdrop: Boolean
        get() = keyguardOwnsWallpaper || baseScale > 1f && zoomMethod != null && app.trial == null
    private val power = app.getSystemService(PowerManager::class.java)!!
    private val keyguard = app.getSystemService(KeyguardManager::class.java)!!
    internal var keyguardOwnsWallpaper by mutableStateOf(false)
        private set

    private val manager = app.getSystemService(WallpaperManager::class.java)
    private val zoomMethod by lazy {
        runCatching {
            WallpaperManager::class.java.getMethod("setWallpaperZoomOut", IBinder::class.java, java.lang.Float.TYPE)
        }.getOrNull()
    }
    private val state = MutableStateFlow(Frame())
    private val thread = Dispatchers.IO.limitedParallelism(1)
    private var updates: Job? = null
    private val spring = WallpaperSpring { app.state.value?.iosHome == true }
    private val choreographer by lazy { Choreographer.getInstance() }
    private var frameTime = 0L
    var scale by mutableFloatStateOf(1f)
        private set
    var scrolling by mutableStateOf(false)
        private set
    private var moving by mutableStateOf(false)
    @Volatile private var zoomApplied = false
    private val tick = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (token == null) return
            if (!power.isInteractive) return handOffToKeyguard()
            val durationScale = app.state.value?.durationScale ?: 1f
            val seconds = (frameTimeNanos - frameTime).coerceAtLeast(0) / 1_000_000_000f
            spring.advance(seconds / durationScale)
            frameTime = maxOf(frameTime, frameTimeNanos)
            // Keep integrating the spring at display cadence, including its
            // velocity on reversal. Publish when the outermost pixel has
            // moved by a quarter pixel, and always publish the endpoint.
            val zoom = wallpaperZoom(baseScale, spring.position)
            val next = 1f + (1f - zoom) * .2f
            val display = app.resources.displayMetrics
            val edge = maxOf(display.widthPixels, display.heightPixels) * .5f
            if (spring.settled || kotlin.math.abs(next - scale) * edge >= .25f) {
                scale = next
                state.update { it.copy(zoom = zoom) }
            }
            moving = !spring.settled
            if (moving) choreographer.postFrameCallback(this)
        }
    }
    private var token: IBinder? = null
    // Once zoom is synchronized with the window, the compositor can finish
    // the slow tail without redrawing the entire workspace for every frame.
    internal val needsCover get() = moving && (scale > baseScale + .01f || !zoomApplied)
    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            val enabled = Settings.Secure.getInt(app.contentResolver, SCROLL, -1) == 1
            scrolling = enabled
            val base = Settings.Secure.getFloat(app.contentResolver, SCALE_BASE, 1f)
            baseScale = if (base.isFinite()) base.coerceIn(1f, 1.2f) else 1f
            val zoom = wallpaperZoom(baseScale, spring.position)
            scale = 1f + (1f - zoom) * .2f
            state.update { it.copy(scroll = enabled, zoom = if (keyguardOwnsWallpaper) null else zoom) }
        }
    }

    fun attach(window: IBinder) {
        if (BuildConfig.FLAVOR != "system" || window == token) return
        detach()
        token = window
        if (!power.isInteractive || keyguard.isKeyguardLocked) handOffToKeyguard()
        else resumeFromKeyguard()
        startFrames()
        app.contentResolver.registerContentObserver(Settings.Secure.getUriFor(SCROLL), false, observer)
        app.contentResolver.registerContentObserver(Settings.Secure.getUriFor(SCALE_BASE), false, observer)
        observer.onChange(false)
        updates = app.scope.launch(thread) {
            var last: Frame? = null
            state.collect { frame ->
                val previous = last
                runCatching {
                    if (frame.zoom != null && frame.zoom != previous?.zoom && state.value.zoom != null && power.isInteractive) {
                        val setter = zoomMethod
                        if (setter != null) {
                            setter.invoke(manager, window, frame.zoom)
                            zoomApplied = true
                        }
                    }
                    if (frame.scroll && (previous?.scroll != true || frame.x != previous.x || frame.step != previous.step)) {
                        manager.setWallpaperOffsetSteps(frame.step, 0f)
                        manager.setWallpaperOffsets(window, frame.x, 0f)
                    }
                    if (frame.scroll.not() && previous?.scroll == true) manager.clearWallpaperOffsets(window)
                }.onFailure {
                    zoomApplied = false
                    Log.d("HomeWallpaper", "Wallpaper window detached")
                }
                last = frame
            }
        }
    }

    fun detach(window: IBinder? = token) {
        if (token == null || token != window) return
        choreographer.removeFrameCallback(tick)
        moving = false
        updates?.cancel()
        updates = null
        zoomApplied = false
        app.contentResolver.unregisterContentObserver(observer)
        token = null
    }

    fun scroll(position: Float, pages: Int) {
        val step = if (pages > 1) 1f / (pages - 1) else 0f
        state.update { it.copy(step = step, x = (position * step).coerceIn(0f, 1f)) }
    }

    // HyperOS resets every other window's zoom when a caller updates its own.
    // Cancel locally without sending a final HOME frame over the AOD pivot.
    internal fun handOffToKeyguard() {
        if (keyguardOwnsWallpaper) return
        state.update { it.copy(zoom = null) }
        keyguardOwnsWallpaper = true
        choreographer.removeFrameCallback(tick)
        spring.cancelForKeyguard()
        moving = false
        zoomApplied = false
        scale = baseScale
    }

    internal fun resumeFromKeyguard() {
        if (!keyguardOwnsWallpaper || !power.isInteractive || keyguard.isKeyguardLocked) return
        keyguardOwnsWallpaper = false
    }

    fun animateTo(target: Float, following: Boolean = false) {
        if (keyguardOwnsWallpaper) return
        spring.aim(target, following)
        startFrames()
    }

    private fun startFrames() {
        if (moving || token == null || spring.settled) return
        moving = true
        frameTime = System.nanoTime()
        choreographer.postFrameCallback(tick)
    }

    companion object {
        private const val SCALE_BASE = "home_wallpaper_scale_base"
        private const val SCROLL = "pref_key_wallpaper_screen_scrolled_span"
        // HyperOS maps a wallpaper scale to the platform's [0, 1] range as 6 - 5 * scale.
        const val HOME = 1f
        const val APP = .30f
        const val OVERVIEW = .70f
    }
}
