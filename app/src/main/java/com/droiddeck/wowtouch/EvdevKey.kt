package com.droiddeck.wowtouch

/**
 * Linux input-event key codes (the values the compositor's `nativeSendKey` takes), for the keys the touch layer presses.
 * `EvdevKeys.fromKeyCode` maps Android KeyEvents only, so the codes the addon binds live here.
 */
object EvdevKey {
    const val ESC = 1
    const val ENTER = 28
    const val Q = 16
    const val W = 17
    const val E = 18
    const val S = 31
    const val CTRL_L = 29
    const val ALT_L = 56
    const val SHIFT_L = 42
    const val SPACE = 57
    const val F1 = 59
    const val F3 = 61
    const val BRACKET_LEFT = 26
    const val BRACKET_RIGHT = 27
    const val SEMICOLON = 39
    const val APOSTROPHE = 40
    const val BACKSLASH = 43
    const val COMMA = 51
    const val PERIOD = 52
    const val SLASH = 53
}
