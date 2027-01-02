package com.miui.home.recents

import com.miui.home.MotionScene

import android.app.ActivityManager
import android.content.Intent
import android.graphics.Rect
import android.os.Binder
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Parcel
import android.os.SystemClock
import android.os.Parcelable
import android.util.Log
import android.view.KeyEvent
import android.view.SurfaceControl
import com.miui.home.launcher.WidgetSnapshot

internal class LaunchSource(val bounds: Rect, val fromTask: Boolean, val widget: WidgetSnapshot? = null) {
    val requestedAt = SystemClock.uptimeMillis()
    private var response: AutoCloseable? = null
    private var timeout: android.os.Handler? = null

    fun requested(main: android.os.Handler) {
        response = MotionScene.LaunchResponse.start()
        timeout = main
        // An application can consume the launch without delivering a transition.
        main.postDelayed({ received() }, this, 2000L)
    }

    fun received() {
        timeout?.removeCallbacksAndMessages(this)
        timeout = null
        response?.close()
        response = null
    }
}

internal class AnimationTarget(private val remote: Parcelable) {
    private val api = apiFor(remote.javaClass)
    val leash = api.leash.get(remote) as SurfaceControl
    val bounds = api.bounds.get(remote) as Rect
    val startBounds: Rect? get() = runCatching {
        api.startBounds?.get(remote) as? Rect
    }.getOrNull()?.takeUnless { it.isEmpty }
        ?: runCatching {
            api.sourceContainerBounds?.get(remote) as? Rect
        }.getOrNull()?.takeUnless { it.isEmpty }
    val displayRotation: Int get() = runCatching {
        val config = api.windowConfiguration?.get(remote) ?: return@runCatching -1
        windowConfigGetRotation?.invoke(config) as? Int ?: -1
    }.getOrDefault(-1)
    val task = api.taskInfo.get(remote) as? ActivityManager.RunningTaskInfo
    val id = api.taskId.getInt(remote)
    val mode = api.mode.getInt(remote)
    val windowType = runCatching { api.windowType?.getInt(remote) }.getOrNull() ?: -1
    val dividerBackground get() = windowType == DIVIDER_BACKGROUND
    val divider get() = windowType == 2034
    val element = runCatching { api.isElement?.getBoolean(remote) }.getOrNull() ?: false
    val elementRadius = if (element) runCatching { api.cornerRadius?.getFloat(remote) }.getOrNull() ?: 0f else 0f
    // During CLOSE transitions, TaskInfo may clear baseActivity/topActivity while keeping origActivity/baseIntent.
    val component get() = task?.baseActivity ?: task?.topActivity ?: task?.origActivity ?: task?.baseIntent?.component
    val home get() = task?.baseIntent?.hasCategory(Intent.CATEGORY_HOME) == true
    val userId get() = runCatching { task?.let { taskUserIdField?.getInt(it) } }.getOrNull()
        ?: (android.os.Process.myUid() / 100000)

    fun release() {
        runCatching { requireNotNull(api.release).invoke(remote) }.onFailure { leash.release() }
    }

    private class TargetApi(type: Class<*>) {
        val leash = type.getField("leash")
        val bounds = type.getField("screenSpaceBounds")
        val startBounds = runCatching { type.getField("startBounds") }.getOrNull()
        val sourceContainerBounds = runCatching { type.getField("sourceContainerBounds") }.getOrNull()
        val windowConfiguration = runCatching { type.getField("windowConfiguration") }.getOrNull()
        val taskInfo = type.getField("taskInfo")
        val taskId = type.getField("taskId")
        val mode = type.getField("mode")
        val windowType = runCatching { type.getField("windowType") }.getOrNull()
        val isElement = runCatching { type.getField("isElement") }.getOrNull()
        val cornerRadius = runCatching { type.getField("cornerRadius") }.getOrNull()
        val release = runCatching { type.getMethod("release") }.getOrNull()
    }

    private companion object {
        private val windowConfigGetRotation by lazy(LazyThreadSafetyMode.PUBLICATION) {
            runCatching { Class.forName("android.app.WindowConfiguration").getMethod("getRotation") }.getOrNull()
        }
        private val taskUserIdField by lazy(LazyThreadSafetyMode.PUBLICATION) {
            runCatching { android.app.TaskInfo::class.java.getField("userId") }.getOrNull()
        }
        @Volatile
        private var cachedClass: Class<*>? = null
        @Volatile
        private var cachedApi: TargetApi? = null

        private fun apiFor(type: Class<*>): TargetApi {
            if (cachedClass === type) cachedApi?.let { return it }
            return TargetApi(type).also {
                cachedApi = it
                cachedClass = type
            }
        }
    }
}

