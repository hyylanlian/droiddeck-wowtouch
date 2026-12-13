package com.droiddeck.wowtouch

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.droiddeck.launcher.R
import com.droiddeck.launcher.ui.MenuHost
import com.droiddeck.launcher.ui.SegmentedTabs
import com.droiddeck.launcher.ui.SettingsGroup
import com.droiddeck.launcher.ui.SettingsRow
import com.droiddeck.launcher.ui.SliderRow
import com.droiddeck.launcher.ui.ToggleRow
import java.util.Locale

/** One switch of the overlay or the addon, with the label the drawer shows it by. */
private class OptionRow(val option: TouchOption, val label: Int)

private val APP_ROWS = listOf(
    OptionRow(TouchOption.STICK, R.string.wowtouch_stick),
    OptionRow(TouchOption.STICK_AUTORUN, R.string.wowtouch_stick_autorun),
    OptionRow(TouchOption.STICK_LOCK, R.string.wowtouch_stick_lock),
    OptionRow(TouchOption.KEY_BUTTONS, R.string.wowtouch_key_buttons),
    OptionRow(TouchOption.MOD_LATCH, R.string.wowtouch_mod_latch),
    OptionRow(TouchOption.MIC, R.string.wowtouch_mic),
    OptionRow(TouchOption.TWO_FINGER_TURN, R.string.wowtouch_two_finger_turn),
    OptionRow(TouchOption.KB_SWIPE, R.string.wowtouch_kb_swipe),
    OptionRow(TouchOption.HAPTICS, R.string.wowtouch_haptics),
    OptionRow(TouchOption.PAD_HANDOFF, R.string.wowtouch_pad_handoff),
)

/** App-owned or shared by the in-game hub ([TouchOwner]); the addon-owned ones are listed with the value read back. */
private val ADDON_ROWS = listOf(
    OptionRow(TouchOption.ADDON_UI, R.string.wowtouch_addon_ui),
    OptionRow(TouchOption.WHEEL, R.string.wowtouch_wheel),
    OptionRow(TouchOption.WHEEL_FOLD, R.string.wowtouch_wheel_fold),
    OptionRow(TouchOption.WHEEL_ROW3_HIDE, R.string.wowtouch_wheel_row3_hide),
    OptionRow(TouchOption.WHEEL_EMPTY_FADE, R.string.wowtouch_wheel_empty_fade),
    OptionRow(TouchOption.QUICK_BUTTONS, R.string.wowtouch_quick_buttons),
    OptionRow(TouchOption.LOCK_BUTTONS, R.string.wowtouch_lock_buttons),
    OptionRow(TouchOption.PET_CLUSTER, R.string.wowtouch_pet_cluster),
    OptionRow(TouchOption.CAST_ON_DOWN, R.string.wowtouch_cast_on_down),
    OptionRow(TouchOption.DOCK_LEFT, R.string.wowtouch_dock_left),
    OptionRow(TouchOption.ONE_WINDOW, R.string.wowtouch_one_window),
    OptionRow(TouchOption.WINDOW_SCALE, R.string.wowtouch_window_scale),
    OptionRow(TouchOption.DIM, R.string.wowtouch_dim),
    OptionRow(TouchOption.DIM_ALPHA, R.string.wowtouch_dim_alpha),
    OptionRow(TouchOption.BIG_CLOSE, R.string.wowtouch_big_close),
    OptionRow(TouchOption.WIN_CHARACTER, R.string.wowtouch_win_character),
    OptionRow(TouchOption.WIN_SPELLS, R.string.wowtouch_win_spells),
    OptionRow(TouchOption.WIN_MAP, R.string.wowtouch_win_map),
    OptionRow(TouchOption.WIN_SOCIAL, R.string.wowtouch_win_social),
    OptionRow(TouchOption.WIN_GROUP, R.string.wowtouch_win_group),
    OptionRow(TouchOption.WIN_COLLECTIONS, R.string.wowtouch_win_collections),
    OptionRow(TouchOption.WIN_NPC, R.string.wowtouch_win_npc),
    OptionRow(TouchOption.WIN_BANK, R.string.wowtouch_win_bank),
    OptionRow(TouchOption.WIN_MENUS, R.string.wowtouch_win_menus),
    OptionRow(TouchOption.WIN_OTHER, R.string.wowtouch_win_other),
    OptionRow(TouchOption.WIN_SIDE_FIT, R.string.wowtouch_win_side_fit),
    OptionRow(TouchOption.ITEM_MENU, R.string.wowtouch_item_menu),
    OptionRow(TouchOption.BAGS, R.string.wowtouch_bags),
    OptionRow(TouchOption.COMBINED_BAGS, R.string.wowtouch_combined_bags),
    OptionRow(TouchOption.BAG_SCALE, R.string.wowtouch_bag_scale),
    OptionRow(TouchOption.HUD, R.string.wowtouch_hud),
    OptionRow(TouchOption.HUD_TRACKER, R.string.wowtouch_hud_tracker),
    OptionRow(TouchOption.QUEST_BOX, R.string.wowtouch_quest_box),
    OptionRow(TouchOption.HUD_MINIMAP, R.string.wowtouch_hud_minimap),
    OptionRow(TouchOption.HUD_BUFFS, R.string.wowtouch_hud_buffs),
    OptionRow(TouchOption.HUD_CHAT, R.string.wowtouch_hud_chat),
    OptionRow(TouchOption.HUD_MICRO_MENU, R.string.wowtouch_hud_micro_menu),
    OptionRow(TouchOption.HUD_HIDE_BARS, R.string.wowtouch_hud_hide_bars),
    OptionRow(TouchOption.HUD_UNIT_FRAMES, R.string.wowtouch_hud_unit_frames),
    OptionRow(TouchOption.CHAT_PREVIEW, R.string.wowtouch_chat_preview),
    OptionRow(TouchOption.CHAT_PREVIEW_LINES, R.string.wowtouch_chat_preview_lines),
    OptionRow(TouchOption.TOUCH_STYLE, R.string.wowtouch_touch_style),
    OptionRow(TouchOption.PAD_STYLE, R.string.wowtouch_pad_style),
    OptionRow(TouchOption.FEEL_TARGETING, R.string.wowtouch_feel_targeting),
    OptionRow(TouchOption.FEEL_CAMERA, R.string.wowtouch_feel_camera),
    OptionRow(TouchOption.AUTO_LOOT, R.string.wowtouch_auto_loot),
    OptionRow(TouchOption.BIG_NAMEPLATES, R.string.wowtouch_big_nameplates),
    OptionRow(TouchOption.HIDE_TUTORIALS, R.string.wowtouch_hide_tutorials),
    OptionRow(TouchOption.BEACON, R.string.wowtouch_beacon),
)

