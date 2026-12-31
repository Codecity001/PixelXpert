package sh.siava.pixelxpert.xposed.modpacks.android

import android.content.Context
import android.content.Intent
import android.os.Binder
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import io.github.libxposed.api.XposedInterface.HookHandle
import io.github.libxposed.api.XposedModuleInterface
import sh.siava.pixelxpert.BuildConfig
import sh.siava.pixelxpert.Constants
import sh.siava.pixelxpert.xposed.XPrefs.Xprefs
import sh.siava.pixelxpert.xposed.XposedModPack
import sh.siava.pixelxpert.xposed.XposedRuntime
import sh.siava.pixelxpert.xposed.annotations.FrameworkModPack
import sh.siava.pixelxpert.xposed.utils.reflection.ReflectedClass
import sh.siava.pixelxpert.xposed.utils.reflection.Reflection.callMethod
import sh.siava.pixelxpert.xposed.utils.reflection.Reflection.getObjectField

/**
 * Patches the package manager's signature and downgrade checks behind two
 * preferences, `PM_AllowMismatchedSignature` and `PM_AllowDowngrade`, so
 * mismatched-signature updates and version downgrades can slip through for
 * testing. The hooks sit on the four framework call sites that decide those
 * questions - `PackageManagerServiceUtils.checkDowngrade` / `verifySignatures`,
 * `SigningDetails.checkCapability` and `InstallPackageHelper.doesSignatureMatchForPermissions`
 * - and are gated entirely on the two cached flags rather than re-reading the
 * preferences per call.
 *
 * Also provides three configurable bypasses (each supporting Off, 5-minute
 * auto-off, or Persistent mode):
 * - `PM_BypassDeveloperVerification`: skips Android Developer Verification
 *   (`PackageInstallerSession#shouldUseVerificationService`) with ART caller
 *   deoptimization (`startDeveloperVerificationSession`).
 * - `PM_BypassInCallInstallBlock`: skips Android 16+ in-call sideloading and
 *   accessibility blocks (`EnhancedConfirmationService$CallTracker#isUntrustedCallOngoing`
 *   & `EnhancedConfirmationService$Stub#getGlobalProtectionReason` via the
 *   Permission APEX classloader).
 * - `PM_BypassPlayProtectScan`: skips Play Protect pre-install scanning
 *   (`VerifyingSession#isVerificationEnabled`) with ART caller deoptimization.
 *
 * Because leaving signature/downgrade bypasses armed is a security hole, the
 * preference handler schedules a one-shot timer that writes both keys back to
 * `false` five minutes after they were switched on; an empty key list (the
 * "load everything" pass) resets them immediately instead. Timed (`"1"`) modes
 * on the three newer bypasses follow the same per-key 5-minute reset while
 * persistent (`"2"`) modes survive both timers and reboots. The same pack also
 * keeps the module's own broadcasts out of
 * `ActivityManagerService.checkBroadcastFromSystem` by recognising the
 * `BuildConfig.APPLICATION_ID + ".ACTION"` prefix, and hands the launcher the
 * `FORCE_STOP_PACKAGES` permission it needs to manage apps.
 */
@FrameworkModPack
class PackageManager(context: Context) : XposedModPack(context) {

	companion object {
		private const val AUTO_DISABLE_MINUTES = 5
		private const val ALLOW_SIGNATURE_PREF = "PM_AllowMismatchedSignature"
		private const val ALLOW_DOWNGRADE_PREF = "PM_AllowDowngrade"

		private const val BYPASS_DEV_VERIFICATION_PREF = "PM_BypassDeveloperVerification"
		private const val BYPASS_INCALL_INSTALL_BLOCK_PREF = "PM_BypassInCallInstallBlock"
		private const val BYPASS_PLAY_PROTECT_SCAN_PREF = "PM_BypassPlayProtectScan"

		private const val PERSISTENT_SUFFIX = "_Persistent"
		private const val ECM_SERVICE_NAME = "ecm_enhanced_confirmation"

		const val PERMISSION = 4
		private const val PERMISSION_GRANTED = 0

		@Volatile
		private var PM_AllowMismatchedSignature = false

		@Volatile
		private var PM_AllowDowngrade = false

		@Volatile
		private var PM_BypassDeveloperVerification = false

		@Volatile
		private var PM_BypassInCallInstallBlock = false

		@Volatile
		private var PM_BypassPlayProtectScan = false

		private val mainHandler = Handler(Looper.getMainLooper())
	}

