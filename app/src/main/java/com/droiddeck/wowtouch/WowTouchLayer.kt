package com.droiddeck.wowtouch

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.children
import android.view.SurfaceView
import com.droiddeck.launcher.input.InputSpace
import kotlin.math.hypot

/**
 * Thin touch overlay over the game's picture. It is a plain view tree, so the split dispatch gives each finger to the control
 * under it and every finger no control claims reaches the cursor view at the bottom (finger = the mouse). Action buttons are
 * addon frames, not views here.
 */
object WowTouchLayer {
    // Bottom → top above the cursor view.
    private val ORDER = listOf("stick", "key:JUMP", "key:USE", "key:CHAT", "latch", "mic")
    private const val PAN_POLL_MS = 100L
    private const val PAN_MARGIN_DP = 8f

    var root: View? = null
        private set

    // What a settings change needs to rebuild the controls without redoing the session.
    private var sinkRef: TouchSink? = null
    private var typeRef: ((String) -> Unit)? = null
    private var cursorRef: View? = null
    private var syncRef: Sync? = null
    private var controlsRef: List<Pair<String, View>> = emptyList()

    /**
     * Whether the layer takes fingers at all. Battle.net starts as a session of its own and the game only appears once its
     * window has the screen and the addon's beacon is live, so until then every finger belongs to the launcher.
     */
    var interactive = false
        set(value) {
            field = value
            val layer = root as? Layer ?: return
            layer.interactive = value
            // Nothing of this layer may show over the launcher: the mask would be a black bar and the controls inert rings.
            layer.visibility = if (value) View.VISIBLE else View.GONE
        }

