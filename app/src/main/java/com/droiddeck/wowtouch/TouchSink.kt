package com.droiddeck.wowtouch

import android.view.View

/** Everything a touch view may do to the game. Main thread only. */
interface TouchSink {
    fun tap(chord: Chord)                       // press mods+key, auto release after TAP_HOLD_MS
    fun keyDown(key: Int)                       // held keys (stick). idempotent
    fun keyUp(key: Int)                         // idempotent
    fun clickAt(from: View, x: Float, y: Float) // left click at a point given in `from` coords
    fun rightClickAt(from: View, x: Float, y: Float)
    fun showKeyboard()
    fun hideKeyboard()
    fun releaseAll()                            // release every held key + pending chord
    fun leftStick(x: Float, y: Float)           // virtual Xbox pad left stick, -1..1, y up-positive

    var enabled: Boolean                        // false: all calls except control(), show/hideKeyboard() are dropped; setter false runs releaseAll()
    fun control(control: Control)
    fun pointerTo(from: View, x: Float, y: Float)   // absolute move, point in `from` coords -> scene coords
    fun pointerBy(dxPx: Float, dyPx: Float)         // relative move, view px scaled to scene px
    fun button(button: MouseButton, down: Boolean)  // idempotent; tracked for releaseAll
    fun wheel(steps: Int)                           // + up / - down
    fun latch(mod: Int, mode: LatchMode)
    fun latchOf(mod: Int): LatchMode
    var onLatchChanged: (() -> Unit)?
    /** Unplug and re-plug the stick's virtual pad so the game lists it again; false when the pad cannot be re-plugged here. */
    fun replugPad(reason: String): Boolean = false
    fun afterClick()                                // release ONE_SHOT latches after LATCH_RELEASE_MS
}
