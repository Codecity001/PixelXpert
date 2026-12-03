package sh.siava.pixelxpert.xposed.modpacks.launcher

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.TextUtils
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.Button
import android.widget.LinearLayout
import androidx.core.content.res.ResourcesCompat
import androidx.core.view.children
import androidx.core.view.isVisible
import io.github.libxposed.api.XposedModuleInterface
import sh.siava.pixelxpert.R
import sh.siava.pixelxpert.xposed.XPLauncher
import sh.siava.pixelxpert.xposed.XPrefs.Xprefs
import sh.siava.pixelxpert.xposed.XposedModPack
import sh.siava.pixelxpert.xposed.annotations.LauncherModPack
import sh.siava.pixelxpert.xposed.utils.reflection.ReflectedClass
import sh.siava.pixelxpert.xposed.utils.reflection.Reflection
import java.lang.reflect.Method

/**
 * Adds a native-styled "Clear all" button to the Recents `OverviewActionsView`
 * bar (matching Pixel Launcher's Screenshot/Select pills) and hides the stock
 * far-left clear-all button when active.
 */
@LauncherModPack
class ClearAllButtonMod(context: Context) : XposedModPack(context) {
	private var recentClearAllReposition = false
	private var fixedButtonWidth = false

	private var recentsView: Any? = null
	private var dismissAllTasksMethod: Method? = null
	private var actionButtons: ViewGroup? = null
	private var actionClearAllButton: Button? = null
	private var clearAllButtonFlag = DEFAULT_CLEAR_ALL_BUTTON
	private var lastSkippedFrame = 0L

	private val mainHandler = Handler(Looper.getMainLooper())

	override fun onPreferenceUpdated(vararg key: String?) {
		recentClearAllReposition = Xprefs.getBoolean("RecentClearAllReposition", false)
		fixedButtonWidth = recentClearAllReposition && Xprefs.getBoolean("RecentClearAllFixedWidth", false)

		if (key.isEmpty()) {
			rewireClickListener()
			postUpdateVisibility()
		} else if (key[0] == "RecentClearAllReposition" || key[0] == "RecentClearAllFixedWidth") {
			postUpdateVisibility()
		}
	}

	override fun onSaveHotReloadState(outState: MutableMap<String, Any?>) {
		recentsView?.let { outState[STATE_RECENTS_VIEW] = it }
		actionButtons?.let { outState[STATE_ACTION_BUTTONS] = it }
		actionClearAllButton?.let { outState[STATE_CLEAR_ALL_BUTTON] = it }
	}

	override fun onRestoreHotReloadState(savedState: Map<String, Any?>) {
		recentsView = savedState[STATE_RECENTS_VIEW]
		actionButtons = savedState[STATE_ACTION_BUTTONS] as? ViewGroup
		actionClearAllButton = savedState[STATE_CLEAR_ALL_BUTTON] as? Button
	}

	override fun onUnloaded() {
		actionButtons?.let(::detachWrapListeners)
		actionClearAllButton = null
		actionButtons = null
		recentsView = null
		dismissAllTasksMethod = null
	}

	@SuppressLint("DiscouragedApi")
	override fun onPackageLoaded(PRParam: XposedModuleInterface.PackageReadyParam) {
		val recentsViewClass = ReflectedClass.of("com.android.quickstep.views.RecentsView")
		val overviewActionsViewClass = ReflectedClass.of("com.android.quickstep.views.OverviewActionsView")
		val backgroundAppStateClass = ReflectedClass.ofIfPossible("com.android.launcher3.uioverrides.states.BackgroundAppState")
		val overviewModalTaskStateClass =
			ReflectedClass.ofIfPossible("com.android.launcher3.uioverrides.states.OverviewModalTaskState")
		val overviewStateClass = ReflectedClass.ofIfPossible("com.android.launcher3.uioverrides.states.OverviewState")
		val recentsStateClass = ReflectedClass.ofIfPossible("com.android.quickstep.fallback.RecentsState")
		val launcherStateClass = ReflectedClass.ofIfPossible("com.android.launcher3.LauncherState").clazz

		clearAllButtonFlag = runCatching {
			Reflection.getStaticObjectField(launcherStateClass, "CLEAR_ALL_BUTTON") as? Int
		}.getOrNull() ?: DEFAULT_CLEAR_ALL_BUTTON

		dismissAllTasksMethod = runCatching {
			Reflection.findMethodBestMatch(recentsViewClass.clazz, "dismissAllTasks", View::class.java)
		}.getOrNull()

		recentsViewClass
			.afterConstruction()
			.run { param -> recentsView = param.thisObject }

		val stripClearAllFlag = ReflectedClass.ReflectionConsumer { param ->
			if (!recentClearAllReposition) return@ReflectionConsumer
			val result = param.result as? Int ?: return@ReflectionConsumer
			param.result = result and clearAllButtonFlag.inv()
		}

		backgroundAppStateClass.after("getVisibleElements").run(stripClearAllFlag)
		overviewModalTaskStateClass.after("getVisibleElements").run(stripClearAllFlag)
		overviewStateClass.after("getVisibleElements").run(stripClearAllFlag)

		recentsStateClass
			.before("hasClearAllButton")
			.run { param ->
				if (!recentClearAllReposition) return@run
				param.result = false
			}

		overviewActionsViewClass
			.after("onFinishInflate")
			.run { param ->
				val actionsView = param.thisObject as? ViewGroup ?: return@run
				val row = findActionButtonsRow(actionsView) ?: return@run
				actionButtons = row
				actionClearAllButton = row.findViewWithTag(PX_CLEAR_ALL_BUTTON_TAG)
				rewireClickListener()
				updateVisibility()
			}
	}