    /** Builds the layer into [host] and starts the session on [sink]. [surfaceView] is the game's picture, read for the beacon. */
    fun attach(host: FrameLayout, surfaceView: SurfaceView, sink: TouchSink, typeText: (String) -> Unit, openQuickMenu: () -> Unit) {
        val context = host.context
        val haptics = TouchHaptics(context)
        val layer = Layer(context).apply {
            isMotionEventSplittingEnabled = true
            clipChildren = false   // the voice transcript bubble draws outside its button
        }
        val cursor = CursorGestureView(context, sink)
        haptics.view = cursor
        layer.addView(cursor)
        // The beacon strip is read from the game frame before it reaches the screen, so a black mask over it hides it from
        // the player without touching the read. Laid out by Layer from the X screen width (the game draws it in X pixels).
        layer.beaconMask = View(context).apply { setBackgroundColor(Color.BLACK); isClickable = false; isFocusable = false }
        // The game draws the strip in its own 1920×1080 scene space, which the layer scales from.
        layer.xWidth = InputSpace.WIDTH
        layer.xHeight = InputSpace.HEIGHT
        layer.interactive = interactive
        layer.visibility = if (interactive) View.VISIBLE else View.GONE
        layer.addView(layer.beaconMask)
        layer.shield = View(context).apply { visibility = View.INVISIBLE; setOnTouchListener { _, _ -> true } }
        layer.addView(layer.shield)
        sinkRef = sink
        typeRef = typeText
        cursorRef = cursor
        val controls = TouchLayoutStore.load(context, TouchLayoutStore.profile(context)).elements
            .filter { it.visible && TouchLayoutStore.enabled(context, it.id) }
            .sortedBy { ORDER.indexOf(it.id) }
            .mapNotNull { p -> viewFor(context, p, sink, typeText)?.let { p.id to it.apply { tag = p } } }
        controls.forEach { (_, view) -> layer.addView(view) }
        controlsRef = controls
        layer.shielded = controls.filter { (id) -> id != "mic" }.map { (_, view) -> view }

        TouchSession.attach(context, sink)
        StripReader.arm(surfaceView)
        haptics.start()
        val sync = Sync(context, sink, listOf("cursor" to cursor) + controls, layer, host)
        syncRef = sync
        layer.onConfig = sync::run
        val unlisten = TouchSession.listen(sync::run)
        TouchSession.onQuickMenu = openQuickMenu
        // A key moved in the addon's Edit Mode lands here after its reload; the views take the new place at once.
        TouchKeySync.onApplied = {
            val placed = TouchLayoutStore.load(context, TouchLayoutStore.profile(context)).elements.associateBy { it.id }
            controls.forEach { (id, view) -> placed[id]?.let { view.tag = it } }
            layer.requestLayout()
            sync.run()
        }
        sync.run()

        host.addView(layer, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        root = layer
        layer.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) = Unit
            override fun onViewDetachedFromWindow(v: View) {
                unlisten()
                sync.release()
                haptics.stop()
                sink.releaseAll()
                // A newer layer may already own the session.
                if (root !== layer) return
                root = null
                sinkRef = null
                typeRef = null
                cursorRef = null
                syncRef = null
                controlsRef = emptyList()
                TouchKeySync.onApplied = null
                StripReader.disarm()
                TouchSession.onQuickMenu = null
                TouchSession.detach()
            }
        })
    }

    private fun viewFor(context: Context, p: Placed, sink: TouchSink, typeText: (String) -> Unit): View? = when (p.id) {
        "stick" -> MoveStickView(context, sink, TouchSettings.bool(context, TouchOption.STICK_AUTORUN), deadzone = TouchSettings.stickDeadzone(context)) { TouchSettings.bool(context, TouchOption.STICK_LOCK) }
        "mic" -> VoiceTalkButton(context, sink, typeText, p.scale)
        "latch" -> ModifierLatchView(context, sink)
        else -> KeyButton.entries.firstOrNull { "key:${it.id}" == p.id }?.let { KeyButtonsView(context, sink, it, p.scale) }
    }

    /**
     * Which control owns a finger landing at (x, y), given each control's bounds as (l, t, r, b): the nearest one whose bounds,
     * widened by [shield], hold the point; a tie goes to the later (upper) control. Null: the finger is the cursor's. Pure, unit tested.
     */
    fun owner(x: Float, y: Float, rects: List<FloatArray>, shield: Float) = rects.indices.reversed().filter { gap(x, y, rects[it]) <= shield }.minByOrNull { gap(x, y, rects[it]) }

    /**
     * The beacon the controls draw from. The addon's is the authority, but a game whose strip cannot be read still gets the
     * touch UI: a live session with no UI state, which shows the controls and hides nothing they depend on. Pure, tested.
     */
    fun displayBeacon(beacon: BeaconState?, touch: Boolean, interactive: Boolean): BeaconState? =
        beacon ?: if (touch && interactive) BeaconState(1) else null

    /** Rebuilds the controls from the saved layout and settings, after one was changed in the drawer while the game runs. */
    fun refresh() {
        val layer = root as? Layer ?: return
        val sink = sinkRef ?: return
        val type = typeRef ?: return
        val context = layer.context
        controlsRef.forEach { (_, v) -> layer.removeView(v) }
        val placed = TouchLayoutStore.load(context, TouchLayoutStore.profile(context)).elements
            .filter { it.visible && TouchLayoutStore.enabled(context, it.id) }
            .sortedBy { ORDER.indexOf(it.id) }
        val fresh = placed.mapNotNull { p -> viewFor(context, p, sink, type)?.let { p.id to it.apply { tag = p } } }
        fresh.forEach { (_, v) -> layer.addView(v) }
        controlsRef = fresh
        layer.shielded = fresh.filter { (id) -> id != "mic" }.map { (_, v) -> v }
        syncRef?.controls = listOfNotNull(cursorRef?.let { "cursor" to it }) + fresh
        syncRef?.run()
        layer.requestLayout()
    }

    /** Whether a finger landing at (x, y) falls in a shield: near a control but outside every control. Pure, unit tested. */
    fun inShield(x: Float, y: Float, rects: List<FloatArray>, shield: Float) = owner(x, y, rects, shield)?.let { gap(x, y, rects[it]) > 0f } == true

    private fun gap(x: Float, y: Float, r: FloatArray) = hypot(maxOf(r[0] - x, 0f, x - r[2]), maxOf(r[1] - y, 0f, y - r[3]))

    /** Whether the IME follows the addon's edit-box focus. Pure, unit tested. Desktop and a hardware keyboard never lift the screen. */
    fun followsTyping(mode: SessionMode, padKeyboard: Boolean, hardwareKeyboard: Boolean = false) =
        !hardwareKeyboard && mode != SessionMode.DESKTOP && (mode != SessionMode.PAD || padKeyboard)

    /** A QWERTY keyboard that is attached and not hidden. Pure, unit tested. */
    fun hardwareKeyboardConnected(keyboard: Int, hidden: Int) =
        keyboard == Configuration.KEYBOARD_QWERTY && hidden == Configuration.HARDKEYBOARDHIDDEN_NO

    data class AddonChord(
        val keyboard: Boolean,
        val deviceId: Int,
        val virtual: Boolean,
        val ctrl: Boolean,
        val shift: Boolean,
        val keyCode: Int,
    )

    private val ADDON_CHORD_KEYS = intArrayOf(
        KeyEvent.KEYCODE_SLASH, KeyEvent.KEYCODE_SEMICOLON, KeyEvent.KEYCODE_APOSTROPHE, KeyEvent.KEYCODE_COMMA,
        KeyEvent.KEYCODE_PERIOD, KeyEvent.KEYCODE_LEFT_BRACKET, KeyEvent.KEYCODE_RIGHT_BRACKET, KeyEvent.KEYCODE_BACKSLASH,
    )

    /** Physical Ctrl+Shift and an addon control key. Injected chords are not KeyEvents (virtual or deviceId -1). */
    fun swallowsAddonChord(key: AddonChord) =
        key.keyboard && key.deviceId != -1 && !key.virtual && key.ctrl && key.shift && key.keyCode in ADDON_CHORD_KEYS

    /**
     * Which Android control shows. Pure, unit tested. No beacon = loading screen, login or character select (addons aren't
     * running there): only the cursor stays. Outside the touch session only the voice button may stay (Controller: its switch).
     * The cursor gesture layer stays in every mode: with a controller, taps still click the game UI (its drags never turn the camera).
     */
    fun shown(id: String, mode: SessionMode, beacon: BeaconState?, padVoice: Boolean) = when {
        id == "cursor" -> true
        beacon == null -> false
        mode != SessionMode.TOUCH && id != "mic" -> false
        mode == SessionMode.PAD && !padVoice -> false
        // Panels and bags dock on the left, where the stick and the voice button sit.
        id == "stick" || id == "mic" || id == "key:CHAT" -> !beacon.window && !beacon.edit
        // In Edit Mode the addon's box for the latch takes the drag.
        id == "latch" -> !beacon.edit
        id == "key:USE" -> beacon.interact && !beacon.window && !beacon.edit
        // The app's Jump rect lies over the addon's Jump box: in Edit Mode the tap must reach the game.
        id == "key:JUMP" -> !beacon.edit
        else -> true
    }

    /** Session and beacon → which Android controls show, plus the IME following the addon's edit-box focus. */
    private class Sync(private val context: Context, private val sink: TouchSink, var controls: List<Pair<String, View>>, private val layer: Layer, private val host: View) {
        private var following = true
        private val handler = Handler(Looper.getMainLooper())
        private val keyboard = KeyboardFollower(sink::showKeyboard, sink::hideKeyboard) { delay, task ->
            val run = Runnable(task)
            handler.postDelayed(run, delay)
            val cancel: () -> Unit = { handler.removeCallbacks(run) }
            cancel
        }

        // The keyboard's height arrives through window insets as it animates in, with no callback this view is sure to get:
        // poll it while an edit box is focused.
        private val panPoll = object : Runnable {
            override fun run() {
                pan()
                if (following && TouchSession.ui?.edit != null) handler.postDelayed(this, PAN_POLL_MS)
            }
        }

        fun release() {
            keyboard.forceHide()
            handler.removeCallbacks(panPoll)
            lift(0f)
        }

        private fun pan() {
            val ime = ViewCompat.getRootWindowInsets(layer)?.getInsets(WindowInsetsCompat.Type.ime())?.bottom ?: 0
            val at = IntArray(2).also(layer::getLocationInWindow)
            val covered = at[1] + layer.pan + layer.height - (layer.rootView.height - ime)
            val box = TouchSession.ui?.edit.takeIf { following }
            lift(KeyboardPan.shift(box, layer.height.toFloat(), covered.coerceAtLeast(0f), PAN_MARGIN_DP * layer.resources.displayMetrics.density))
        }

        private fun lift(shift: Float) {
            if (shift == layer.pan) return
            layer.pan = shift
            host.translationY = -shift
        }


        fun run() {
            val (live, mode) = TouchSession.beacon to TouchSession.mode
            val beacon = displayBeacon(live, mode == SessionMode.TOUCH, layer.interactive)
            val config = context.resources.configuration
            val hardware = hardwareKeyboardConnected(config.keyboard, config.hardKeyboardHidden)
            val follow = followsTyping(mode, TouchSettings.bool(context, TouchOption.PAD_KEYBOARD), hardware)
            if (!follow && following) keyboard.forceHide()
            keyboard.update(follow && beacon?.typing == true)
            following = follow
            handler.removeCallbacks(panPoll)
            panPoll.run()
            val padVoice = TouchSettings.bool(context, TouchOption.PAD_VOICE)
            controls.forEach { (id, view) -> view.visibility = if ((view.tag as? Placed)?.visible != false && shown(id, mode, beacon, padVoice)) View.VISIBLE else View.GONE }
            controls.forEach { (_, view) -> (view as? VoiceTalkButton)?.drawFace = mode != SessionMode.TOUCH }
        }
    }

    /** Lays each control at its saved place; untagged children (the cursor view) fill the layer. */
    private class Layer(context: Context) : FrameLayout(context) {
        private val density = resources.displayMetrics.density
        private val margin = TouchSpec.SHIELD_DP * density
        var beaconMask: View? = null
        var shield: View? = null
        var shielded: List<View> = emptyList()
        var xWidth = 0
        var xHeight = 0

        /** px the host is lifted over the keyboard. XServerScreen hands touches over in unlifted coordinates. */
        var pan = 0f

        /** False while no WoW session is live: the fingers are the launcher's and this layer must not see them. */
        var interactive = false

        /** Keyboard plug: the activity lists keyboard|keyboardHidden in configChanges, so the view must re-read it. */
        var onConfig: (() -> Unit)? = null

        override fun onConfigurationChanged(newConfig: Configuration) {
            super.onConfigurationChanged(newConfig)
            onConfig?.invoke()
        }

        override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
            if (!interactive) return false
            if (pan == 0f) return dispatchShielded(ev)
            ev.offsetLocation(0f, pan)
            try {
                return dispatchShielded(ev)
            } finally {
                ev.offsetLocation(0f, -pan)
            }
        }

        // The swallow view joins the hit test only for a finger landing in a shield. It stays that finger's target until lift
        // while invisible; visible, it would also take every later finger landing anywhere, being full screen.
        private fun dispatchShielded(ev: MotionEvent): Boolean {
            val (action, shield) = ev.actionMasked to shield
            if (shield == null || (action != MotionEvent.ACTION_DOWN && action != MotionEvent.ACTION_POINTER_DOWN)) return super.dispatchTouchEvent(ev)

            val i = ev.actionIndex
            val rects = shielded.filter { it.visibility == VISIBLE }.map { floatArrayOf(it.left.toFloat(), it.top.toFloat(), it.right.toFloat(), it.bottom.toFloat()) }
            shield.visibility = if (inShield(ev.getX(i), ev.getY(i), rects, margin)) VISIBLE else INVISIBLE

            return super.dispatchTouchEvent(ev).also { shield.visibility = INVISIBLE }
        }

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val (w, h) = MeasureSpec.getSize(widthMeasureSpec) to MeasureSpec.getSize(heightMeasureSpec)
            setMeasuredDimension(w, h)
            fun exactly(px: Float) = MeasureSpec.makeMeasureSpec(px.toInt(), MeasureSpec.EXACTLY)
            children.forEach { child ->
                val (cw, ch) = (child.tag as? Placed)?.let { TouchLayoutStore.sizePx(it.id, it.scale, w.toFloat(), h.toFloat(), density) } ?: (w.toFloat() to h.toFloat())
                child.measure(exactly(cw), exactly(ch))
            }
        }

        override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
            val (w, h) = right - left to bottom - top
            val safe = TouchLayoutStore.safeArea(context)
            children.forEach { child ->
                if (child === beaconMask) {
                    val sx = if (xWidth > 0) w.toFloat() / xWidth else 1f
                    val sy = if (xHeight > 0) h.toFloat() / xHeight else sx
                    val (mw, mh) = ((BeaconCodec.CELLS + BeaconV2.CELLS) * BeaconCodec.CELL_PX * sx).toInt() + 2 to (BeaconCodec.CELL_PX * sy).toInt() + 2
                    return@forEach child.layout(0, h - mh, mw, h)
                }
                val p = child.tag as? Placed
                if (p == null) return@forEach child.layout(0, 0, w, h)
                val (l, t) = TouchLayoutStore.bounds(p, w.toFloat(), h.toFloat(), density, safe)
                child.layout(l.toInt(), t.toInt(), l.toInt() + child.measuredWidth, t.toInt() + child.measuredHeight)
            }
        }
    }
}
