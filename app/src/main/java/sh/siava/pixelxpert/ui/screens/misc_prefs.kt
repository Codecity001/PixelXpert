package sh.siava.pixelxpert.ui.screens

import sh.siava.pixelxpert.R
import sh.siava.pixelxpert.ui.prefs.PrefScreen
import sh.siava.pixelxpert.ui.prefs.node.ActionRow
import sh.siava.pixelxpert.ui.prefs.node.Category
import sh.siava.pixelxpert.ui.prefs.node.Illustration
import sh.siava.pixelxpert.ui.prefs.node.SliderPref
import sh.siava.pixelxpert.ui.prefs.node.SwitchPref
import sh.siava.pixelxpert.ui.prefs.node.TextPref

val misc_prefs: PrefScreen = PrefScreen(
	key = "misc_prefs",
	nodes = listOf(
		Illustration(key = "misc_illustration", lottieRawRes = R.raw.android_device, ignore = true),
		Category(
			title = R.string.system_tools_category,
			ignore = true,
			children = listOf(
				SwitchPref(
					key = "PXInSettings",
					title = R.string.px_in_settings_title,
					default = "true",
					summaryOn = R.string.general_on,
					summaryOff = R.string.general_off,
				),
				SwitchPref(
					key = "sysui_tuner",
					titleText = "SystemUI Tuner",
					default = "false",
					summaryOn = R.string.general_on,
					summaryOff = R.string.general_off,
				),
				SwitchPref(
					key = "pin_wireless_adb",
					title = R.string.pin_wireless_adb_title,
					summary = R.string.pin_wireless_adb_summary,
					default = "false",
				),
				TextPref(
					key = "pinned_adb_port",
					title = R.string.pinned_adb_port_title,
					summary = R.string.pinned_adb_port_summary,
					default = "5555",
					dependency = "pin_wireless_adb",
				),
				SwitchPref(
					key = "EnableClipboardSmartActions",
					title = R.string.clipboard_smart_actions_title,
					default = "false",
					summaryOn = R.string.general_on,
					summaryOff = R.string.general_off,
				),
			),
		),
		Category(
			title = R.string.system_time_title,
			ignore = true,
			children = listOf(
				SwitchPref(
					key = "SyncNTPTime",
					title = R.string.sync_ntp_time_title,
					default = "false",
					summaryOn = R.string.general_on,
					summaryOff = R.string.general_off,
				),
				SliderPref(
					key = "TimeSyncInterval",
					title = R.string.ntp_time_interval_title,
					default = "24",
					min = 12f,
					max = 120f,
					step = 12f,
					valueCount = 1,
				),
				TextPref(
					key = "NTPServers",
					title = R.string.ntp_servers_title,
					summary = R.string.ntp_servers_summary,
					default = "0.pool.ntp.org;1.pool.ntp.org",
				),
				ActionRow(key = "SyncNTPTimeNow", title = R.string.sync_ntp_time_now_title),
			),
		),
	),
)
