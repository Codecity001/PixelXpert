package sh.siava.pixelxpert.xposed.modpacks.launcher

import android.content.Context
import android.content.Intent
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.provider.MediaStore
import android.view.GestureDetector
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import io.github.libxposed.api.XposedModuleInterface
import sh.siava.pixelxpert.Constants
import sh.siava.pixelxpert.xposed.XPrefs.Xprefs
import sh.siava.pixelxpert.xposed.XposedModPack
import sh.siava.pixelxpert.xposed.annotations.LauncherModPack
import sh.siava.pixelxpert.xposed.utils.SystemUtils
import sh.siava.pixelxpert.xposed.utils.reflection.ReflectedClass
import sh.siava.pixelxpert.xposed.utils.reflection.Reflection.callMethod
import sh.siava.pixelxpert.xposed.utils.reflection.Reflection.callStaticMethod
import sh.siava.pixelxpert.xposed.utils.reflection.Reflection.getObjectField
import sh.siava.pixelxpert.xposed.utils.reflection.Reflection.getStaticObjectField

/**
 * Triggers a configured action when double-tapping empty Pixel Launcher workspace space.
 */
@LauncherModPack
class HomeDoubleTap(context: Context) : XposedModPack(context) {

	private companion object {
		const val NO_ACTION = -1
		const val ACTION_SCREENSHOT = 1
		const val ACTION_NOTIFICATION = 4
		const val ACTION_ONE_HANDED = 5
		const val ACTION_SLEEP = 7
		const val ACTION_QS = 9
		const val ACTION_TORCH = 10
		const val ACTION_CAMERA = 11
		const val ACTION_ASSISTANT = 12
		const val TAKE_SCREENSHOT_FULLSCREEN = 1
	}

	private var doubleTapAction = NO_ACTION
	private var normalState: Any? = null
	private var afvClass: Class<*>? = null
	private var activeListener: Any? = null
	private var activeView: View? = null

	private val detector by lazy {
		GestureDetector(
			mContext,
			object : GestureDetector.SimpleOnGestureListener() {
				override fun onDoubleTapEvent(e: MotionEvent): Boolean {
					if (e.actionMasked != MotionEvent.ACTION_UP) return false
					if (activeListener?.let(::isHomeIdle) != true) return false
					triggerHapticFeedback()
					runAction(doubleTapAction)
					return true
				}
			},
		)
	}

	override fun onPreferenceUpdated(vararg key: String?) {
		doubleTapAction = Xprefs.getString("homeDoubleTapAction", "-1")?.trim()?.toIntOrNull() ?: NO_ACTION
	}

	override fun onPackageLoaded(PRParam: XposedModuleInterface.PackageReadyParam) {
		normalState = ReflectedClass.ofIfPossible("com.android.launcher3.LauncherState").clazz
			?.let { runCatching { getStaticObjectField(it, "NORMAL") }.getOrNull() }
		afvClass = ReflectedClass.ofIfPossible("com.android.launcher3.AbstractFloatingView").clazz

		ReflectedClass.of("com.android.launcher3.touch.WorkspaceTouchListener")
			.after("onTouch")
			.id("pxn-home-double-tap")
			.run { param ->
				if (doubleTapAction == NO_ACTION) return@run
				val listener = param.thisObject ?: return@run
				val event = param.args.getOrNull(1) as? MotionEvent ?: return@run
				if (!isHomeIdle(listener)) return@run
				activeListener = listener
				activeView = param.args.getOrNull(0) as? View
				detector.onTouchEvent(event)
			}
	}

	private fun triggerHapticFeedback() {
		val performed = activeView?.let { view ->
			view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
		} == true
		if (!performed) {
			SystemUtils.vibrate(VibrationEffect.EFFECT_TICK, VibrationAttributes.USAGE_ACCESSIBILITY)
		}
	}

	private fun isHomeIdle(listener: Any): Boolean {
		val launcher = runCatching { getObjectField(listener, "mLauncher") }.getOrNull() ?: return false
		val workspace = runCatching { getObjectField(listener, "mWorkspace") }.getOrNull()
		if (workspace != null && runCatching { callMethod(workspace, "isHandlingTouch") as? Boolean }.getOrNull() == true) {
			return false
		}
		if (afvClass != null && runCatching { callStaticMethod(afvClass, "getTopOpenView", launcher) }.getOrNull() != null) {
			return false
		}
		val normal = normalState ?: return true
		val state = runCatching { getObjectField(getObjectField(launcher, "mStateManager"), "mState") }.getOrNull()
		return state?.let { it == normal }
			?: (runCatching { callMethod(launcher, "isInState", normal) as? Boolean }.getOrNull() != false)
	}

	private fun sysUiProxy(): Any? = runCatching {
		val cls = ReflectedClass.of("com.android.quickstep.SystemUiProxy").clazz ?: return null
		callMethod(getStaticObjectField(cls, "INSTANCE"), "get", mContext)
	}.getOrNull()

	private fun runAction(action: Int) {
		when (action) {
			ACTION_SLEEP -> mContext.sendBroadcast(Intent(Constants.ACTION_SLEEP))

			ACTION_TORCH -> mContext.sendBroadcast(Intent(Constants.ACTION_TORCH))

			ACTION_NOTIFICATION -> runCatching { callMethod(sysUiProxy(), "toggleNotificationPanel") }

			ACTION_QS -> runCatching { callMethod(mContext.getSystemService("statusbar"), "expandSettingsPanel") }

			ACTION_ONE_HANDED -> runCatching { callMethod(sysUiProxy(), "startOneHandedMode") }

			ACTION_CAMERA -> startNewTask(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))

			ACTION_ASSISTANT -> startNewTask(Intent(Intent.ACTION_VOICE_COMMAND))

			ACTION_SCREENSHOT -> runCatching {
				val builder = ReflectedClass.of("com.android.internal.util.ScreenshotRequest\$Builder").clazz!!
					.getConstructor(Int::class.javaPrimitiveType, Int::class.javaPrimitiveType)
					.newInstance(TAKE_SCREENSHOT_FULLSCREEN, 1)
				callMethod(sysUiProxy(), "takeScreenshot", callMethod(builder, "build"))
			}
		}
	}

	private fun startNewTask(intent: Intent) {
		runCatching { mContext.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
	}
}
