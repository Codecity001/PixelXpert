package sh.siava.pixelxpert.xposed.modpacks.systemui

import android.app.KeyguardManager
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.hardware.input.InputManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.InputDevice
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager.LayoutParams
import android.view.accessibility.AccessibilityEvent
import android.widget.ImageView
import io.github.libxposed.api.XposedModuleInterface
import sh.siava.pixelxpert.R
import sh.siava.pixelxpert.xposed.XPLauncher
import sh.siava.pixelxpert.xposed.XPrefs.Xprefs
import sh.siava.pixelxpert.xposed.XposedModPack
import sh.siava.pixelxpert.xposed.annotations.SystemUIModPack
import sh.siava.pixelxpert.xposed.utils.SystemUtils
import sh.siava.pixelxpert.xposed.utils.reflection.ReflectedClass
import sh.siava.pixelxpert.xposed.utils.reflection.Reflection.callMethod
import sh.siava.pixelxpert.xposed.utils.toolkit.ResourceTools

/**
 * Cursor control keys in the gesture navigation bar while the keyboard is open.
 *
 * Positions two lightweight overlay buttons above the IME row in gestural mode,
 * injecting DPAD left/right key events on tap and repeat.
 */
@SystemUIModPack
class CursorControlKeys(context: Context) : XposedModPack(context) {

	private companion object {
		const val PREF_KEY = "CursorControlKeys"
		const val TYPE_NAVIGATION_BAR_PANEL = 2024
		const val GESTURAL_NAVIGATION_MODE = 2
		const val SHOW_DEBOUNCE_MS = 80L
	}

	private val handler = Handler(Looper.getMainLooper())
	private val inputManager by lazy { mContext.getSystemService(InputManager::class.java) }
	private val keyguardManager by lazy { mContext.getSystemService(KeyguardManager::class.java) }

	@Volatile
	private var enabled = false

	@Volatile
	private var imeVisible = false

	@Volatile
	private var keyguardShowing = false

	private var keyViews: List<Pair<ImageView, Int>> = emptyList()
	private val updateRunnable = Runnable { update() }
	private val showRunnable = Runnable { showKeys() }

	override fun onPreferenceUpdated(vararg key: String?) {
		enabled = Xprefs.getBoolean(PREF_KEY, false)
		handler.post {
			hideKeys()
			keyViews = emptyList()
			update()
		}
	}

	override fun onPackageLoaded(PRParam: XposedModuleInterface.PackageReadyParam) {
		ReflectedClass.of("com.android.systemui.statusbar.CommandQueue")
			.before("setImeWindowStatus")
			.id("pxn-cursor-ime-status")
			.run { param ->
				if (param.args.getOrNull(0) != 0) return@run
				imeVisible = ((param.args.getOrNull(1) as? Int) ?: return@run) and 2 != 0
				postUpdate()
			}

		ReflectedClass.ofIfPossible("com.android.systemui.statusbar.policy.KeyguardStateControllerImpl")
			.after("notifyKeyguardState")
			.id("pxn-cursor-keyguard-state")
			.run { param ->
				keyguardShowing = (param.args.getOrNull(0) as? Boolean) == true
				postUpdate()
			}
	}

	private fun postUpdate() {
		handler.removeCallbacks(updateRunnable)
		handler.post(updateRunnable)
	}

	private fun shouldShow(): Boolean =
		enabled && imeVisible && !keyguardShowing && keyguardManager?.isKeyguardLocked != true &&
			runCatching { Settings.Secure.getInt(mContext.contentResolver, "navigation_mode", 0) == GESTURAL_NAVIGATION_MODE }
				.getOrDefault(false)

	private fun update() {
		if (Looper.myLooper() != Looper.getMainLooper()) return postUpdate()
		if (!shouldShow()) return hideKeys()
		val allAttached = keyViews.size == 2 && keyViews.all { (view, _) -> view.parent != null }
		if (!allAttached && !handler.hasCallbacks(showRunnable)) handler.postDelayed(showRunnable, SHOW_DEBOUNCE_MS)
	}

	private fun showKeys() {
		if (!shouldShow()) return
		val wm = SystemUtils.WindowManager() ?: return
		if (keyViews.size == 2 && keyViews.all { (view, _) -> view.parent != null }) return
		if (keyViews.any { (view, _) -> view.parent != null }) hideKeys()

		val views = keyViews.ifEmpty {
			listOf(
				createKey(KeyEvent.KEYCODE_DPAD_LEFT, "ic_chevron_start") to Gravity.START,
				createKey(KeyEvent.KEYCODE_DPAD_RIGHT, "ic_chevron_end") to Gravity.END,
			).also { keyViews = it }
		}
		val tint = ColorStateList.valueOf(getPillColor())
		runCatching {
			views.forEach { (view, gravity) ->
				view.imageTintList = tint
				wm.addView(view, layoutParams(gravity))
			}
		}.onFailure { hideKeys() }
	}