	@Volatile
	private var ecmHooksInstalled = false

	override fun onPreferenceUpdated(vararg key: String?) {
		PM_AllowMismatchedSignature = updateTimedOrPersistentPref(ALLOW_SIGNATURE_PREF, key)
		PM_AllowDowngrade = updateTimedOrPersistentPref(ALLOW_DOWNGRADE_PREF, key)
		PM_BypassDeveloperVerification = updateTimedOrPersistentPref(BYPASS_DEV_VERIFICATION_PREF, key)
		PM_BypassInCallInstallBlock = updateTimedOrPersistentPref(BYPASS_INCALL_INSTALL_BLOCK_PREF, key)
		PM_BypassPlayProtectScan = updateTimedOrPersistentPref(BYPASS_PLAY_PROTECT_SCAN_PREF, key)
	}

	private fun readBoolSafe(prefKey: String): Boolean = try {
		Xprefs.getBoolean(prefKey, false)
	} catch (_: ClassCastException) {
		false
	}

	private fun updateTimedOrPersistentPref(prefKey: String, updatedKeys: Array<out String?>): Boolean {
		val persistentKey = prefKey + PERSISTENT_SUFFIX
		val enabled = readBoolSafe(prefKey)
		val persistent = readBoolSafe(persistentKey)

		if (updatedKeys.isEmpty()) {
			// Boot / initial load: clear 5-minute timed modes, keep persistent modes intact.
			if (enabled && !persistent) {
				mainHandler.removeCallbacksAndMessages(prefKey)
				Xprefs.edit().putBoolean(prefKey, false).apply()
				return false
			}
			return enabled
		}

		if (updatedKeys[0] == prefKey || updatedKeys[0] == persistentKey) {
			mainHandler.removeCallbacksAndMessages(prefKey)
			if (enabled && !persistent) {
				mainHandler.postAtTime(
					{
						if (readBoolSafe(prefKey) && !readBoolSafe(persistentKey)) {
							Xprefs.edit().putBoolean(prefKey, false).apply()
						}
					},
					prefKey,
					SystemClock.uptimeMillis() + AUTO_DISABLE_MINUTES * 60000L,
				)
			}
		}

		return enabled
	}

	override fun onPackageLoaded(PRParam: XposedModuleInterface.PackageReadyParam) {
		try {
			val InstallPackageHelperClass = ReflectedClass.of("com.android.server.pm.InstallPackageHelper")
			val PackageManagerServiceUtilsClass = ReflectedClass.of("com.android.server.pm.PackageManagerServiceUtils")
			val SigningDetailsClass = ReflectedClass.of("android.content.pm.SigningDetails")

			try {
				val ActivityManagerServiceClass = ReflectedClass.of("com.android.server.am.ActivityManagerService")

				ActivityManagerServiceClass
					.before("checkBroadcastFromSystem")
					.run { param ->
						val action = (param.args[0] as Intent).action

						//noinspection DataFlowIssue
						if (action!!.startsWith(BuildConfig.APPLICATION_ID + ".ACTION")) {
							param.setResult(null)
						}
					}

				ActivityManagerServiceClass
					.before("checkCallingPermission")
					.run { param ->
						try {
							if ("android.permission.FORCE_STOP_PACKAGES".equals(param.args[0])) {
								if (Constants.LAUNCHER_PACKAGE.equals(
										callMethod(
											getObjectField(param.thisObject, "mInternal"),
											"getPackageNameByPid",
											Binder.getCallingPid(),
										),
									)
								) {
									param.setResult(PERMISSION_GRANTED)
								}
							}
						} catch (ignored: Throwable) {
						}
					}
			} catch (ignored: Throwable) {
			}

			PackageManagerServiceUtilsClass
				.before("checkDowngrade")
				.run { param ->
					if (PM_AllowDowngrade) {
						param.setResult(null)
					}
				}

			SigningDetailsClass
				.before("checkCapability")
				.run { param ->
					if (PM_AllowMismatchedSignature && !param.args[1]!!.equals(PERMISSION)) {
						param.setResult(true)
					}
				}

			PackageManagerServiceUtilsClass
				.before("verifySignatures")
				.run { param ->
					try {
						if (PM_AllowMismatchedSignature &&
							callMethod(
								callMethod(param.args[0], "getSigningDetails"),
								"getSignatures",
							) != null
						) {
							param.setResult(true)
						}
					} catch (ignored: Throwable) {
					}
				}

			InstallPackageHelperClass
				.before("doesSignatureMatchForPermissions")
				.run { param ->
					try {
						if (PM_AllowMismatchedSignature &&
							callMethod(param.args[1], "getPackageName") == param.args[0] &&
							(callMethod(param.args[1], "getBaseApkPath") as String).startsWith("/data")
						) {
							param.setResult(true)
						}
					} catch (ignored: Throwable) {
					}
				}
		} catch (ignored: Throwable) {
		}

		hookDeveloperVerification()
		hookInCallInstallBlock()
		hookPlayProtectScan()
	}