/** Both RemoteTransition and a transient Home launch can own the same Shell controller. */
internal abstract class RecentsAnimationRunner : Binder() {
    init {
        attachInterface(null, RUNNER)
    }

    abstract fun started(controller: RecentsController, apps: List<AnimationTarget>, walls: List<AnimationTarget>)
    abstract fun appeared(targets: List<AnimationTarget>, mergeId: Int, launchToken: Long)
    abstract fun cancelled(toHome: Boolean? = null, consumed: Boolean = false)
    abstract fun navigationKey(key: Int)

    override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
        if (code !in FIRST_CALL_TRANSACTION..LAST_CALL_TRANSACTION) return super.onTransact(code, data, reply, flags)
        data.enforceInterface(RUNNER)
        when (code) {
            START -> {
                val control = RecentsController(data.readStrongBinder() ?: return false)
                val targets = mutableListOf<AnimationTarget>()
                runCatching {
                    val apps = readTargets(data, targets)
                    val walls = readTargets(data, targets)
                    main.post { started(control, apps, walls) }
                }.onFailure {
                    Log.w(TAG, "Cannot read recents targets", it)
                    main.post {
                        targets.forEach(AnimationTarget::release)
                        control.finish(false)
                        cancelled(toHome = false, consumed = false)
                    }
                }
            }
            APPEARED -> {
                val targets = mutableListOf<AnimationTarget>()
                runCatching {
                    readTargets(data, targets)
                    // Before Android 17 the callback ends at the target array.
                    val info = if (Build.VERSION.SDK_INT >= 37 && data.dataAvail() > 0) data.readTypedObject(infoCreator) else null
                    val mergeId = runCatching { info?.let { infoGetDebugId?.invoke(it) as? Int } }.getOrNull() ?: -1
                    val token = runCatching {
                        val miui = info?.let { infoGetMiuiTransitionInfo?.invoke(it) }
                        miui?.let { miuiTokenMethodFor(it.javaClass)?.invoke(it) as? Long }
                    }.getOrNull() ?: 0L
                    runCatching { info?.let { infoReleaseAllSurfaces?.invoke(it) } }
                        .onFailure { Log.d(TAG, "Merged transition already released") }
                    main.post { appeared(targets, mergeId, token) }
                }.onFailure {
                    Log.w(TAG, "Cannot read merged tasks", it)
                    targets.forEach(AnimationTarget::release)
                }
            }
            KEY -> {
                val event = data.readTypedObject(KeyEvent.CREATOR) ?: return false
                val key = event.keyCode
                // Home can deliver both actions. A single press must not reverse
                // the launch and then also dismiss its parent folder.
                if (event.action == KeyEvent.ACTION_UP && !event.isCanceled &&
                    (key == KeyEvent.KEYCODE_HOME || key == KeyEvent.KEYCODE_BACK)) {
                    main.post { navigationKey(key) }
                }
            }
            CANCEL -> main.post { cancelled(toHome = false, consumed = false) }
            CONSUME -> main.post { cancelled(toHome = false, consumed = true) }
            FINISH -> main.post { cancelled(toHome = null, consumed = false) }
            CANCEL_WITH_HOME -> {
                val toHome = readCancelToHome(data)
                main.post { cancelled(toHome = toHome, consumed = false) }
            }
            else -> return false
        }
        return true
    }

    private fun readCancelToHome(data: Parcel): Boolean = runCatching {
        data.createIntArray()
        val snapshots = data.createTypedArray(snapshotCreator)
        try {
            data.readBoolean()
        } finally {
            snapshots?.forEach { snapshot ->
                try {
                    val buffer = snapshot?.javaClass?.getMethod("getHardwareBuffer")?.invoke(snapshot)
                    (buffer as? AutoCloseable)?.close()
                } catch (_: Throwable) {
                }
            }
        }
    }.getOrDefault(false)

    private fun readTargets(data: Parcel, owned: MutableList<AnimationTarget>): List<AnimationTarget> =
        data.createTypedArray(targetCreator).orEmpty().map { target -> AnimationTarget(target).also(owned::add) }

    private companion object {
        const val TAG = "HomeSwipe"
        val RUNNER = if (Build.VERSION.SDK_INT >= 36) "com.android.wm.shell.recents.IRecentsAnimationRunner"
            else "android.view.IRecentsAnimationRunner"
        const val CANCEL = 2
        const val START = 3
        const val APPEARED = 4
        const val CONSUME = 5
        const val KEY = 6
        const val FINISH = 7
        const val CANCEL_WITH_HOME = 8
        val main = Handler(Looper.getMainLooper())

        @Suppress("UNCHECKED_CAST")
        val targetCreator by lazy {
            Class.forName("android.view.RemoteAnimationTarget").getField("CREATOR").get(null) as Parcelable.Creator<Parcelable>
        }
        @Suppress("UNCHECKED_CAST")
        val infoCreator by lazy {
            Class.forName("android.window.TransitionInfo").getField("CREATOR").get(null) as Parcelable.Creator<Parcelable>
        }
        val infoGetDebugId by lazy(LazyThreadSafetyMode.PUBLICATION) {
            runCatching { Class.forName("android.window.TransitionInfo").getMethod("getDebugId") }.getOrNull()
        }
        val infoGetMiuiTransitionInfo by lazy(LazyThreadSafetyMode.PUBLICATION) {
            runCatching { Class.forName("android.window.TransitionInfo").getMethod("getMiuiTransitionInfo") }.getOrNull()
        }
        val infoReleaseAllSurfaces by lazy(LazyThreadSafetyMode.PUBLICATION) {
            runCatching { Class.forName("android.window.TransitionInfo").getMethod("releaseAllSurfaces") }.getOrNull()
        }
        @Volatile
        private var cachedMiuiInfoClass: Class<*>? = null
        @Volatile
        private var cachedMiuiTokenMethod: java.lang.reflect.Method? = null

        fun miuiTokenMethodFor(type: Class<*>): java.lang.reflect.Method? {
            if (cachedMiuiInfoClass === type) return cachedMiuiTokenMethod
            return runCatching { type.getMethod("getRemoteTransitionToken") }.getOrNull().also {
                cachedMiuiTokenMethod = it
                cachedMiuiInfoClass = type
            }
        }
        @Suppress("UNCHECKED_CAST")
        val snapshotCreator by lazy {
            Class.forName("android.window.TaskSnapshot").getField("CREATOR").get(null) as Parcelable.Creator<Parcelable>
        }
    }
}