/** Sizes are stored as a scale; the sliders work in hundredths of it. */
private const val SCALE_MIN = 50
private const val SCALE_MAX = 220
private const val SCALE_STEP = 5
private val DEADZONE_MAX = (TouchSpec.STICK_DEADZONE_MAX * 100).toInt()

/**
 * Drawer page for a WoW session: the app's own controls, the addon's settings (the game's own hubs own most of them, so the
 * app only reads those back), and the battery saver. A switch writes the pref Settings.lua is rendered from.
 */
@Composable
fun WowTouchSettingsPage(host: MenuHost, track: (String) -> Modifier) {
    val context = LocalContext.current
    var mode by remember { mutableStateOf(TouchSettings.uiMode(context)) }
    var battery by remember { mutableStateOf(TouchSettings.batterySaver(context)) }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            stringResource(R.string.wowtouch_hint),
            fontSize = 12.5.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
        SettingsGroup(stringResource(R.string.wowtouch_controls), key = "wow-touch-mode") {
            SettingsRow(stringResource(R.string.wowtouch_controls), null, sideBySide = true) {
                SegmentedTabs(
                    options = UiMode.entries.map { it to stringResource(uiModeLabel(it)) },
                    selected = mode,
                    modifier = Modifier.padding(end = 8.dp),
                ) { picked ->
                    mode = picked
                    TouchSettings.setUiMode(context, picked)
                    WowTouchHost.refresh()
                }
            }
        }
        SettingsGroup(stringResource(R.string.wowtouch_overlay), key = "wow-touch-overlay") {
            APP_ROWS.forEach { row -> ToggleRowFor(host, row, track) }
            var stickSize by remember { mutableStateOf((TouchLayoutStore.scaleOf(context, "stick") * 100).toInt()) }
            SliderRow(
                label = stringResource(R.string.wowtouch_stick_size),
                hint = null,
                value = stickSize,
                range = SCALE_MIN..SCALE_MAX,
                step = SCALE_STEP,
                format = ::scaleLabel,
                modifier = track("wow-touch-stick-size"),
            ) {
                stickSize = it
                TouchLayoutStore.setScale(context, "stick", it / 100f)
                WowTouchHost.refresh()
            }
            var keySize by remember { mutableStateOf((TouchLayoutStore.scaleOf(context, "key:JUMP") * 100).toInt()) }
            SliderRow(
                label = stringResource(R.string.wowtouch_key_size),
                hint = null,
                value = keySize,
                range = SCALE_MIN..SCALE_MAX,
                step = SCALE_STEP,
                format = ::scaleLabel,
                modifier = track("wow-touch-key-size"),
            ) {
                keySize = it
                TouchLayoutStore.KEY_IDS.forEach { id -> TouchLayoutStore.setScale(context, id, it / 100f) }
                WowTouchHost.refresh()
            }
            var deadzone by remember { mutableStateOf((TouchSettings.stickDeadzone(context) * 100).toInt()) }
            SliderRow(
                label = stringResource(R.string.wowtouch_stick_deadzone),
                hint = null,
                value = deadzone,
                range = 0..DEADZONE_MAX,
                format = { "%.2f".format(Locale.US, it / 100f) },
                modifier = track("wow-touch-deadzone"),
            ) {
                deadzone = it
                TouchSettings.setStickDeadzone(context, it / 100f)
                WowTouchHost.refresh()
            }
        }
        SettingsGroup(
            stringResource(R.string.wowtouch_addon),
            detail = stringResource(R.string.wowtouch_change_in_game),
            key = "wow-touch-addon",
        ) {
            ADDON_ROWS.forEach { row ->
                if (row.option.owner == TouchOwner.ADDON) {
                    SettingsRow(label = stringResource(row.label), hint = null, sideBySide = true) {
                        Text(touchValue(context, row.option), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    ToggleRowFor(host, row, track)
                }
            }
        }
        SettingsGroup(stringResource(R.string.wowtouch_battery), key = "wow-touch-battery") {
            ToggleRow(
                host, "wow-touch-battery-saver", stringResource(R.string.wowtouch_battery_saver),
                stringResource(R.string.wowtouch_battery_saver_hint), battery,
            ) {
                battery = it
                TouchSettings.setBatterySaver(context, it)
                WowTouchHost.refresh()
            }
            var idle by remember { mutableStateOf(TouchSettings.idleSeconds(context)) }
            SliderRow(
                label = stringResource(R.string.wowtouch_battery_idle_after),
                hint = null,
                value = idle,
                range = TouchSettings.IDLE_SECONDS_STEP..TouchSettings.IDLE_SECONDS_MAX,
                step = TouchSettings.IDLE_SECONDS_STEP,
                enabled = battery,
                format = { context.getString(R.string.wowtouch_battery_seconds, it) },
                modifier = track("wow-touch-idle"),
            ) {
                idle = it
                TouchSettings.setIdleSeconds(context, it)
                WowTouchHost.refresh()
            }
        }
    }
}

@Composable
private fun ToggleRowFor(host: MenuHost, row: OptionRow, track: (String) -> Modifier) {
    val context = LocalContext.current
    val option = row.option
    var on by remember(option) { mutableStateOf(TouchSettings.bool(context, option)) }
    ToggleRow(host, "wow-touch-${option.key}", stringResource(row.label), null, on) {
        on = it
        TouchSettings.set(context, option, it)
        WowTouchHost.refresh()
    }
}

private fun uiModeLabel(mode: UiMode) = when (mode) {
    UiMode.AUTO -> R.string.wowtouch_ui_auto
    UiMode.TOUCH -> R.string.wowtouch_ui_touch
    UiMode.PAD -> R.string.wowtouch_ui_pad
    UiMode.DESKTOP -> R.string.wowtouch_ui_desktop
}

/** The addon's current value as the app read it back: a switch reads as on/off, a slider as its number. */
private fun touchValue(context: Context, option: TouchOption): String =
    if (option.default is Boolean) {
        context.getString(if (TouchSettings.bool(context, option)) R.string.wowtouch_on else R.string.wowtouch_off)
    } else {
        "%.2f".format(Locale.US, TouchSettings.float(context, option))
    }

private fun scaleLabel(percent: Int) = "%.2f×".format(Locale.US, percent / 100f)
