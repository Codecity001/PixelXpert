package sh.siava.pixelxpert.ui.screens

import sh.siava.pixelxpert.R
import sh.siava.pixelxpert.ui.prefs.PrefScreen
import sh.siava.pixelxpert.ui.prefs.node.Category
import sh.siava.pixelxpert.ui.prefs.node.Illustration
import sh.siava.pixelxpert.ui.prefs.node.ListPref
import sh.siava.pixelxpert.ui.prefs.node.SliderPref
import sh.siava.pixelxpert.ui.prefs.node.SwitchPref

val gestures_prefs: PrefScreen = PrefScreen(
	key = "gestures_prefs",
	nodes = listOf(
		Illustration(key = "button_illustration", lottieRawRes = R.raw.lottie_button, ignore = true),
		Category(
			title = R.string.gestures_screen_wake_category,
			ignore = true,
			children = listOf(
				SwitchPref(
					key = "doubleTapToWake",
					title = R.string.so_double_tap_wake_title,
					summary = R.string.so_double_tap_wake_summary,
					default = "false",
				),
				SwitchPref(
					key = "TapToShowAmbient",
					title = R.string.so_tap_to_show_ambient_title,
					summary = R.string.so_tap_to_show_ambient_summary,
					default = "false",
				),
				SwitchPref(
					key = "PickToShowAmbient",
					title = R.string.so_pick_to_show_ambient_title,
					summary = R.string.so_pick_to_show_ambient_summary,
					default = "false",
				),
			),
		),
		Category(
			title = R.string.sleep_on_flat_screen_tile_title,
			ignore = true,
			children = listOf(
				SwitchPref(
					key = "SleepOnFlatScreen",
					title = R.string.sleep_on_flat_screen_title,
					default = "false",
					summaryOn = R.string.general_on,
					summaryOff = R.string.general_off,
				),
				SliderPref(
					key = "FlatStandbyTime",
					title = R.string.flat_screen_timeout_title,
					default = "5",
					dependency = "SleepOnFlatScreen",
					min = 5f,
					max = 100f,
					step = 5f,
					valueCount = 1,
				),
				SwitchPref(
					key = "SleepOnFlatRespectWakeLock",
					title = R.string.flat_screen_timeout_respect_wakelock_title,
					default = "true",
					dependency = "SleepOnFlatScreen",
					summaryOn = R.string.general_on,
					summaryOff = R.string.general_off,
				),
			),
		),
		Category(
			title = R.string.gestures_hardware_torch_category,
			ignore = true,
			children = listOf(
				SwitchPref(
					key = "controlFlashWithVolKeys",
					title = R.string.control_flashlight_with_volume_keys,
					default = "false",
					summaryOn = R.string.general_on,
					summaryOff = R.string.general_off,
				),
			),
		),
		Category(
			title = R.string.gestures_homescreen_category,
			ignore = true,
			children = listOf(
				ListPref(
					key = "homeDoubleTapAction",
					title = R.string.home_double_tap_action_title,
					summary = R.string.home_double_tap_action_summary,
					default = "-1",
					entries = R.array.home_double_tap_action_titles,
					entryValues = R.array.home_double_tap_action_codes,
				),
			),
		),
		Category(
			title = R.string.while_screen_is_off_title,
			ignore = true,
			children = listOf(
				ListPref(
					key = "longPressPowerButtonScreenOff",
					title = R.string.remap_long_press_power_button_title,
					default = "0",
					entries = R.array.physical_remap_action_names,
					entryValues = R.array.physical_remap_action_values,
				),
				ListPref(
					key = "doublePressPowerButtonScreenOff",
					title = R.string.remap_double_press_power_button_title,
					default = "0",
					entries = R.array.physical_remap_action_names,
					entryValues = R.array.physical_remap_action_values,
				),
				ListPref(
					key = "longPressVolumeUpButtonScreenOff",
					title = R.string.remap_long_press_volume_up_button_title,
					default = "0",
					entries = R.array.physical_remap_action_names,
					entryValues = R.array.physical_remap_action_values,
				),
				ListPref(
					key = "longPressVolumeDownButtonScreenOff",
					title = R.string.remap_long_press_volume_down_button_title,
					default = "0",
					entries = R.array.physical_remap_action_names,
					entryValues = R.array.physical_remap_action_values,
				),
			),
		),
		Category(
			title = R.string.while_screen_is_on_title,
			ignore = true,
			children = listOf(
				ListPref(
					key = "longPressPowerButtonScreenOn",
					title = R.string.remap_long_press_power_button_title,
					default = "0",
					entries = R.array.physical_remap_action_names,
					entryValues = R.array.physical_remap_action_values,
				),
				ListPref(
					key = "doublePressPowerButtonScreenOn",
					title = R.string.remap_double_press_power_button_title,
					default = "0",
					entries = R.array.physical_remap_action_names,
					entryValues = R.array.physical_remap_action_values,
				),
			),
		),
	),
)