/** HyperOS routes Home and Back to the current animation until Shell releases its tasks. */
internal object RecentsNavigation {
    const val IDLE = -1
    const val DRAG = 0
    const val OPEN = 1
    const val CLOSE = 2
    private val manager by lazy {
        runCatching {
            Class.forName("android.view.WindowManagerGlobal").getMethod("getWindowManagerService").invoke(null)
        }.getOrNull()
    }
    private val update by lazy {
        manager?.javaClass?.methods?.firstOrNull {
            it.name == "updateKeyInterceptAndAnimation" && it.parameterCount == 5
        }
    }

    private val systemBars by lazy {
        runCatching {
            Class.forName("android.view.IWindowManager")
                .getMethod("setRecentsAppBehindSystemBars", java.lang.Boolean.TYPE)
        }.getOrNull()
    }

    fun setRecentsBehindSystemBars(behind: Boolean) {
        runCatching { systemBars?.invoke(manager, behind) }
            .onFailure { Log.w("HomeSwipe", "Cannot transfer system bar ownership", it) }
    }

    fun update(runner: IBinder, state: Int) {
        // ActionPerformer hands the bars to Home when the gesture commits.
        // A re-grab or reversal returns control to the app before its first frame.
        if (state != IDLE) setRecentsBehindSystemBars(state == CLOSE)
        val method = update ?: return
        val intercept = state != IDLE
        runCatching { method.invoke(manager, intercept, intercept, state, -1, runner) }
            .onFailure { Log.w("HomeSwipe", "Cannot update recents navigation state", it) }
    }
}

/** Navigation bar tracking is registered by the HyperOS recents transition handler. */
internal class GestureBar : Binder() {
    private var callback: IBinder? = null
    private val main = Handler(Looper.getMainLooper())
    private val queued = mutableListOf<Int>()
    private var state = -1

    init {
        attachInterface(null, RUNNER)
    }

    override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
        if (code != REGISTER) return super.onTransact(code, data, reply, flags)
        data.enforceInterface(RUNNER)
        val listener = data.readStrongBinder()
        main.post {
            callback = listener
            if (listener != null) {
                queued.forEach(::dispatch)
                queued.clear()
            }
        }
        reply?.writeNoException()
        return true
    }

    fun change(next: Int) {
        if (state == next) return
        state = next
        if (callback != null) dispatch(next) else if (queued.size < 12) queued += next
    }

    private fun dispatch(next: Int) {
        val control = callback ?: return
        val data = Parcel.obtain(control)
        try {
            data.writeInterfaceToken("android.window.IGestureStateUpdateCallback")
            data.writeInt(next)
            control.transact(FIRST_CALL_TRANSACTION, data, null, IBinder.FLAG_ONEWAY)
        } catch (_: android.os.RemoteException) {
            callback = null
        } finally {
            data.recycle()
        }
    }

    fun resetState() {
        state = -1
        queued.clear()
    }

    fun release() {
        callback = null
        state = -1
        queued.clear()
    }

    companion object {
        private const val RUNNER = "android.view.IBarFollowAnimationRunner"
        private const val REGISTER = 2
        const val OVERVIEW = 0
        const val HOME = 1
        const val DRAG = 3
        const val START = 6
        const val APP = 9
        const val ATTACHED = 12
        const val READY = 14
        const val CARDS = 15
        const val MINI = 16
    }
}