	private fun postUpdateVisibility() {
		if (Looper.myLooper() == Looper.getMainLooper()) {
			updateVisibility()
		} else {
			mainHandler.post { updateVisibility() }
		}
	}

	@SuppressLint("DiscouragedApi")
	private fun findActionButtonsRow(actionsView: ViewGroup): ViewGroup? {
		val field = Reflection.findFieldIfExists(actionsView.javaClass, "mActionButtons")
		val byField = runCatching { field?.get(actionsView) as? ViewGroup }.getOrNull()
		if (byField != null) return byField

		val id = mContext.resources.getIdentifier("action_buttons", "id", mContext.packageName)
		return if (id != 0) actionsView.findViewById(id) else null
	}

	private fun rewireClickListener() {
		actionClearAllButton?.setOnClickListener { view ->
			val target = recentsView ?: return@setOnClickListener
			runCatching { dismissAllTasksMethod?.invoke(target, view) }
		}
	}

	@SuppressLint("DiscouragedApi")
	private fun ensureClearAllButton(row: ViewGroup) {
		val existing = actionClearAllButton?.takeIf { it.isInRow(row) }
			?: row.findViewWithTag<Button>(PX_CLEAR_ALL_BUTTON_TAG)?.also { actionClearAllButton = it }
		if (existing != null) {
			rewireClickListener()
			return
		}

		val modRes = XPLauncher.moduleResources ?: return
		val themeResId = mContext.resources.getIdentifier(
			"ThemeControlHighlightWorkspaceColor",
			"style",
			mContext.packageName,
		)
		val themedContext = if (themeResId != 0) {
			ContextThemeWrapper(row.context, themeResId)
		} else {
			row.context
		}
		val styleResId = mContext.resources.getIdentifier(
			"OverviewActionButton",
			"style",
			mContext.packageName,
		)
		val spacingId = mContext.resources.getIdentifier(
			"overview_actions_button_spacing",
			"dimen",
			mContext.packageName,
		)

		val button = Button(themedContext, null, 0, styleResId).apply {
			id = View.generateViewId()
			tag = PX_CLEAR_ALL_BUTTON_TAG
			text = modRes.getString(R.string.recents_clear_all)
			layoutParams = ViewGroup.MarginLayoutParams(
				ViewGroup.LayoutParams.WRAP_CONTENT,
				ViewGroup.LayoutParams.WRAP_CONTENT,
			).apply {
				if (spacingId != 0) {
					marginStart = mContext.resources.getDimensionPixelSize(spacingId)
				}
			}

			val iconDrawable = ResourcesCompat.getDrawable(modRes, R.drawable.ic_clear_all, themedContext.theme)?.mutate()
			setCompoundDrawablesRelativeWithIntrinsicBounds(iconDrawable, null, null, null)

			val referenceButton = findReferenceButton(row, this)
			referenceButton?.background?.constantState?.newDrawable()?.mutate()?.let { cloned ->
				background = cloned
			}
			if (compoundDrawableTintList == null && referenceButton?.compoundDrawableTintList != null) {
				compoundDrawableTintList = referenceButton.compoundDrawableTintList
			}
		}

		actionClearAllButton = button
		rewireClickListener()
		row.addView(button)
	}

	private fun findReferenceButton(row: ViewGroup, exclude: Button): Button? = row.children
		.mapNotNull(::extractButton)
		.firstOrNull { it !== exclude }

