package sh.siava.pixelxpert.ui.screens

import sh.siava.pixelxpert.R
import sh.siava.pixelxpert.ui.prefs.PrefScreen
import sh.siava.pixelxpert.ui.prefs.node.Category
import sh.siava.pixelxpert.ui.prefs.node.SliderPref
import sh.siava.pixelxpert.ui.prefs.node.SwitchPref

val power_prefs: PrefScreen = PrefScreen(
	key = "power_prefs",
	nodes = listOf(
		Category(
			title = R.string.power_charging_category,
			ignore = true,
			children = listOf(
				SliderPref(
					key = "FastChargingWattage",
					title = R.string.fast_charging_threshold_title,
					default = "5",
					min = 5f,
					max = 50f,
					step = 5f,
					valueCount = 1,
				),
				SwitchPref(
					key = "advancedPowerMenu",
					title = R.string.advanced_power_menu_title,
					default = "false",
					summaryOn = R.string.general_on,
					summaryOff = R.string.general_off,
				),
			),
		),
		Category(
			title = R.string.power_flashlight_category,
			ignore = true,
			children = listOf(
				SwitchPref(
					key = "enable_high_brightness_flashlight",
					title = R.string.enable_high_brightness_flashlight_title,
					summary = R.string.enable_high_brightness_flashlight_summary,
					default = "false",
				),
				SwitchPref(
					key = "AnimateFlashlight",
					title = R.string.flashlight_fade_effect,
					default = "false",
					summaryOn = R.string.general_on,
					summaryOff = R.string.general_off,
				),
			),
		),
	),
)
