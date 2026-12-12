package com.droiddeck.wowtouch

import android.os.Handler
import android.os.Looper
import android.view.View
import com.droiddeck.launcher.input.InputRole
import com.droiddeck.launcher.input.InputSpace
import com.droiddeck.launcher.input.PadBridge
import com.droiddeck.launcher.input.PointerGestures
import com.droiddeck.launcher.wayland.WaylandCompositor

/**
 * The touch layer's only way into the game: keys through the compositor's evdev pipe, the pointer through its scene input,
 * and the stick through the virtual pad [padBridge] already publishes. Main thread only.
 *
 * [surfaceView] is the game's picture: a point handed in `from` coords is moved onto it, then scaled into the compositor's
 * 1920×1080 scene space the same way the app's own touches are.
 */
class DroidDeckTouchSink(
    private val padBridge: PadBridge,
    private val surfaceView: View,
    private val onShowKeyboard: () -> Unit,
    private val onHideKeyboard: () -> Unit,
) : TouchSink {
    private val handler = Handler(Looper.getMainLooper())
    /** Identity for [PadBridge]'s per-owner stick state: the stick this layer drives, not the app's own on-screen pad. */
    private val owner = Any()

    private val held = mutableSetOf<Int>()
    private var pendingRelease: Runnable? = null
    private var pendingPress: Runnable? = null
    private val controlHeld = mutableSetOf<Int>()
    private var controlRelease: Runnable? = null
    private val buttons = mutableSetOf<MouseButton>()
    private val latches = mutableMapOf<Int, LatchMode>()
    private var latchRelease: Runnable? = null
    private var stickDropLogged = false

    override fun tap(chord: Chord) {
        if (!enabled) return
        flushPending()
        val (mods, key) = chord
        val pressed = mods.filter { held.add(it) }
        pressed.forEach(::press)
        // Chord keys are tracked in `held` while down so releaseAll can always find them.
        val press = Runnable { if (held.add(key)) press(key) }
        val release = Runnable {
            pendingRelease = null
            if (held.remove(key)) release(key)
            pressed.asReversed().forEach { if (held.remove(it)) release(it) }
        }
        pendingRelease = release
        if (TouchSpec.MOD_LEAD_MS > 0 && pressed.isNotEmpty()) {
            pendingPress = press
            handler.postDelayed(press, TouchSpec.MOD_LEAD_MS)
            handler.postDelayed(release, TouchSpec.MOD_LEAD_MS + TouchSpec.TAP_HOLD_MS)
        } else {
            press.run()
            handler.postDelayed(release, TouchSpec.TAP_HOLD_MS)
        }
    }

    private fun flushPending() {
        val release = pendingRelease ?: return
        handler.removeCallbacks(release)
        pendingPress?.let { handler.removeCallbacks(it) }
        pendingPress = null
        release.run()
    }

    private fun press(key: Int) = WaylandCompositor.nativeSendKey(key, 1)

    private fun release(key: Int) = WaylandCompositor.nativeSendKey(key, 0)

    override fun keyDown(key: Int) {
        if (!enabled) return
        if (!held.add(key)) return
        press(key)
    }

    override fun keyUp(key: Int) {
        if (!held.remove(key)) return
        release(key)
    }

    override fun clickAt(from: View, x: Float, y: Float) = click("click", from, x, y, MouseButton.LEFT)

    override fun rightClickAt(from: View, x: Float, y: Float) = click("right click", from, x, y, MouseButton.RIGHT)

    /** Move there, press, release after a frame: the game decides a click from the down and the up at the same point. */
    private fun click(name: String, from: View, x: Float, y: Float, button: MouseButton) {
        if (!enabled) return
        pointerTo(from, x, y)
        this.button(button, true)
        handler.postDelayed({
            this.button(button, false)
            afterClick()
        }, CLICK_MS)
    }

    override fun showKeyboard() = onShowKeyboard()

    override fun hideKeyboard() = onHideKeyboard()

    override fun leftStick(x: Float, y: Float) {
        if (!stickReachesPad(TouchSession.mode, enabled, x, y)) {
            if (!stickDropLogged) android.util.Log.i(TouchSession.TAG, "stick dropped: mode ${TouchSession.mode}, enabled $enabled")
            stickDropLogged = true
            return
        }
        if (x == 0f && y == 0f) stickDropLogged = false
        // PadState follows Android's axes, where down is positive; the stick's y is up-positive.
        padBridge.applyTouch(owner, InputRole.PRIMARY) {
            it.leftX = x
            it.leftY = -y
        }
    }

    /** DroidDeck has no unplug/re-plug call for the pad slot it publishes; [PadReplug] keeps trying, harmlessly. */
    override fun replugPad(reason: String) = false

    override var enabled = true
        set(value) { field = value; if (!value) releaseAll() }

    // Own slot: a control chord is never flushed by tap(), and tap() is never flushed by it.
    override fun control(control: Control) {
        controlRelease?.let { handler.removeCallbacks(it); it.run() }
        val pressed = listOf(EvdevKey.CTRL_L, EvdevKey.SHIFT_L).filter { controlHeld.add(it) && held.add(it) }
        val key = control.key
        // Modifiers first: a key pressed before Ctrl+Shift reaches the game as a plain key and the binding never fires.
        pressed.forEach(::press)
        if (controlHeld.add(key)) press(key)
        val release = Runnable {
            controlRelease = null
            if (controlHeld.remove(key)) release(key)
            pressed.asReversed().forEach { if (controlHeld.remove(it) && held.remove(it)) release(it) }
        }
        controlRelease = release
        handler.postDelayed(release, TouchSpec.TAP_HOLD_MS)
    }

    override fun pointerTo(from: View, x: Float, y: Float) {
        if (!enabled) return
        val surface = surfaceView
        val (width, height) = surface.width to surface.height
        if (width == 0 || height == 0) return
        val a = IntArray(2)
        val b = IntArray(2)
        from.getLocationOnScreen(a)
        surface.getLocationOnScreen(b)
        // The layer sits on the picture: a point handed in `from` coords is where the layer draws it.
        val px = x + a[0] - b[0]
        val py = y + a[1] - b[1]
        WaylandCompositor.nativeSendPointer(1, InputSpace.x(px, width), InputSpace.y(py, height))
    }

    override fun pointerBy(dxPx: Float, dyPx: Float) {
        if (!enabled) return
        val (width, height) = surfaceView.width to surfaceView.height
        if (width == 0 || height == 0) return
        val scene = com.droiddeck.launcher.session.SessionState.outputSize
        val aspect = minOf(width.toFloat() / scene.first, height.toFloat() / scene.second)
        if (!(aspect > 0f)) return
        WaylandCompositor.sendPointerDelta(dxPx / aspect, dyPx / aspect)
    }

    override fun button(button: MouseButton, down: Boolean) {
        if (down && !enabled) return
        if (!(if (down) buttons.add(button) else buttons.remove(button))) return
        val code = if (button == MouseButton.LEFT) PointerGestures.BTN_LEFT else PointerGestures.BTN_RIGHT
        WaylandCompositor.nativeSendSceneInput(WaylandCompositor.SCENE_BUTTON, code, if (down) 1 else 0)
    }

    override fun wheel(steps: Int) {
        if (!enabled || steps == 0) return
        // The scene's wheel axis counts up as down; the touch layer's steps count up as up.
        WaylandCompositor.nativeSendSceneInput(WaylandCompositor.SCENE_WHEEL, -steps, 0)
    }

    override fun latch(mod: Int, mode: LatchMode) {
        if (!enabled && mode != LatchMode.OFF) return
        if (latchOf(mod) == mode) return
        if (mode == LatchMode.OFF) { latches.remove(mod); keyUp(mod) } else { latches[mod] = mode; keyDown(mod) }
        onLatchChanged?.invoke()
    }

    override fun latchOf(mod: Int) = latches[mod] ?: LatchMode.OFF

    override var onLatchChanged: (() -> Unit)? = null

    override fun afterClick() {
        if (!enabled || latches.none { it.value == LatchMode.ONE_SHOT }) return
        latchRelease?.let { handler.removeCallbacks(it) }
        val release = Runnable { latchRelease = null; releaseOneShots() }
        latchRelease = release
        handler.postDelayed(release, TouchSpec.LATCH_RELEASE_MS)
    }

    private fun releaseOneShots() {
        val shots = latches.filterValues { it == LatchMode.ONE_SHOT }.keys
        if (shots.isEmpty()) return
        shots.forEach { latches.remove(it); keyUp(it) }
        onLatchChanged?.invoke()
    }

    override fun releaseAll() {
        leftStick(0f, 0f)
        flushPending()
        latchRelease?.let { handler.removeCallbacks(it) }
        latchRelease = null
        controlRelease?.let { handler.removeCallbacks(it); it.run() }
        buttons.toList().forEach { button(it, false) }
        val hadLatch = latches.isNotEmpty()
        latches.clear()
        held.toList().forEach { keyUp(it) }
    }

    private companion object { const val CLICK_MS = 40L }
}
