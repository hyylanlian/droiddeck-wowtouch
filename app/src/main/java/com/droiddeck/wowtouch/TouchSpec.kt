package com.droiddeck.wowtouch

data class Chord(val mods: List<Int>, val key: Int)

/** Session control chord = CTRL+SHIFT+key. Keys must match KEYS in the addon's Control.lua. */
enum class Control(val key: Int) {
    SESSION_TOUCH(EvdevKey.SEMICOLON), SESSION_PAD(EvdevKey.APOSTROPHE), SESSION_DESKTOP(EvdevKey.COMMA), RESYNC(EvdevKey.PERIOD),
    WHEEL_ON(EvdevKey.BRACKET_LEFT), WHEEL_OFF(EvdevKey.BRACKET_RIGHT), RELOAD(EvdevKey.SLASH), OPEN_HUB(EvdevKey.BACKSLASH),
}

// CHAT is Enter, the game's own open-chat key: the edit box takes focus and the IME follows it (Sync).
enum class KeyButton(val id: String, val chord: Chord) { JUMP("JUMP", Chord(emptyList(), EvdevKey.SPACE)), USE("USE", cs(EvdevKey.F1)), CHAT("CHAT", Chord(emptyList(), EvdevKey.ENTER)) }

enum class LatchMode { OFF, ONE_SHOT, LOCK }

enum class MouseButton { LEFT, RIGHT }

private fun cs(key: Int) = Chord(listOf(EvdevKey.CTRL_L, EvdevKey.SHIFT_L), key)

object TouchSpec {
    const val ADDON_FOLDER = "ForeverGo"
    const val OLD_ADDON_FOLDER = "ForeverywhereTouch"   // the addon's name before ForeverGo
    // The core (ADDON_FOLDER: Settings.lua, heartbeat, SavedVariables) loads one of the other two per mode (Core.lua loadMode).
    val ADDON_FOLDERS = listOf(ADDON_FOLDER, "ForeverGo_Touch", "ForeverGo_Controller")
    // key timing
    const val TAP_HOLD_MS = 60L
    const val MOD_LEAD_MS = 0L          // raise to 30 if modified chords misfire on device

    // stick
    const val STICK_ZONE_W_FRAC = 0.38f; const val STICK_ZONE_H_FRAC = 0.42f   // bottom-left, Wild Rift-style floating zone
    const val STICK_R_DP = 56f
    const val STICK_REST_X_FRAC = 0.3f; const val STICK_REST_Y_FRAC = 0.6f   // idle stick centre, share of its zone
    const val STICK_DEADZONE = 0f; const val STICK_DEADZONE_MAX = 0.2f   // default and limit of the Touch controls setting
    const val STICK_TAP_SLOP = 0.08f   // past this the touch is a move, so the stick no longer clicks or hold-clicks
    const val STICK_REST_ALPHA = 0.25f
    const val AUTORUN_RAW_MAG = 2.2f    // finger ≥ 2.2 radii out, within ±30° of forward, on release
    const val AUTORUN_CONE_DEG = 30f
    const val STICK_KNOB_FRAC = 0.34f   // knob radius / base radius
    const val STICK_SHOW_LOCK_RAW = 1.4f   // lock badge appears once the finger is well past the ring edge
    const val AUTORUN_BADGE_R_DP = 16f; const val AUTORUN_BADGE_DIST = 2.5f   // badge centre, in base radii above the stick centre
    const val STICK_FADE_MS = 150f
    const val STICK_GOLD_HI = 0xFFF6D77A.toInt(); const val STICK_GOLD_MID = 0xFFB8862E.toInt(); const val STICK_GOLD_LO = 0xFF6E4A16.toInt()
    val AUTORUN_CHORD = cs(EvdevKey.F3)
    val STICK_FWD = EvdevKey.W; val STICK_BACK = EvdevKey.S
    val STICK_LEFT = EvdevKey.Q; val STICK_RIGHT = EvdevKey.E          // strafe, WoW defaults

    // shared touch rules (Lasthavens, confirmed)
    const val TAP_MAX_MS = 300L
    const val TAP_MAX_TRAVEL_DP = 20f
    const val HOLD_RIGHT_CLICK_MS = 450

    // iteration 2: cursor gestures, key buttons, latch, session
    const val DRAG_SLOP_DP = 10f; const val HOVER_WAIT_MS = 80L; const val REST_DRAG_MS = 200L
    const val CLICK_MS = 40L; const val PREEMPT_TAP_MS = 200L
    const val PINCH_STEP_DP = 30f; const val TWO_FINGER_SLOP_DP = 12f; const val SCROLL_STEP_DP = 24f
    const val CAMERA_GAIN = 1.0f; const val PARK_MS = 1500L
    const val KEY_BTN_R_DP = 19f; const val RIM_DP = 1.5f
    const val SHIELD_DP = 6f            // a finger landing this close to the stick or a key is swallowed until it lifts (Touchbars)
    const val LATCH_RELEASE_MS = 80L; const val LATCH_DOUBLE_TAP_MS = 300L
    const val PAD_DEBOUNCE_MS = 600L; const val RECONCILE_MS = 1000L
    const val SAVE_WAIT_MS = 3000L; const val SAVE_POLL_MS = 100L   // reload before stop: longest wait, and how often to look
    val LATCH_MODS = listOf(EvdevKey.SHIFT_L, EvdevKey.CTRL_L, EvdevKey.ALT_L)

    // other elements
    const val MIC_R_DP = 13f            // 26 dp: the addon draws it in the slot look (Buttons.lua key MIC)

    // WoW-like colours: action-button gold rim, NORMAL_FONT_COLOR gold text, dark translucent fill
    const val GOLD_RIM = 0xFFC9A06A.toInt()
    const val GOLD_TEXT = 0xFFFFD100.toInt()
    const val DARK_FILL = 0x99101014.toInt()
}
