package sh.siava.pixelxpert.ui.screens

import sh.siava.pixelxpert.R
import sh.siava.pixelxpert.ui.prefs.PrefScreen
import sh.siava.pixelxpert.ui.prefs.node.*

val packagemanger_prefs: PrefScreen = PrefScreen(
	key = "packagemanger_prefs",
	nodes = listOf(
		Illustration(key = "package_manager_illustration", lottieRawRes = R.raw.package_manager, ignore = true),
		SwitchPref(
			key = "PM_AllowMismatchedSignature",
			title = R.string.pm_bypass_signature_title,
			summary = R.string.pm_bypass_signature_summary,
			default = "false",
			summaryOn = R.string.auto_off_five_minutes,
			summaryOff = R.string.general_off,
		),
		SwitchPref(
			key = "PM_AllowDowngrade",
			title = R.string.pm_allow_downgrade_title,
			summary = R.string.pm_allow_downgrade_summary,
			default = "false",
			summaryOn = R.string.auto_off_five_minutes,
			summaryOff = R.string.general_off,
		),
		SwitchPref(
			key = "PM_BypassDeveloperVerification",
			title = R.string.pm_bypass_dev_verification_title,
			summary = R.string.pm_bypass_dev_verification_summary,
			default = "false",
			summaryOn = R.string.auto_off_five_minutes,
			summaryOff = R.string.general_off,
		),
		SwitchPref(
			key = "PM_BypassInCallInstallBlock",
			title = R.string.pm_bypass_incall_install_title,
			summary = R.string.pm_bypass_incall_install_summary,
			default = "false",
			summaryOn = R.string.auto_off_five_minutes,
			summaryOff = R.string.general_off,
		),
		SwitchPref(
			key = "PM_BypassPlayProtectScan",
			title = R.string.pm_bypass_play_protect_scan_title,
			summary = R.string.pm_bypass_play_protect_scan_summary,
			default = "false",
			summaryOn = R.string.auto_off_five_minutes,
			summaryOff = R.string.general_off,
		),
	),
)
