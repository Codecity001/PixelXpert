package sh.siava.pixelxpert.ui.screens

import sh.siava.pixelxpert.R
import sh.siava.pixelxpert.ui.prefs.PrefScreen
import sh.siava.pixelxpert.ui.prefs.node.Category
import sh.siava.pixelxpert.ui.prefs.node.SliderPref
import sh.siava.pixelxpert.ui.prefs.node.SwitchPref

val display_prefs: PrefScreen = PrefScreen(
	key = "display_prefs",
	nodes = listOf(
		Category(
			title = R.string.display_brightness_resolution_category,
			ignore = true,
			children = listOf(
				SliderPref(
					key = "BrightnessRange",
					title = R.string.brightness_range_title,
					summary = R.string.brightness_range_not_linear,
					default = "0,100",
					min = 0f,
					max = 100f,
					step = 1f,
					valueCount = 2,
				),
				SwitchPref(
					key = "displayOverrideEnabled",
					title = R.string.display_resolution_switch_title,
					summary = R.string.display_resolution_switch_summary,
					default = "false",
				),
				SliderPref(
					key = "displayOverride",
					title = R.string.display_resolution_title,
					default = "100",
					min = 50f,
					max = 200f,
					step = 5f,
					valueCount = 1,
				),
			),
		),
		Category(
			title = R.string.display_layout_category,
			ignore = true,
			children = listOf(
				SwitchPref(
					key = "allScreenRotations",
					title = R.string.allow_all_screen_rotations,
					summary = R.string.allow_all_screen_rotations_summary,
					default = "false",
					summaryOn = R.string.general_on,
					summaryOff = R.string.general_off,
				),
				SwitchPref(
					key = "noCutoutEnabled",
					title = R.string.force_no_cutout,
					default = "false",
					summaryOn = R.string.general_on,
					summaryOff = R.string.general_off,
				),
				SwitchPref(
					key = "HideAppHandle",
					title = R.string.hide_app_handle_title,
					summary = R.string.hide_app_handle_summary,
					default = "false",
				),
			),
		),
		Category(
			title = R.string.display_capture_category,
			ignore = true,
			children = listOf(
				SwitchPref(
					key = "ScreenshotChordInsecure",
					title = R.string.screenshot_insecure,
					default = "false",
					summaryOn = R.string.general_on,
					summaryOff = R.string.general_off,
				),
				SwitchPref(
					key = "InsecureScreenRecord",
					title = R.string.screen_record_insecure,
					default = "false",
					summaryOn = R.string.general_on,
					summaryOff = R.string.general_off,
				),
			),
		),
	),
)