	private fun updateVisibility() {
		val row = actionButtons ?: return

		if (recentClearAllReposition) {
			ensureClearAllButton(row)
			actionClearAllButton?.visibility = View.VISIBLE
			actionClearAllButton?.pxButtonContainer?.visibility = View.VISIBLE

			if (fixedButtonWidth) {
				wrapButtons(row)
			} else {
				unwrapButtons(row)
			}

			val visibleButtons = row.children.count { extractButton(it)?.isVisible == true }.coerceAtLeast(3)
			val maxWidth = mContext.resources.displayMetrics.widthPixels / visibleButtons
			row.children.forEach { child ->
				val button = extractButton(child) ?: return@forEach
				if (Reflection.getAdditionalInstanceField(button, PX_ORIGINAL_MAX_WIDTH) == null) {
					Reflection.setAdditionalInstanceField(button, PX_ORIGINAL_MAX_WIDTH, button.maxWidth)
				}
				button.maxWidth = maxWidth
			}
		} else {
			unwrapButtons(row)
			actionClearAllButton?.visibility = View.GONE
			actionClearAllButton?.pxButtonContainer?.visibility = View.GONE

			row.children.forEach { child ->
				val button = extractButton(child) ?: return@forEach
				val originalMaxWidth = Reflection.getAdditionalInstanceField(button, PX_ORIGINAL_MAX_WIDTH) as? Int
				if (originalMaxWidth != null) {
					button.maxWidth = originalMaxWidth
					Reflection.removeAdditionalInstanceField(button, PX_ORIGINAL_MAX_WIDTH)
				}
			}
		}
	}

	private fun wrapButtons(row: ViewGroup) {
		val alreadyWrapped = Reflection.getAdditionalInstanceField(row, PX_WRAPPED) == true
		if (!alreadyWrapped) {
			Reflection.setAdditionalInstanceField(row, PX_WRAPPED, true)
			Reflection.setAdditionalInstanceField(row, PX_ORIGINAL_WIDTH, row.layoutParams?.width)
			row.layoutParams?.width = ViewGroup.LayoutParams.MATCH_PARENT
		}

		row.children.toList().forEach { child ->
			if (child is Button) {
				Reflection.setAdditionalInstanceField(
					child,
					PX_ORIGINAL_MARGIN,
					(child.layoutParams as? ViewGroup.MarginLayoutParams)?.marginStart,
				)
				Reflection.setAdditionalInstanceField(child, PX_ORIGINAL_MAX_LINES, child.maxLines)
				Reflection.setAdditionalInstanceField(child, PX_ORIGINAL_ELLIPSIZE, child.ellipsize)
				child.maxLines = 1
				child.ellipsize = TextUtils.TruncateAt.END

				val container = LinearLayout(mContext).apply {
					tag = PX_CONTAINER_TAG
					orientation = LinearLayout.HORIZONTAL
					gravity = Gravity.CENTER
					layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
				}
				val index = row.indexOfChild(child)
				row.removeView(child)
				container.addView(child)
				row.addView(container, index)

				(child.layoutParams as? ViewGroup.MarginLayoutParams)?.marginStart = 0
				container.visibility = if (child.isVisible) View.VISIBLE else View.GONE
				attachContainerListener(container, child)
			} else if (child.tag == PX_CONTAINER_TAG && child is ViewGroup) {
				val button = child.getChildAt(0) as? Button ?: return@forEach
				if (Reflection.getAdditionalInstanceField(button, PX_LAYOUT_LISTENER) == null) {
					attachContainerListener(child, button)
				}
			} else if (child !is ViewGroup) {
				if (!alreadyWrapped) {
					Reflection.setAdditionalInstanceField(child, PX_ORIGINAL_VISIBILITY, child.visibility)
				}
				child.visibility = View.GONE
				if (Reflection.getAdditionalInstanceField(child, PX_LAYOUT_LISTENER) == null) {
					attachSpacerListener(child)
				}
			}
		}
	}

	private fun attachContainerListener(container: ViewGroup, button: Button) {
		val listener = button.addPreDrawListener {
			val desiredVisibility = if (button.isVisible) View.VISIBLE else View.GONE
			if (container.visibility != desiredVisibility) {
				container.visibility = desiredVisibility
				!allowSkipFrame()
			} else {
				true
			}
		}
		Reflection.setAdditionalInstanceField(button, PX_LAYOUT_LISTENER, listener)
	}

	private fun attachSpacerListener(spacer: View) {
		val listener = spacer.addPreDrawListener {
			if (spacer.visibility != View.GONE) {
				spacer.visibility = View.GONE
				!allowSkipFrame()
			} else {
				true
			}
		}
		Reflection.setAdditionalInstanceField(spacer, PX_LAYOUT_LISTENER, listener)
	}

