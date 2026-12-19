package sh.siava.pixelxpert.xposed.modpacks.systemui

import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.Context
import android.os.Bundle
import io.github.libxposed.api.XposedModuleInterface
import sh.siava.pixelxpert.xposed.XPrefs.Xprefs
import sh.siava.pixelxpert.xposed.XposedModPack
import sh.siava.pixelxpert.xposed.annotations.SystemUIModPack
import sh.siava.pixelxpert.xposed.utils.reflection.ReflectedClass
import sh.siava.pixelxpert.xposed.utils.reflection.Reflection.getObjectField
import sh.siava.pixelxpert.xposed.utils.reflection.Reflection.setObjectField
import sh.siava.pixelxpert.xposed.utils.toolkit.Logger
import java.util.regex.Pattern

/**
 * Tweaks two SystemUI feature-flag consumers that the module cannot change at
 * the flag level: the clipboard overlay's smart-action controller is told the
 * remote-action flag is on (and `PendingIntent#send` for `.clipboardoverlay.`
 * callers opts in to background activity launches so smart actions aren't
 * blocked), and the mobile mappings config is told whether to show "4G" for
 * LTE depending on the selected LTE/4G icon style.
 */
@SystemUIModPack
class FeatureFlagsMods(context: Context) : XposedModPack(context) {

	companion object {
		// 	public static final String CLIPBOARD_OVERLAY_SHOW_ACTIONS = "clipboard_overlay_show_actions";
		// 	public static final String NAMESPACE_SYSTEMUI = "systemui";

		private const val SIGNAL_DEFAULT = 0

		//noinspection unused
		private const val SIGNAL_FORCE_LTE = 1
		private const val SIGNAL_FORCE_4G = 2

		@JvmField
		var SBLTEIcon = SIGNAL_DEFAULT

		private var EnableClipboardSmartActions = false
	}

	@Suppress("SENSELESS_COMPARISON")
	override fun onPreferenceUpdated(vararg key: String?) {
		SBLTEIcon = Integer.parseInt(
			Xprefs.getString(
				"LTE4GIconMod",
				SIGNAL_DEFAULT.toString(),
			) ?: SIGNAL_DEFAULT.toString(),
		)

		EnableClipboardSmartActions = Xprefs.getBoolean("EnableClipboardSmartActions", false)
	}

	override fun onPackageLoaded(PRParam: XposedModuleInterface.PackageReadyParam) {
		val ClipboardOverlayControllerClass = ReflectedClass.of(
			"com.android.systemui.clipboardoverlay.ClipboardOverlayController",
		)

		ClipboardOverlayControllerClass
			.before(Pattern.compile("setExpandedView.*"))
			.run { param ->
				if (EnableClipboardSmartActions) {
					setObjectField(
						getObjectField(param.thisObject, "mClipboardModel"),
						"isRemote",
						true,
					)
				}
			}

		ReflectedClass.of(PendingIntent::class.java)
			.before("send")
			.run { param ->
				if (param.args.lastOrNull() is Bundle) return@run
				val isZeroArg = param.args.isEmpty()
				val isSevenArgNullOptions = param.args.size == 7 && param.args[6] == null
				if (!isZeroArg && !isSevenArgNullOptions) return@run
				if (Thread.currentThread().stackTrace.none { it.className.contains(".clipboardoverlay.") }) return@run

				val options = ActivityOptions.makeBasic()
					.setPendingIntentBackgroundActivityStartMode(
						ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOW_ALWAYS,
					)
					.toBundle()

				if (isSevenArgNullOptions) {
					param.args[6] = options
				} else {
					try {
						(param.thisObject as PendingIntent).send(options)
					} catch (e: PendingIntent.CanceledException) {
						Logger.log("FeatureFlagsMods: Failed to send clipboard smart action: ${e.message}")
					}
					param.setResult(null)
				}
			}

		ReflectedClass.of("com.android.settingslib.mobile.MobileMappings\$Config")
			.after("readConfig")
			.run { param ->
				if (SBLTEIcon == SIGNAL_DEFAULT) return@run

				setObjectField(
					param.getResult<Any?>(),
					"show4gForLte",
					SBLTEIcon == SIGNAL_FORCE_4G,
				)
			}
	}
}