	private fun hideKeys() {
		handler.removeCallbacks(showRunnable)
		val wm = SystemUtils.WindowManager() ?: return
		keyViews.forEach { (view, _) ->
			view.isPressed = false
			// mParent is assigned synchronously in addView(); isAttachedToWindow waits for performTraversals().
			if (view.parent != null || view.isAttachedToWindow) runCatching { wm.removeViewImmediate(view) }
		}
	}

	private fun createKey(keyCode: Int, iconName: String): ImageView {
		val iconRes = mContext.resources.getIdentifier(iconName, "drawable", "android")
			.takeIf { it != 0 } ?: SystemUtils.resourceIdOf("${iconName}_rounded", "drawable")

		return object : ImageView(mContext) {
			override fun onConfigurationChanged(newConfig: Configuration) {
				super.onConfigurationChanged(newConfig)
				imageTintList = ColorStateList.valueOf(getPillColor())
			}
		}.apply {
			if (iconRes != 0) setImageResource(iconRes)
			scaleType = ImageView.ScaleType.CENTER
			imageTintList = ColorStateList.valueOf(getPillColor())
			val bg = TypedValue()
			if (mContext.theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, bg, true)) {
				setBackgroundResource(bg.resourceId)
			}
			contentDescription = XPLauncher.moduleResources?.getString(
				if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT) R.string.cursor_left_desc else R.string.cursor_right_desc,
			)
			bindTouchRepeat(this, keyCode)
		}
	}

	private fun getPillColor(): Int {
		val isDark =
			(mContext.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
		if (Xprefs.getBoolean("navPillColorAccent", false)) {
			return mContext.getColor(
				if (isDark) android.R.color.system_accent1_200 else android.R.color.system_accent1_600,
			)
		}
		val colorName = if (isDark) "navigation_bar_home_handle_light_color" else "navigation_bar_home_handle_dark_color"
		val fallback = if (isDark) Color.WHITE else 0x99000000.toInt()
		return SystemUtils.resourceIdOf(colorName, "color").takeIf { it != 0 }?.let(mContext::getColor) ?: fallback
	}

	private fun bindTouchRepeat(view: View, keyCode: Int) {
		val repeat = object : Runnable {
			override fun run() {
				if (!view.isPressed || view.parent == null) return
				send(keyCode, KeyEvent.ACTION_UP)
				send(keyCode, KeyEvent.ACTION_DOWN)
				handler.postDelayed(this, 60L)
			}
		}
		view.setOnTouchListener { v, event ->
			when (event.actionMasked) {
				MotionEvent.ACTION_DOWN -> {
					v.isPressed = true
					v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
					send(keyCode, KeyEvent.ACTION_DOWN)
					handler.removeCallbacks(repeat)
					handler.postDelayed(repeat, 400L)
				}

				MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
					v.isPressed = false
					handler.removeCallbacks(repeat)
					send(keyCode, KeyEvent.ACTION_UP)
					if (event.actionMasked == MotionEvent.ACTION_UP) {
						v.sendAccessibilityEvent(AccessibilityEvent.TYPE_VIEW_CLICKED)
					}
				}
			}
			true
		}
	}

	private fun send(keyCode: Int, action: Int) {
		val now = SystemClock.uptimeMillis()
		val event = KeyEvent(
			now, now, action, keyCode, 0, 0, KeyCharacterMap.VIRTUAL_KEYBOARD, 0,
			KeyEvent.FLAG_FROM_SYSTEM or KeyEvent.FLAG_SOFT_KEYBOARD, InputDevice.SOURCE_KEYBOARD,
		)
		runCatching { callMethod(inputManager, "injectInputEvent", event, 0) }
	}

	private fun layoutParams(gravity: Int): LayoutParams {
		val keyWidth = frameworkDimen("input_method_navigation_key_width", 70)
		val rowHeight = frameworkDimen("input_method_navigation_bar_height", 48)
		val flags = LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_NOT_TOUCH_MODAL or
			LayoutParams.FLAG_LAYOUT_IN_SCREEN or LayoutParams.FLAG_LAYOUT_NO_LIMITS

		return LayoutParams(keyWidth, rowHeight, TYPE_NAVIGATION_BAR_PANEL, flags, PixelFormat.TRANSLUCENT).apply {
			this.gravity = Gravity.BOTTOM or gravity
			x = keyWidth
			title = if (gravity == Gravity.START) "PixelXpert cursor left" else "PixelXpert cursor right"
			setFitInsetsTypes(0)
			layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
		}
	}

	private fun frameworkDimen(name: String, fallbackDp: Int): Int =
		mContext.resources.getIdentifier(name, "dimen", "android")
			.takeIf { it != 0 }?.let { runCatching { mContext.resources.getDimensionPixelSize(it) }.getOrNull() }
			?: ResourceTools.dpToPx(mContext, fallbackDp)

	override fun onSaveHotReloadState(outState: MutableMap<String, Any?>) {
		outState["imeVisible"] = imeVisible
	}

	override fun onRestoreHotReloadState(savedState: Map<String, Any?>) {
		imeVisible = savedState["imeVisible"] as? Boolean ?: false
		update()
	}

	override fun onUnloaded() {
		handler.post {
			handler.removeCallbacksAndMessages(null)
			hideKeys()
		}
	}
}