	private fun unwrapButtons(row: ViewGroup) {
		if (Reflection.getAdditionalInstanceField(row, PX_WRAPPED) != true) return
		Reflection.setAdditionalInstanceField(row, PX_WRAPPED, false)

		row.children.toList().forEach { child ->
			if (child.tag == PX_CONTAINER_TAG && child is ViewGroup) {
				val button = child.getChildAt(0) as? Button
				button?.removeLayoutListener()
				child.removeLayoutListener()
				if (button == null) return@forEach

				val index = row.indexOfChild(child)
				child.removeView(button)
				row.removeView(child)
				row.addView(button, index)

				(Reflection.getAdditionalInstanceField(button, PX_ORIGINAL_MARGIN) as? Int)?.let { margin ->
					(button.layoutParams as? ViewGroup.MarginLayoutParams)?.marginStart = margin
				}
				(Reflection.getAdditionalInstanceField(button, PX_ORIGINAL_MAX_LINES) as? Int)?.let { maxLines ->
					button.maxLines = maxLines
				}
				button.ellipsize = Reflection.getAdditionalInstanceField(button, PX_ORIGINAL_ELLIPSIZE)
					as? TextUtils.TruncateAt
			} else {
				child.removeLayoutListener()
				(Reflection.getAdditionalInstanceField(child, PX_ORIGINAL_VISIBILITY) as? Int)?.let { visibility ->
					child.visibility = visibility
				}
			}
		}

		(Reflection.getAdditionalInstanceField(row, PX_ORIGINAL_WIDTH) as? Int)?.let { width ->
			row.layoutParams?.width = width
		}
		row.requestLayout()
	}

	private fun detachWrapListeners(row: ViewGroup) {
		row.children.forEach { child ->
			if (child.tag == PX_CONTAINER_TAG && child is ViewGroup) {
				(child.getChildAt(0) as? View)?.removeLayoutListener()
			}
			child.removeLayoutListener()
		}
	}

	private fun allowSkipFrame(): Boolean {
		val now = SystemClock.uptimeMillis()
		if (now - lastSkippedFrame < SKIP_FRAME_COOLDOWN_MS) return false
		lastSkippedFrame = now
		return true
	}

	private fun View.addPreDrawListener(onPreDraw: () -> Boolean): ViewTreeObserver.OnPreDrawListener {
		val listener = ViewTreeObserver.OnPreDrawListener { onPreDraw() }
		viewTreeObserver.addOnPreDrawListener(listener)
		return listener
	}

	private fun View.removeLayoutListener() {
		(Reflection.getAdditionalInstanceField(this, PX_LAYOUT_LISTENER) as? ViewTreeObserver.OnPreDrawListener)?.let {
			viewTreeObserver.removeOnPreDrawListener(it)
		}
		Reflection.removeAdditionalInstanceField(this, PX_LAYOUT_LISTENER)
	}

	private fun extractButton(view: View): Button? = view as? Button
		?: (view as? ViewGroup)?.takeIf { it.tag == PX_CONTAINER_TAG }?.getChildAt(0) as? Button

	private fun Button.isInRow(row: ViewGroup): Boolean =
		parent === row || (parent as? ViewGroup)?.takeIf { it.tag == PX_CONTAINER_TAG }?.parent === row

	private val View.pxButtonContainer: ViewGroup?
		get() = (parent as? ViewGroup)?.takeIf { it.tag == PX_CONTAINER_TAG }

	companion object {
		private const val DEFAULT_CLEAR_ALL_BUTTON = 1 shl 4
		private const val SKIP_FRAME_COOLDOWN_MS = 200L

		private const val PX_CLEAR_ALL_BUTTON_TAG = "px_action_clear_all_button"
		private const val PX_CONTAINER_TAG = "px_action_button_container"
		private const val PX_WRAPPED = "pxButtonsWrapped"
		private const val PX_ORIGINAL_WIDTH = "pxOriginalWidth"
		private const val PX_ORIGINAL_MARGIN = "pxOriginalMargin"
		private const val PX_ORIGINAL_MAX_LINES = "pxOriginalMaxLines"
		private const val PX_ORIGINAL_ELLIPSIZE = "pxOriginalEllipsize"
		private const val PX_ORIGINAL_VISIBILITY = "pxOriginalVisibility"
		private const val PX_ORIGINAL_MAX_WIDTH = "pxOriginalMaxWidth"
		private const val PX_LAYOUT_LISTENER = "pxLayoutListener"

		private const val STATE_RECENTS_VIEW = "recentsView"
		private const val STATE_ACTION_BUTTONS = "actionButtons"
		private const val STATE_CLEAR_ALL_BUTTON = "actionClearAllButton"
	}
}
