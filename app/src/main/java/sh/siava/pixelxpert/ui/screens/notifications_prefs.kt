package sh.siava.pixelxpert.ui.screens

import sh.siava.pixelxpert.R
import sh.siava.pixelxpert.ui.prefs.PrefScreen
import sh.siava.pixelxpert.ui.prefs.node.Category
import sh.siava.pixelxpert.ui.prefs.node.ListPref
import sh.siava.pixelxpert.ui.prefs.node.SliderPref
import sh.siava.pixelxpert.ui.prefs.node.SwitchPref

val notifications_prefs: PrefScreen = PrefScreen(
	key = "notifications_prefs",
	nodes = listOf(
		Category(
			title = R.string.notifications_header,
			ignore = true,
			children = listOf(
				SwitchPref(
					key = "notificationExpandallEnabled",
					title = R.string.expand_notifications_icons_title,
					default = "false",
					summaryOn = R.string.general_on,
					summaryOff = R.string.general_off,
				),
				SwitchPref(
					key = "DisableOngoingNotifDismiss",
					title = R.string.disbale_ongoing_notif_dismiss_title,
					default = "false",
					summaryOn = R.string.general_on,
					summaryOff = R.string.general_off,
				),
				SliderPref(
					key = "HeadupAutoDismissNotificationDecay",
					title = R.string.heads_up_notification_duration,
					default = "5000",
					min = 1000f,
					max = 10000f,
					step = 500f,
					valueCount = 1,
				),
				ListPref(
					key = "notificationDefaultExpansion",
					title = R.string.notif_default_expansion_title,
					default = "0",
					entries = R.array.notif_default_expansion_entries,
					entryValues = R.array.notif_default_expansion_values,
				),
			),
		),
		Category(
			title = R.string.sound_media_category,
			ignore = true,
			children = listOf(
				SliderPref(
					key = "volumeStps",
					title = R.string.volume_button_step_title,
					default = "10",
					min = 10f,
					max = 50f,
					continuous = true,
				),
				SwitchPref(
					key = "disableScreenshotSound",
					title = R.string.screenshot_sound_disable_title,
					default = "false",
					summaryOn = R.string.general_on,
					summaryOff = R.string.general_off,
				),
			),
		),
	),
)
