package com.droiddeck.wowtouch

import android.content.Context
import android.util.Log
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import android.view.InputDevice
import android.widget.FrameLayout
import com.droiddeck.launcher.input.PadBridge
import java.io.File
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

    /** How often the focused window is asked whether the game has the screen; the beacon itself pushes its changes. */
    private const val POLL_MS = 700L

    private val pool by lazy { Executors.newSingleThreadExecutor { Thread(it, "wow-touch-sync").apply { isDaemon = true } } }

    // What a settings change from the drawer needs to re-sync the clients it was armed for.
    private var synced: List<File> = emptyList()
    private var hostContext: Context? = null
    private var syncedMode = SessionMode.TOUCH
    private var syncedPads = 0

    // Slider drags arrive every frame; one rebuild a moment later is enough and keeps the views from thrashing.
    private const val REFRESH_MS = 150L
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    private var scheduled = false
    private val runRefresh = Runnable {
        scheduled = false
        WowTouchLayer.refresh()
        syncClients()
    }

    class Session internal constructor(
        private val layer: View,
        private val sink: TouchSink,
        private val onActive: (Boolean) -> Unit,
    ) {
        private val closed = AtomicBoolean(false)
        private var unlisten: (() -> Unit)? = null
        private var probeAt = 0L

        /** True while a WoW session is live: the addon's beacon says so, and only then do the fingers belong to this layer. */
        var active = false
            private set

        private val handler = android.os.Handler(android.os.Looper.getMainLooper())
        private val poll = object : Runnable {
            override fun run() {
                if (closed.get()) return
                sync()
                handler.postDelayed(this, POLL_MS)
            }
        }

        /** Reads the session out of the game: the launcher is up first, and the game's own window starts the overlay. */
        internal fun follow() {
            unlisten = TouchSession.listen { sync() }
            sync()
            handler.postDelayed(poll, POLL_MS)
        }

        private fun sync() {
            // The addon's beacon is the authority. The agent's view of the focused window is the fallback: a game whose strip
            // cannot be read (an HDR surface, a copy that keeps failing) still gets the controls, only without its UI state.
            val beacon = TouchSession.beacon?.session == true
            val window = !beacon && wowWindowInFront()
            val on = TouchSession.attached && (beacon || window)
            if (on != active || android.os.SystemClock.uptimeMillis() - probeAt >= PROBE_MS) {
                probeAt = android.os.SystemClock.uptimeMillis()
                Diag.i(TAG, "sync attached=${TouchSession.attached} beacon=$beacon bits=${TouchSession.beacon?.bits} " +
                    "window=$window on=$on agent=${agentProgram()}")
            }
            if (on == active) return
            active = on
            WowTouchLayer.interactive = on
            if (!on) sink.releaseAll()
            if (on) Diag.i(TAG, if (beacon) "WoW session live (beacon)" else "WoW window in front (agent)")
            onActive(on)
        }

        private fun wowWindowInFront() = runCatching {
            com.droiddeck.launcher.ui.WowChat.isWow(agentProgram())
        }.getOrDefault(false)

        private fun agentProgram() =
            runCatching { com.droiddeck.launcher.agent.AgentGuest.gameProgram }.getOrNull()

        /** Back to a plain session: lets the sticks and buttons go, saves in-game edits, drops the addons' watchers. */
        fun detach() {
            if (!closed.compareAndSet(false, true)) return
            unlisten?.invoke()
            unlisten = null
            handler.removeCallbacks(poll)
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

    /** How often the sync prints what it sees while a session has not gone live yet, so a missed beacon is readable. */
    private const val PROBE_MS = 5_000L

    /**
     * A setting changed in the drawer while the game runs: rebuild the controls from it, and rewrite Settings.lua into every
     * client this session armed so the addon's own next read (a `/reload`) sees the same values. Main thread; never throws.
     */
    fun refresh() {
        if (scheduled) return
        scheduled = true
        main.postDelayed(runRefresh, REFRESH_MS)
    }

    private fun syncClients() {
        val context = hostContext ?: return
        val addOns = synced
        val mode = syncedMode
        val pads = syncedPads
        if (addOns.isEmpty()) return
        pool.execute {
            addOns.forEach { WowTouchFiles.sync(context, it, touch = true, mode = mode, pads = pads) }
        }
    }

    /** Mounts the overlay when [program] is a WoW client. [onActive] tells the session to hide or restore its own on-screen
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
        Diag.open(context)
        val addOns = runCatching { WowTouchTargets.resolve(context, program, args) }.getOrElse {
            Diag.w(TAG, "target lookup failed", it)
            return null
        }
        if (addOns.isEmpty()) {
            Diag.i(TAG, "no WoW client for program=$program args=$args")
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
        synced = addOns
        hostContext = context.applicationContext
        syncedMode = mode
        syncedPads = pads
        Diag.i(TAG, "overlay armed for ${addOns.joinToString { it.path }}")
        return session
    }
}
