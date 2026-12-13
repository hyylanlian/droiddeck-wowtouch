package com.droiddeck.wowtouch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WowTouchLayerEditTest {
    @Test fun jumpStepsAsideInEditMode() {
        assertTrue(WowTouchLayer.shown("key:JUMP", SessionMode.TOUCH, BeaconState(0), padVoice = false))
        assertFalse(WowTouchLayer.shown("key:JUMP", SessionMode.TOUCH, BeaconState(1 shl 4), padVoice = false))
    }

    /** A game whose strip cannot be read still gets the touch controls: the agent's window is the whole signal there. */
    @Test fun anUnreadStripStillShowsTheControls() {
        val synthetic = WowTouchLayer.displayBeacon(null, touch = true, interactive = true)!!

        assertTrue(synthetic.session)
        assertFalse(synthetic.window)
        assertTrue(WowTouchLayer.shown("stick", SessionMode.TOUCH, synthetic, padVoice = false))
        assertTrue(WowTouchLayer.shown("key:JUMP", SessionMode.TOUCH, synthetic, padVoice = false))
        assertNull(WowTouchLayer.displayBeacon(null, touch = true, interactive = false))
        assertNull(WowTouchLayer.displayBeacon(null, touch = false, interactive = true))
        assertEquals(BeaconState(1 shl 1), WowTouchLayer.displayBeacon(BeaconState(1 shl 1), touch = true, interactive = true))
    }
}
