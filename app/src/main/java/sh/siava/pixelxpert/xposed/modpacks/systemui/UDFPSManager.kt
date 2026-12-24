package sh.siava.pixelxpert.xposed.modpacks.systemui

import android.content.Context
import android.os.Looper
import android.view.View
import android.widget.ImageView
import io.github.libxposed.api.XposedModuleInterface
import sh.siava.pixelxpert.xposed.XPrefs.Xprefs
import sh.siava.pixelxpert.xposed.XposedModPack
import sh.siava.pixelxpert.xposed.annotations.SystemUIModPack
import sh.siava.pixelxpert.xposed.utils.reflection.ReflectedClass
import sh.siava.pixelxpert.xposed.utils.reflection.Reflection.getObjectField
import sh.siava.pixelxpert.xposed.utils.reflection.Reflection.setObjectField
import sh.siava.pixelxpert.xposed.utils.toolkit.ObjectTools.getStateFlowImplOf
import java.util.Collections
import java.util.WeakHashMap

/**
 * Hides the under-display fingerprint icon and/or the background circle on
 * the keyguard.
 *
 * The alpha of both `ImageView`s inside each `DeviceEntryIconView` (plus any
 * `BackgroundBlurDrawable` attached to `bgView.background` on blur-enabled
 * devices) is driven from the two preferences (with a forced refresh when
 * either key changes), and when only the circle is hidden the
 * `useBackgroundProtection` state flow of the view model is swapped for one
 * pinned to false. Each view is also kept stacked above the wallpaper subject
 * by forcing `z` on attach and on every layout pass.
 */
@SystemUIModPack
class UDFPSManager(context: Context) : XposedModPack(context) {

	companion object {
		private const val TRANSPARENT = 0
		private const val OPAQUE = 255
		private var transparentBG = false
		private var transparentFG = false
	}

	private val mViews = Collections.synchronizedSet(Collections.newSetFromMap(WeakHashMap<View, Boolean>()))
	private val mBgViews = Collections.synchronizedSet(Collections.newSetFromMap(WeakHashMap<ImageView, Boolean>()))
	private var mDeviceEntryIconViewModel: Any? = null
	private var ReadonlyStateFlowClass: ReflectedClass? = null
	private val mAttachListener =
		object : View.OnAttachStateChangeListener {
			override fun onViewAttachedToWindow(v: View) {
				v.setZ(100f)
				if (transparentBG || transparentFG) {
					(getObjectField(v, "bgView") as ImageView).background?.alpha = TRANSPARENT
				}
			}

			override fun onViewDetachedFromWindow(v: View) {
			}
		}
	private val mLayoutListener = View.OnLayoutChangeListener { v, _, _, _, _, _, _, _, _ -> v.setZ(100f) }

	@Suppress("SENSELESS_COMPARISON")
	override fun onPreferenceUpdated(vararg key: String?) {
		transparentBG = Xprefs.getBoolean("fingerprint_circle_hide", false)
		transparentFG = Xprefs.getBoolean("fingerprint_icon_hide", false)

		if (key.isEmpty()) return

		when (key[0]!!) {
			"fingerprint_circle_hide", "fingerprint_icon_hide" -> {
				setUDFPSGraphics(true)
				applyBackgroundProtection()
			}
		}
	}

	override fun onPackageLoaded(PRParam: XposedModuleInterface.PackageReadyParam) {
		val DeviceEntryIconViewClass = ReflectedClass.of("com.android.systemui.keyguard.ui.view.DeviceEntryIconView")
		val DeviceEntryIconViewModelClass = ReflectedClass.of(
			"com.android.systemui.keyguard.ui.viewmodel.DeviceEntryIconViewModel",
		)

		ReadonlyStateFlowClass = ReflectedClass.of("kotlinx.coroutines.flow.ReadonlyStateFlow")

		DeviceEntryIconViewModelClass
			.afterConstruction()
			.run { param ->
				mDeviceEntryIconViewModel = param.thisObject
				applyBackgroundProtection()
			}

		DeviceEntryIconViewClass
			.afterConstruction()
			.run { param -> adoptView(param.thisObject as View) }

		ReflectedClass.of("com.android.internal.graphics.drawable.BackgroundBlurDrawable")
			.before("setAlpha")
			.run { param ->
				if ((transparentBG || transparentFG) && isTrackedBgDrawable(param.thisObject)) {
					param.args[0] = TRANSPARENT
				}
			}
	}

	override fun onSaveHotReloadState(outState: MutableMap<String, Any?>) {
		val views = synchronized(mViews) { mViews.toList() }
		if (views.isNotEmpty()) outState["views"] = views
		mDeviceEntryIconViewModel?.let { outState["viewModel"] = it }
	}

	override fun onRestoreHotReloadState(savedState: Map<String, Any?>) {
		mDeviceEntryIconViewModel = savedState["viewModel"]
		applyBackgroundProtection()
		(savedState["views"] as? List<*>)?.filterIsInstance<View>()?.forEach { adoptView(it) }
	}

	override fun onUnloaded() {
		detachViews()
		mDeviceEntryIconViewModel = null
	}

	private fun adoptView(view: View) {
		if (mViews.add(view)) {
			(getObjectField(view, "bgView") as? ImageView)?.let { mBgViews.add(it) }
			view.addOnAttachStateChangeListener(mAttachListener)
			view.addOnLayoutChangeListener(mLayoutListener)
		}

		view.setZ(100f)
		applyUDFPSGraphics(view, false)
	}

	private fun isTrackedBgDrawable(drawable: Any?): Boolean {
		if (drawable == null) return false
		synchronized(mBgViews) {
			return mBgViews.any { it.background === drawable }
		}
	}

	private fun detachViews() {
		mBgViews.clear()
		val views = synchronized(mViews) {
			val copy = mViews.toList()
			mViews.clear()
			copy
		}
		for (view in views) {
			val removeListeners =
				Runnable {
					view.removeOnAttachStateChangeListener(mAttachListener)
					view.removeOnLayoutChangeListener(mLayoutListener)
				}
			if (Looper.myLooper() == Looper.getMainLooper()) {
				removeListeners.run()
			} else {
				view.post(removeListeners)
			}
		}
	}

	private fun applyBackgroundProtection() {
		if (!transparentBG && !transparentFG) return

		val viewModel = mDeviceEntryIconViewModel ?: return
		val flowClass = ReadonlyStateFlowClass?.clazz ?: return

		try {
			setObjectField(
				viewModel,
				"useBackgroundProtection",
				flowClass.constructors[0].newInstance(getStateFlowImplOf(false)),
			)
		} catch (ignored: Throwable) {
		}
	}

	private fun setUDFPSGraphics(force: Boolean) {
		val views = synchronized(mViews) { mViews.toList() }
		for (view in views) {
			applyUDFPSGraphics(view, force)
		}
	}

	/** @noinspection ConstantValue*/
	private fun applyUDFPSGraphics(
		view: View,
		force: Boolean,
	) {
		if (transparentFG || force) {
			(getObjectField(view, "iconView") as ImageView).setImageAlpha(
				if (transparentFG) TRANSPARENT else OPAQUE,
			)
		}
		if (transparentFG || transparentBG || force) {
			val alpha = if (transparentFG || transparentBG) TRANSPARENT else OPAQUE
			val bgView = getObjectField(view, "bgView") as ImageView
			bgView.setImageAlpha(alpha)
			bgView.background?.alpha = alpha
		}
	}
}
