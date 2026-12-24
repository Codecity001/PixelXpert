package sh.siava.pixelxpert.xposed.modpacks.settings

import android.content.Context
import androidx.core.content.res.ResourcesCompat
import io.github.libxposed.api.XposedModuleInterface
import sh.siava.pixelxpert.BuildConfig
import sh.siava.pixelxpert.R
import sh.siava.pixelxpert.xposed.XPLauncher
import sh.siava.pixelxpert.xposed.XPrefs.Xprefs
import sh.siava.pixelxpert.xposed.XposedModPack
import sh.siava.pixelxpert.xposed.annotations.SettingsModPack
import sh.siava.pixelxpert.xposed.utils.reflection.ReflectedClass
import sh.siava.pixelxpert.xposed.utils.reflection.Reflection.callMethod
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Method
import java.lang.reflect.Proxy

/**
 * Adds the module's entry to the Settings homepage: a preference that opens
 * the module app when tapped, either in its own category on the new-style
 * homepage or straight onto the top-level screen on the old one, with the
 * alternate launcher icon when A16's expressive theme is active.
 *
 * `PXInSettings` stays a static switch (the injected preference reads it from
 * the hook, and the original kept one copy for the whole process), while the
 * "new vs old homepage" and "expressive theme" discoveries are per-instance
 * exactly as before.
 */
@Suppress("RedundantThrows")
@SettingsModPack
class PXSettingsLauncher(context: Context) : XposedModPack(context) {

	private companion object {
		@JvmStatic
		private var PXInSettings = true
	}

	private var mExpressiveTheme = false

	override fun onPreferenceUpdated(vararg key: String?) {
		PXInSettings = Xprefs.getBoolean("PXInSettings", true)
	}

	override fun onPackageLoaded(PRParam: XposedModuleInterface.PackageReadyParam) {
		val HomepagePreferenceClass = ReflectedClass.of("com.android.settings.widget.HomepagePreference")
		val TopLevelSettingsClass = ReflectedClass.of("com.android.settings.homepage.TopLevelSettings")
		val OnPreferenceClickListenerInterface = ReflectedClass.of(
			"androidx.preference.Preference\$OnPreferenceClickListener",
		)

		val UntitledCategoryClass = ReflectedClass.ofIfPossible(
			"com.android.settingslib.widget.UntitledPreferenceCategory",
		)

		try { // A16 expressive theme needs a different icon of PX
			val SettingsThemeHelperClass = ReflectedClass.of("com.android.settingslib.widget.SettingsThemeHelper")
			mExpressiveTheme = SettingsThemeHelperClass.callStaticMethod("isExpressiveTheme", mContext) as Boolean
		} catch (ignored: Throwable) {
		}

		TopLevelSettingsClass
			.before("onCreateAdapter")
			.run { param ->
				if (!PXInSettings) return@run

				val pxPreference = HomepagePreferenceClass.clazz!!
					.getConstructor(Context::class.java)
					.newInstance(mContext)

				callMethod(
					pxPreference,
					"setIcon",
					ResourcesCompat.getDrawable(
						XPLauncher.moduleResources!!,
						if (mExpressiveTheme) {
							R.mipmap.ic_launcher
						} else {
							R.drawable.ic_notification_foreground
						},
						mContext.theme,
					),
				)
				callMethod(pxPreference, "setTitle", XPLauncher.moduleResources!!.getString(R.string.app_name))
				callMethod(pxPreference, "setSummary", XPLauncher.moduleResources!!.getString(R.string.xposed_desc))

				val onClickListener = Proxy.newProxyInstance(
					OnPreferenceClickListenerInterface.clazz!!.classLoader,
					arrayOf(OnPreferenceClickListenerInterface.clazz),
					PXClickListener(),
				)
				callMethod(pxPreference, "setOnPreferenceClickListener", onClickListener)

				val categoryClass = UntitledCategoryClass.clazz
				if (categoryClass != null) {
					val category = categoryClass.getConstructor(Context::class.java).newInstance(mContext)
					callMethod(category, "setOrder", 9999)
					// Attach the category to PreferenceScreen first so PreferenceGroup.addPreference
					// propagates PreferenceManager before adding pxPreference into it.
					callMethod(param.args[0], "addPreference", category)
					callMethod(category, "addPreference", pxPreference)
				} else {
					callMethod(pxPreference, "setOrder", 9999)
					callMethod(param.args[0], "addPreference", pxPreference)
				}
			}
	}

	inner class PXClickListener : InvocationHandler {
		/**
		 * @noinspection SuspiciousInvocationHandlerImplementation
		 */
		override fun invoke(proxy: Any?, method: Method?, args: Array<out Any>?): Any? {
			val intent = mContext.packageManager.getLaunchIntentForPackage(BuildConfig.APPLICATION_ID)
			mContext.startActivity(intent)

			return true
		}
	}
}