	private fun hookDeveloperVerification() {
		try {
			val sessionClass = ReflectedClass.ofIfPossible("com.android.server.pm.PackageInstallerSession").clazz
				?: return

			val shouldUseMethod = sessionClass.declaredMethods.firstOrNull { method ->
				method.name == "shouldUseVerificationService" &&
					method.parameterCount == 0 &&
					method.returnType == Boolean::class.javaPrimitiveType
			} ?: return

			sessionClass.declaredMethods
				.filter { it.name == "startDeveloperVerificationSession" }
				.forEach { XposedRuntime.deoptimize(it) }

			ReflectedClass.of(sessionClass)
				.before(shouldUseMethod)
				.run { param ->
					if (PM_BypassDeveloperVerification) {
						param.setResult(false)
					}
				}
		} catch (ignored: Throwable) {
		}
	}

	private fun hookInCallInstallBlock() {
		try {
			val serviceManagerClass = ReflectedClass.ofIfPossible("android.os.ServiceManager")
			val existingBinder = try {
				serviceManagerClass.callStaticMethod("getService", ECM_SERVICE_NAME)
			} catch (_: Throwable) {
				null
			}

			if (existingBinder != null) {
				installEcmHooks(existingBinder)
				return
			}

			var addServiceHandles: Set<HookHandle> = emptySet()
			addServiceHandles = serviceManagerClass
				.before("addService")
				.run { param ->
					if (!ecmHooksInstalled &&
						param.args.size >= 2 &&
						ECM_SERVICE_NAME == param.args[0] &&
						param.args[1] != null
					) {
						installEcmHooks(param.args[1]!!)
						addServiceHandles.forEach { runCatching(it::unhook) }
					}
				}
		} catch (ignored: Throwable) {
		}
	}

	private fun installEcmHooks(ecmStub: Any) {
		if (ecmHooksInstalled) return
		val stubClass = ecmStub.javaClass
		if (stubClass.name == "android.os.BinderProxy") return
		val ecmClassLoader = stubClass.classLoader ?: return

		synchronized(this) {
			if (ecmHooksInstalled) return
			ecmHooksInstalled = true
		}

		try {
			val callTracker = ReflectedClass.ofIfPossible(
				"com.android.ecm.EnhancedConfirmationService\$CallTracker",
				ecmClassLoader,
			)
			callTracker
				.before("isUntrustedCallOngoing")
				.run { param ->
					if (PM_BypassInCallInstallBlock) {
						param.setResult(false)
					}
				}

			stubClass.declaredMethods
				.filter { it.name == "getRestrictionReason" || it.name == "getGlobalProtectionReason" }
				.forEach { XposedRuntime.deoptimize(it) }

			ReflectedClass.of(stubClass)
				.before("getGlobalProtectionReason")
				.run { param ->
					if (PM_BypassInCallInstallBlock) {
						param.setResult(null)
					}
				}
		} catch (ignored: Throwable) {
		}
	}

	private fun hookPlayProtectScan() {
		try {
			val verifyingSession = ReflectedClass.ofIfPossible("com.android.server.pm.VerifyingSession")
			val clazz = verifyingSession.clazz ?: return

			clazz.declaredMethods
				.filter { it.name == "sendPackageVerificationRequest" }
				.forEach { XposedRuntime.deoptimize(it) }

			verifyingSession
				.before("isVerificationEnabled")
				.run { param ->
					if (PM_BypassPlayProtectScan) {
						param.setResult(false)
					}
				}
		} catch (ignored: Throwable) {
		}
	}
}
