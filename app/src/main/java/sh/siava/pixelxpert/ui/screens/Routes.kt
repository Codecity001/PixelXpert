package sh.siava.pixelxpert.ui.screens

import sh.siava.pixelxpert.R

/**
 * Generated-screen navigation tables. Hand-built UI routes (`update`,
 * `Search`, bottom tabs) live in `ui/nav/PxnNav.kt`.
 */
val routeToScreenKey: Map<String, String> = mapOf(
	"dialer" to "dialer_prefs",
	"display" to "display_prefs",
	"gesture_nav" to "gesture_nav_prefs",
	"gestures" to "gestures_prefs",
	"hot_spot" to "hotspot_prefs",
	"lock_screen" to "lock_screen_prefs",
	"misc" to "misc_prefs",
	"nav" to "nav_prefs",
	"network" to "sbqs_network_prefs",
	"network_stat" to "lsqs_custom_text",
	"notifications" to "notifications_prefs",
	"package_manager" to "packagemanger_prefs",
	"power" to "power_prefs",
	"qstile_qty" to "qs_tile_qty_prefs",
	"quick_settings" to "quicksettings_prefs",
	"sbb" to "statusbar_batterybar_prefs",
	"sbc" to "statusbar_clock_prefs",
	"statusbar" to "statusbar_settings",
	"taskbar_nav" to "taskbar_prefs",
	"three_button_nav" to "three_button_prefs",
)

val searchScreenTitles: Map<String, Int> = mapOf(
	"dialer_prefs" to R.string.dialer_header,
	"display_prefs" to R.string.display_header_title,
	"gesture_nav_prefs" to R.string.gesturenav_header,
	"gestures_prefs" to R.string.gestures_header_title,
	"hotspot_prefs" to R.string.hotspot_header,
	"lock_screen_prefs" to R.string.lockscreen_header_title,
	"lsqs_custom_text" to R.string.netstat_header,
	"misc_prefs" to R.string.misc_header,
	"nav_prefs" to R.string.nav_header,
	"notifications_prefs" to R.string.notifications_header_title,
	"own_prefs_header" to R.string.own_prefs_header,
	"packagemanger_prefs" to R.string.pm_header,
	"power_prefs" to R.string.power_header_title,
	"qs_tile_qty_prefs" to R.string.qs_tile_qty_title,
	"quicksettings_prefs" to R.string.qs_panel_category_title,
	"sbqs_network_prefs" to R.string.ntsb_category_title,
	"statusbar_batterybar_prefs" to R.string.sbbb_header,
	"statusbar_clock_prefs" to R.string.sbc_header,
	"statusbar_settings" to R.string.statusbar_header,
	"taskbar_prefs" to R.string.taskbar_header_title,
	"three_button_prefs" to R.string.threebutton_header_title,
)