internal class RecentsController(private val control: IBinder) {
    // Android 15 keeps the controller in the framework. Its generated proxy
    // handles the platform's own transaction numbers and finish signature.
    private val framework by lazy {
        val type = Class.forName("android.view.IRecentsAnimationController\$Stub")
        type.getMethod("asInterface", IBinder::class.java).invoke(null, control)
    }

    private fun frameworkCall(name: String, value: Boolean): Boolean = runCatching {
        val type = Class.forName("android.view.IRecentsAnimationController")
        val method = type.methods.first {
            it.name == name && if (name == "finish") it.parameterCount in 2..3 else it.parameterCount == 1
        }
        when (method.parameterCount) {
            1 -> method.invoke(framework, value)
            2 -> method.invoke(framework, value, value)
            else -> method.invoke(framework, value, value, null)
        }
        true
    }.onFailure { Log.w("HomeSwipe", "Framework recents call failed ($name)", it) }.getOrDefault(false)

    fun willFinishHome(home: Boolean) = if (Build.VERSION.SDK_INT < 36) frameworkCall("setWillFinishToHome", home)
        else send(WILL_FINISH_HOME) { writeBoolean(home) }

    fun enableInput() = if (Build.VERSION.SDK_INT < 36) frameworkCall("setInputConsumerEnabled", true)
        else send(ENABLE_INPUT) { writeBoolean(true) }

    fun finish(home: Boolean) = if (Build.VERSION.SDK_INT < 36) frameworkCall("finish", home) else send(FINISH) {
        writeBoolean(home)
        writeBoolean(home)
        writeStrongBinder(null)
    }

    // SoSc removes only the operating task. A normal finish-to-home drops both stages.
    fun finishSplit(taskId: Int, leave: Boolean): Boolean {
        if (taskId < 0 || Build.VERSION.SDK_INT < 36) return false
        return send(FINISH_SPLIT) {
            writeBoolean(false)
            writeBoolean(leave)
            writeInt(taskId)
            writeBoolean(leave)
        }
    }

    /** Shell rejects an outdated finish if a task appeared between the final frame and this call. */
    fun finishAfterMerge(home: Boolean, mergeId: Int, result: (Boolean, Int) -> Unit): Boolean {
        if (Build.VERSION.SDK_INT < 37) return false
        val receiver = object : Binder() {
            private val descriptor = "com.android.internal.os.IResultReceiver"
            init {
                attachInterface(null, descriptor)
            }
            override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
                if (code != FIRST_CALL_TRANSACTION) return super.onTransact(code, data, reply, flags)
                data.enforceInterface(descriptor)
                val accepted = data.readInt() == 0
                val currentMergeId = if (!accepted && data.dataAvail() > 0) {
                    runCatching { data.readTypedObject(Bundle.CREATOR)?.getInt("merged_info_id", -1) }.getOrNull() ?: -1
                } else -1
                mainHandler.post { result(accepted, currentMergeId) }
                return true
            }
        }
        return send(FINISH_WITH_MERGE_INFO) {
            writeBoolean(home)
            writeBoolean(home)
            writeStrongBinder(receiver)
            writeInt(mergeId)
        }
    }

    private inline fun send(code: Int, write: Parcel.() -> Unit): Boolean {
        val data = Parcel.obtain(control)
        // Android 16's shell controller is one-way. Android 17 replies synchronously.
        val reply = if (Build.VERSION.SDK_INT >= 37) Parcel.obtain() else null
        return try {
            data.writeInterfaceToken(CONTROLLER)
            data.write()
            val flags = if (reply != null) 0 else IBinder.FLAG_ONEWAY
            if (!control.transact(code, data, reply, flags)) return false
            reply?.readException()
            true
        } catch (error: Exception) {
            Log.w("HomeSwipe", "Shell recents call failed ($code)", error)
            false
        } finally {
            data.recycle()
            reply?.recycle()
        }
    }

    private companion object {
        const val CONTROLLER = "com.android.wm.shell.recents.IRecentsAnimationController"
        const val FINISH = 2
        const val ENABLE_INPUT = 3
        const val WILL_FINISH_HOME = 4
        const val FINISH_SPLIT = 7
        const val FINISH_WITH_MERGE_INFO = 9
        val mainHandler = Handler(Looper.getMainLooper())
    }
}
