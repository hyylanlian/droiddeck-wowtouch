package com.droiddeck.wowtouch

import android.content.Context
import android.util.Log
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import android.view.InputDevice
import android.widget.FrameLayout
import com.droiddeck.launcher.input.PadBridge
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The WoW touch overlay for one session: resolves the clients this launch runs, syncs the companion addons into them, and
 * builds the layer over the game's picture. [attach] returns null for every other program, so nothing else is affected.
 *
 * The addon sync reads and writes the game's own folder (Settings.lua, Config.wtf, SavedVariables), so it runs off the main
 * thread; the layer is built at once and takes its controls up when the first beacon arrives.
 */
object WowTouchHost {
    private const val TAG = "WowTouchHost"

    private val pool by lazy { Executors.newSingleThreadExecutor { Thread(it, "wow-touch-sync").apply { isDaemon = true } } }

    class Session internal constructor(
        private val layer: View,
        private val sink: TouchSink,
        private val onActive: (Boolean) -> Unit,
    ) {
        private val closed = AtomicBoolean(false)
        private var unlisten: (() -> Unit)? = null

        /** True while a WoW session is live: the addon's beacon says so, and only then do the fingers belong to this layer. */
        var active = false
            private set

        /** Reads the session out of the game: the launcher is up first, and the game's own beacon starts the overlay. */
        internal fun follow() {
            unlisten = TouchSession.listen { sync() }
            sync()
        }

        private fun sync() {
            val on = TouchSession.attached && TouchSession.beacon?.session == true
            if (on == active) return
            active = on
            WowTouchLayer.interactive = on
            if (!on) sink.releaseAll()
            onActive(on)
        }

        /** Back to a plain session: lets the sticks and buttons go, saves in-game edits, drops the addons' watchers. */
        fun detach() {
            if (!closed.compareAndSet(false, true)) return
            unlisten?.invoke()
            unlisten = null
            WowTouchLayer.interactive = false
            // A dirty hub would lose the last edits when the game is killed, so ask for a reload first.
            TouchSession.saveThenStop {
                (layer.parent as? ViewGroup)?.removeView(layer)
                TouchHeartbeat.stop()
                TouchKeySync.stop()
                onActive(false)
            }
        }
    }

    /**
     * Mounts the overlay when [program] is a WoW client. [onActive] tells the session to hide or restore its own on-screen
     * controls, which must never take the same fingers as this layer.
     */
    fun attach(
        context: Context,
        root: FrameLayout,
        surfaceView: SurfaceView,
        padBridge: PadBridge,
        program: String?,
        args: List<String>,
        showKeyboard: () -> Unit,
        hideKeyboard: () -> Unit,
        typeText: (String) -> Unit,
        openQuickMenu: () -> Unit,
        onActive: (Boolean) -> Unit,
    ): Session? {
        val addOns = runCatching { WowTouchTargets.resolve(context, program, args) }.getOrElse {
            Log.w(TAG, "target lookup failed", it)
            return null
        }
        if (addOns.isEmpty()) {
            Log.i(TAG, "no WoW client for program=$program args=$args")
            return null
        }

        val sink = DroidDeckTouchSink(padBridge, surfaceView, showKeyboard, hideKeyboard)
        WowTouchLayer.attach(root, surfaceView, sink, typeText, openQuickMenu)
        val layer = WowTouchLayer.root ?: return null
        val session = Session(layer, sink, onActive)
        session.follow()

        val pads = InputDevice.getDeviceIds().count { PadBridge.isFromController(InputDevice.getDevice(it)) }
        val mode = sessionMode(TouchSettings.uiMode(context), TouchSettings.bool(context, TouchOption.PAD_HANDOFF), pads)
        val appContext = context.applicationContext
        pool.execute {
            addOns.forEach { WowTouchFiles.sync(appContext, it, touch = true, mode = mode, pads = pads) }
        }
        Log.i(TAG, "overlay armed for ${addOns.joinToString { it.path }}")
        return session
    }
}
