package sh.siava.pixelxpert.xposed.modpacks.systemui

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Icon
import android.hardware.display.DisplayManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.Settings
import android.telephony.ServiceState
import android.telephony.TelephonyCallback
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.CharacterStyle
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.util.TypedValue
import android.view.Display
import android.view.DisplayCutout
import android.view.Gravity
import android.view.Surface
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.ColorInt
import androidx.annotation.Nullable
import sh.siava.pixelxpert.xposed.utils.reflection.Reflection.callMethod
import sh.siava.pixelxpert.xposed.utils.reflection.Reflection.getAdditionalInstanceField
import sh.siava.pixelxpert.xposed.utils.reflection.Reflection.getBooleanField
import sh.siava.pixelxpert.xposed.utils.reflection.Reflection.getObjectField
import sh.siava.pixelxpert.xposed.utils.reflection.Reflection.getStaticObjectField
import sh.siava.pixelxpert.xposed.utils.reflection.Reflection.removeAdditionalInstanceField
import sh.siava.pixelxpert.xposed.utils.reflection.Reflection.setAdditionalInstanceField
import sh.siava.pixelxpert.xposed.utils.reflection.Reflection.setObjectField
import io.github.libxposed.api.XposedModuleInterface
import org.objenesis.ObjenesisHelper
import sh.siava.pixelxpert.BuildConfig
import sh.siava.pixelxpert.Constants
import sh.siava.pixelxpert.R
import sh.siava.pixelxpert.xposed.XPrefs.Xprefs
import sh.siava.pixelxpert.xposed.XposedModPack
import sh.siava.pixelxpert.xposed.annotations.SystemUIModPack
import sh.siava.pixelxpert.xposed.utils.NetworkTraffic
import sh.siava.pixelxpert.xposed.utils.ShyLinearLayout
import sh.siava.pixelxpert.xposed.utils.StatusbarTextEffects
import sh.siava.pixelxpert.xposed.utils.StringFormatter
import sh.siava.pixelxpert.xposed.utils.StringFormatter.FormattedStringCallback
import sh.siava.pixelxpert.xposed.utils.SystemUtils
import sh.siava.pixelxpert.xposed.utils.batteryStyles.BatteryBarView
import sh.siava.pixelxpert.xposed.utils.reflection.ReflectedClass
import sh.siava.pixelxpert.xposed.utils.reflection.ReflectionTools.reAddView
import sh.siava.pixelxpert.xposed.utils.toolkit.ObjectTools.getStateFlowImplOf
import sh.siava.pixelxpert.xposed.utils.toolkit.ResourceTools
import java.lang.ref.WeakReference
import java.lang.reflect.Field
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.lang.reflect.Proxy
import java.util.Arrays
import java.util.Collections
import java.util.IdentityHashMap
import java.util.WeakHashMap
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executor
import java.util.regex.Pattern
import javax.security.auth.callback.Callback
import kotlin.math.roundToInt

/**
 * Status-bar content and layout pack: the clock can be moved between left /
 * centre / right (with optional custom text before, after and AM/PM styling),
 * a network-traffic indicator and a battery bar are planted into the bar, the
 * left side is split into rows so notification icons no longer squeeze the
 * clock, and extra icon slots (app switch, VoLTE, VoWi-Fi) are driven straight
 * into SystemUI's icon controller. It also hides the privacy chip and the
 * roaming state, and mirrors the status-bar clock's colour and keyguard
 * visibility to every registered [StatusbarTextColorCallback] /
 * [ClockVisibilityCallback] - which is how [NetworkTraffic] tints itself.
 *
 * Nearly all of its mutable state lives in the [companion] as static
 * members: SystemUI's view tree hands this pack one hierarchy
 * while preference updates and hook callbacks arrive from several directions,
 * and the pack instance itself is process-scoped, so the two are equally
 * long-lived here.
 */
@SystemUIModPack
class StatusbarMods
@SuppressLint("DiscouragedApi")
constructor(context: Context) : XposedModPack(context) {

	companion object {
		//region Clock
		const val POSITION_LEFT = 0
		const val POSITION_CENTER = 1
		const val POSITION_RIGHT = 2
		const val POSITION_LEFT_EXTRA_LEVEL = 3

		private const val AM_PM_STYLE_SMALL = 1
		private const val AM_PM_STYLE_GONE = 2

		/** U+200B, zero width but full line height; keeps a 70% line box full. */
		private const val ZERO_WIDTH_SPACE = "\u200b"

		// The family and weight the Compose clock draws with.
		private const val COMPOSE_CLOCK_FAMILY = "variable-body-medium-emphasized"
		private const val CLOCK_FONT_WEIGHT = 500
		private var isJetpackClock = false

		private var clockPosition = POSITION_LEFT
		private var clockMultiRowStartOffset = 2
		private var mAmPmStyle = AM_PM_STYLE_GONE
		private var mShowSeconds = false
		private var mStringFormatBefore = ""
		private var mStringFormatAfter = ""
		private var mBeforeSmall = true
		private var mAfterSmall = true
		//endregion

		//region network traffic
		private var networkOnSBEnabled = false
		private var networkTrafficPosition = POSITION_LEFT
		//endregion

		//region battery bar
		private var BBarEnabled = false
		private var BBarColorful = false
		private var BBOnlyWhileCharging = false
		private var BBOnBottom = false
		private var BBSetCentered = false
		private var BBOpacity = 100
		private var BBarHeight = 10
		private var batteryLevels: List<Float> = listOf(20f, 40f)
		private var batteryColors: IntArray = intArrayOf(Color.RED, Color.YELLOW)
		private var chargingColor = Color.WHITE
		private var fastChargingColor = Color.WHITE
		private var powerSaveColor = Color.parseColor("#FFBF00")
		private var indicateCharging = false
		private var indicateFastCharging = false
		private var indicatePowerSave = false
		private var BBarTransitColors = false
		private var BBAnimateCharging = false
		//endregion

		//region privacy chip
		private var HidePrivacyChip = false // works
		//endregion

		//region general use
		private const val PADDING_DEFAULT = -0.5f

		/**
		 * Shade headers sit wider than status_bar_contents; scaling the shared
		 * `qsStatusbarPaddings` slider by 2x preserves existing users' calibrated
		 * landscape slider positions.
		 */
		private const val SHADE_HEADER_LANDSCAPE_MULTIPLIER = 2.0f
		private val clockVisibilityCallbacks = ArrayList<ClockVisibilityCallback>()
		private var notificationAreaMultiRow = false
		private var multiRowClockBottom = false
		private var statusbarHeightFactor = 100
		private var NotificationAODIconLimit = 3
		private var isCustomAodIconLimit = false
		private val aodIconLimit: Int
			get() = if (NotificationAODIconLimit > 0) NotificationAODIconLimit else 0
		private var NotificationIconLimit = 4
		private var currentClockColor = 0
		private val mTextColorCallbacks = ArrayList<StatusbarTextColorCallback>()

		// PADDING_DEFAULT from the outset: until the hook has actually read a
		// stored pair there is nothing to enforce, which is also the state the
		// new reset icon puts things back into. Starting at 0 is only safe when
		// androidx preference persists its declared default on first
		// run; this renderer deliberately does not write a range until it is
		// slid, so 0 here would mean "force zero padding" rather than "no
		// opinion" - and the guard below only recognises PADDING_DEFAULT.
		private var SBPaddingStart = PADDING_DEFAULT
		private var SBPaddingEnd = PADDING_DEFAULT
		private var LandscapeSBPaddingStart = PADDING_DEFAULT
		private var LandscapeSBPaddingEnd = PADDING_DEFAULT
		private var mShadeHeaderController: Any? = null
		private var mShadeHeaderView: View? = null
		//endregion

		//region vo_data
		private const val VO_LTE_SLOT = "volte"
		private const val VO_WIFI_SLOT = "vowifi"

		private var VolteIconEnabled = false // works

		private var VowifiIconEnabled = false
		//endregion

		//region combined signal icons
		private var CombineSignalIcons = false
		private var HideRoamingState = false
		const val ICON_HIDE_LIST = "icon_blacklist"
		//endregion

		//region app profile switch
		const val APP_SWITCH_SLOT = "app_switch"

		private var StatusbarAppSwitchIconEnabled = false // works
		//endregion

		//region QS footer build number
		private var qsBuildNumberEnabled = false
		private var qsBuildNumberText = ""
		private var buildNumberInteractor: Any? = null
		private var originalBuildNumberText: String? = null
		//endregion

		@JvmStatic
		@ColorInt
		fun getCurrentClockColor(): Int = currentClockColor

		@JvmStatic
		fun registerTextColorCallback(callback: StatusbarTextColorCallback): Int {
			mTextColorCallbacks.add(callback)
			return currentClockColor
		}

		@JvmStatic
		fun registerClockVisibilityCallback(callback: ClockVisibilityCallback) {
			clockVisibilityCallbacks.add(callback)
		}

		@JvmStatic
		fun unRegisterClockVisibilityCallback(callback: ClockVisibilityCallback) {
			clockVisibilityCallbacks.remove(callback)
		}
	}

	//region Clock
	private enum class CutoutSide { START, END, NONE }

	private val leftClockPadding: Int
	private val rightClockPadding: Int
	private var mJetpackClockView: View? = null
	private var mOngoingChipComposeView: View? = null
	private var localViewCompositionLocal: Any? = null
	private val mSetHeightsRunnable = Runnable { setHeights() }

	private fun scheduleHeightsUpdate() {
		val sbView = mPhoneStatusbarView ?: return
		sbView.removeCallbacks(mSetHeightsRunnable)
		sbView.post(mSetHeightsRunnable)
	}

	private var mBeforeClockColor: Int? = null
	private var mAfterClockColor: Int? = null
	private var clockColor: Int? = null
	private var clockTextEffect: Int = 0
	private var hasAppliedClockEffect = false
	private var lastClockEffectColor: Int? = null
	private var lastClockEffectMode: Int = 0
	private var lastClockEffectDensity: Float = 0f
	private var lastClockEffectView: WeakReference<View>? = null

	// The Compose clock renders the whole time string itself,
	// it is re-parented between these two TextViews.
	private var mClockContainer: LinearLayout? = null
	private var mBeforeClockView: TextView? = null
	private var mAfterClockView: TextView? = null

	// One callback for the whole container
	private var mCompanionFormatCallback: FormattedStringCallback? = null
	private var mBuildNumberFormatCallback: FormattedStringCallback? = null

	// Mirrors SystemUI's own clock visibility
	private var mStatusBarClockVisible = true

	// Schedule own refresh since compose clock can't handle it
	private var mCompanionTickScheduled = false
	private val mCompanionTick = object : Runnable {
		override fun run() {
			mCompanionTickScheduled = false
			updateClockCompanionViews()
			scheduleCompanionTick()
		}
	}
	//endregion

	init {
		rightClockPadding =
			mContext.resources.getDimensionPixelSize(SystemUtils.dimenIdOf("status_bar_clock_starting_padding"))
		leftClockPadding =
			mContext.resources.getDimensionPixelSize(SystemUtils.dimenIdOf("status_bar_left_clock_end_padding"))
	}

	//region network traffic
	private var networkTrafficSB: NetworkTraffic? = null
	//endregion

	//region general use
	private var mActivityStarter: Any? = null
	private var AODNIC: Any? = null
	private var SBNIC: Any? = null
	private var mNicView: WeakReference<View>? = null
	private var mAodNicView: WeakReference<View>? = null
	private var mStatusbarStartSide: ViewGroup? = null
	private var mStatusbarEndSide: ViewGroup? = null
	private var mCenteredIconArea: View? = null
	private var mSystemIconArea: LinearLayout? = null

	private var mClockView: TextView? = null
	private var mNotificationIconContainer: ViewGroup? = null
	private var mNotificationIconArea: ViewGroup? = null
	internal var mNotificationContainerContainer: LinearLayout? = null
	private var mLeftVerticalSplitContainer: FrameLayout? = null
	private var mLeftExtraRowContainer: LinearLayout? = null
	private var mPhoneStatusbarView: FrameLayout? = null
	private var mStatusBarContents: View? = null
	private var mLastAppliedStatusBarHeight = 0
	private var origChipParent: WeakReference<ViewGroup>? = null
	private var origChipIndex = 0
	private val reparentingViews: MutableMap<View, Int> = Collections.synchronizedMap(IdentityHashMap())
	private var mShadeHeaderCustomPaddingApplied = false
	private var origShadePortraitStart: Int? = null
	private var origShadePortraitEnd: Int? = null
	private var sbContentPaddingApplied = false
	private var origSbPortraitStart: Int? = null
	private var origSbPortraitEnd: Int? = null
	private var origSbLandscapeStart: Int? = null
	private var origSbLandscapeEnd: Int? = null
	private var cachedQsPanelPaddingPx = -1
	private var cachedLargeScreenShadeHeaderLeftPaddingPx = -1
	private var noCutoutEnabled = false
	private var cachedRawStatusBarHeightOrientation = -1
	private var cachedRawStatusBarHeightDensityDpi = -1
	private var cachedRawStatusBarHeightPx = 0
	private var cachedStatusBarIconSizePx = -1
	private val notifIconsResId by lazy { SystemUtils.idOf("notificationIcons") }
	private val aodNicResId by lazy { SystemUtils.idOf("aod_notification_icon_container") }
	private val leftAlignedAodNicResId by lazy { SystemUtils.idOf("left_aligned_notification_icon_container") }
	private val aodNicViewCache: MutableMap<View, Boolean> = Collections.synchronizedMap(WeakHashMap())
	private var nicMaxIconsField: Field? = null
	private var nicIsStaticLayoutField: Field? = null
	private var nicLogTagField: Field? = null
	private var nicUseIncreasedIconScaleField: Field? = null
	private var sbivGetIconScaleIncreasedMethod: Method? = null
	private var viewSetMeasuredDimensionMethod: Method? = null
	//endregion

	//region vo_data
	private val voDataExec: Executor = Executor { runnable -> runOnMainThread { runnable.run() } }

	private var mStatusBarIconController: Any? = null
	private var mCommandQueue: Any? = null
	private var isLegacyStatusBar = false

	private var StatusBarIconClass: ReflectedClass? = null
	private var StatusBarIconHolderClass: ReflectedClass? = null
	private var tmVoMethodsResolved = false
	private var tmIsWifiCallingAvailableMethod: Method? = null
	private var tmIsVolteAvailableMethod: Method? = null
	private var volteStatusbarIcon: Any? = null
	private var volteStatusbarIconHolder: Any? = null
	private var telephonyCallbackRegistered = false
	private var lastVolteAvailable = false
	private val voDataCallback = ServerStateCallback()

	private var vowifiStatusbarIcon: Any? = null
	private var vowifiStatusbarIconHolder: Any? = null
	private var lastVowifiAvailable = false
	//endregion

	//region combined signal icons
	private var mWifiVisible = false
	private var mTunerService: Any? = null
	//endregion

	//region app profile switch
	private var mAppSwitchStatusbarIcon: Any? = null
	private var mAppSwitchStatusbarIconHolder: Any? = null

	private val mAppProfileSwitchReceiver = object : BroadcastReceiver() {
		override fun onReceive(context: Context?, intent: Intent) {
			if (Constants.ACTION_PROFILE_SWITCH_AVAILABLE == intent.action) {
				val isAvailable = intent.getBooleanExtra("available", false)
				if (isAvailable && StatusbarAppSwitchIconEnabled) {
					if (mAppSwitchStatusbarIcon == null) {
						initSwitchIcon()
					}
					setSBIcon(APP_SWITCH_SLOT, mAppSwitchStatusbarIconHolder, mAppSwitchStatusbarIcon)
				} else {
					removeSBIconSlot(APP_SWITCH_SLOT)
				}
			}
		}
	}
	//endregion

	private fun initSwitchIcon() {
		try {
			val appSwitchIcon = Icon.createWithResource(BuildConfig.APPLICATION_ID, R.drawable.ic_app_switch)

			mAppSwitchStatusbarIcon = getStatusbarIconFor(appSwitchIcon, APP_SWITCH_SLOT)

			mAppSwitchStatusbarIconHolder = getStatusbarIconHolderFor(mAppSwitchStatusbarIcon)
		} catch (ignored: Throwable) {
		}
	}

	@Suppress("SENSELESS_COMPARISON")
	override fun onPreferenceUpdated(vararg key: String?) {
		StatusbarAppSwitchIconEnabled = Xprefs.getBoolean("StatusbarAppSwitchIconEnabled", false)

		HidePrivacyChip = Xprefs.getBoolean("HidePrivacyChip", false)

		HideRoamingState = Xprefs.getBoolean("HideRoamingState", false)

		qsBuildNumberEnabled = Xprefs.getBoolean("QSFooterBuildNumberEnabled", false)
		qsBuildNumberText = Xprefs.getString("QSFooterBuildNumberText", "") ?: ""

		CombineSignalIcons = Xprefs.getBoolean("combinedSignalEnabled", false)
		wifiVisibleChanged()

		// Both of these only move children between containers that already
		// exist. Re-applying the layout below is enough; killing SystemUI
		// would lose every transient state for a change that is reversible.
		notificationAreaMultiRow = Xprefs.getBoolean("notificationAreaMultiRow", false)
		multiRowClockBottom = Xprefs.getBoolean("multiRowClockBottom", false)
		statusbarHeightFactor = Xprefs.getSliderInt("statusbarHeightFactor", 100)
		noCutoutEnabled = Xprefs.getBoolean("noCutoutEnabled", false)

		val sbLimitRaw = Xprefs.getString("NotificationIconLimit", "")?.trim().orEmpty()
		NotificationIconLimit = (sbLimitRaw.toIntOrNull() ?: getIntegerResource("max_notif_static_icons", 4)).coerceAtLeast(0)

		val aodLimitRaw = Xprefs.getString("NotificationAODIconLimit", "")?.trim().orEmpty()
		val parsedAodLimit = aodLimitRaw.toIntOrNull()
		if (parsedAodLimit != null) {
			NotificationAODIconLimit = parsedAodLimit.coerceAtLeast(0)
			isCustomAodIconLimit = true
		} else {
			NotificationAODIconLimit = getIntegerResource("max_notif_icons_on_aod", 3).coerceAtLeast(0)
			isCustomAodIconLimit = false
		}

		applyAllIconLimits()

		val paddings = Xprefs.getSliderValues("statusbarPaddings", 0f)

		if (paddings.size > 1) {
			SBPaddingStart = paddings[0]
			SBPaddingEnd = 100f - paddings[1]
		} else {
			SBPaddingStart = PADDING_DEFAULT
			SBPaddingEnd = PADDING_DEFAULT
		}

		val qsPaddings = Xprefs.getSliderValues("qsStatusbarPaddings", 0f)

		if (qsPaddings.size > 1) {
			LandscapeSBPaddingStart = qsPaddings[0]
			LandscapeSBPaddingEnd = 100f - qsPaddings[1]
		} else {
			LandscapeSBPaddingStart = PADDING_DEFAULT
			LandscapeSBPaddingEnd = PADDING_DEFAULT
		}

		//region BatteryBar Settings
		BBarEnabled = Xprefs.getBoolean("BBarEnabled", false)
		BBarColorful = Xprefs.getBoolean("BBarColorful", false)
		BBOnlyWhileCharging = Xprefs.getBoolean("BBOnlyWhileCharging", false)
		BBOnBottom = Xprefs.getBoolean("BBOnBottom", false)
		BBSetCentered = Xprefs.getBoolean("BBSetCentered", false)
		BBOpacity = Xprefs.getSliderInt("BBOpacity", 100)
		BBarHeight = Xprefs.getSliderInt("BBarHeight", 50)
		BBarTransitColors = Xprefs.getBoolean("BBarTransitColors", false)
		BBAnimateCharging = Xprefs.getBoolean("BBAnimateCharging", false)

		batteryLevels = Xprefs.getSliderValues("batteryWarningRange", 0f)

		batteryColors = intArrayOf(
			Xprefs.getInt("batteryCriticalColor", Color.RED),
			Xprefs.getInt("batteryWarningColor", Color.YELLOW),
		)

		indicateFastCharging = Xprefs.getBoolean("indicateFastCharging", false)
		indicatePowerSave = Xprefs.getBoolean("indicatePowerSave", false)
		indicateCharging = Xprefs.getBoolean("indicateCharging", true)

		chargingColor = Xprefs.getInt("batteryChargingColor", Color.GREEN)
		fastChargingColor = Xprefs.getInt("batteryFastChargingColor", Color.BLUE)
		powerSaveColor = Xprefs.getInt("batteryPowerSaveColor", Color.parseColor("#FFBF00"))

		if (BBarEnabled) {
			placeBatteryBar()
		}

		if (BatteryBarView.hasInstance()) {
			refreshBatteryBar(BatteryBarView.getInstance()!!)
		}
		//endregion BatteryBar Settings

		//region network Traffic settings
		networkOnSBEnabled = Xprefs.getBoolean("networkOnSBEnabled", false)
		val networkTrafficModeStr = Xprefs.getString("networkTrafficMode", "0") ?: "0"
		val networkTrafficMode = networkTrafficModeStr.toIntOrNull() ?: 0

		val networkTrafficRXTop = Xprefs.getBoolean("networkTrafficRXTop", true)
		val networkTrafficColorful = Xprefs.getBoolean("networkTrafficColorful", false)
		val networkTrafficDLColor = Xprefs.getInt("networkTrafficDLColor", Color.GREEN)
		val networkTrafficULColor = Xprefs.getInt("networkTrafficULColor", Color.RED)
		val networkTrafficOpacity = Xprefs.getSliderInt("networkTrafficOpacity", 100)
		val networkTrafficInterval = Xprefs.getSliderInt("networkTrafficInterval", 1)
		val networkTrafficShowIcons = Xprefs.getBoolean("networkTrafficShowIcons", true)
		val networkTrafficShowInBits = Xprefs.getBoolean("networkTrafficShowInBits", false)

		if (networkOnSBEnabled) {
			networkTrafficPosition = Xprefs.getString("networkTrafficPosition", POSITION_RIGHT.toString())?.toIntOrNull() ?: POSITION_RIGHT
			if (networkTrafficPosition == POSITION_LEFT_EXTRA_LEVEL) {
				Xprefs.edit().putString("networkTrafficPosition", POSITION_LEFT.toString()).apply()
				networkTrafficPosition = POSITION_LEFT
			}

			val thresholdText = Xprefs.getString("networkTrafficThreshold", "10")

			val networkTrafficThreshold: Int = try {
				Math.round(java.lang.Float.parseFloat(thresholdText))
			} catch (ignored: Exception) {
				10
			}
			val networkTrafficShadow = if (networkTrafficColorful) {
				Xprefs.getString("networkTrafficShadow", "0")?.toIntOrNull() ?: 0
			} else {
				0
			}
			NetworkTraffic.setConstants(
				networkTrafficInterval,
				networkTrafficThreshold,
				networkTrafficMode,
				networkTrafficRXTop,
				networkTrafficColorful,
				networkTrafficDLColor,
				networkTrafficULColor,
				networkTrafficOpacity,
				networkTrafficShowIcons,
				networkTrafficShowInBits,
				networkTrafficShadow,
			)
			networkTrafficSB = NetworkTraffic.getInstance(mContext, true)
			networkTrafficSB!!.update()
		}
		placeNTSB()
		//endregion network settings

		//region clock settings
		clockPosition = Xprefs.getString("SBClockLoc", POSITION_LEFT.toString())?.toIntOrNull() ?: POSITION_LEFT
		if (clockPosition == POSITION_LEFT_EXTRA_LEVEL) {
			Xprefs.edit().putString("SBClockLoc", POSITION_LEFT.toString()).apply()
			clockPosition = POSITION_LEFT
		}

		mShowSeconds = Xprefs.getBoolean("SBCShowSeconds", false)
		mAmPmStyle = Xprefs.getString("SBCAmPmStyle", AM_PM_STYLE_GONE.toString())?.toIntOrNull() ?: AM_PM_STYLE_GONE

		mStringFormatBefore = Xprefs.getString("DateFormatBeforeSBC", "") ?: ""
		mStringFormatAfter = Xprefs.getString("DateFormatAfterSBC", "") ?: ""
		mBeforeSmall = Xprefs.getBoolean("BeforeSBCSmall", true)
		mAfterSmall = Xprefs.getBoolean("AfterSBCSmall", true)
		clockMultiRowStartOffset = Xprefs.getSliderInt("clockMultiRowStartOffset", 2)
		val sbcClockColorful = Xprefs.getBoolean("SBCClockColorful", false)
		clockTextEffect = if (sbcClockColorful) {
			Xprefs.getString("SBCClockTextEffect", "0")?.toIntOrNull() ?: 0
		} else {
			0
		}

		if (sbcClockColorful) {
			clockColor = Xprefs.getInt("SBCClockColor", Color.WHITE)
			mBeforeClockColor = Xprefs.getInt("SBCBeforeClockColor", Color.WHITE)
			mAfterClockColor = Xprefs.getInt("SBCAfterClockColor", Color.WHITE)
		} else {
			clockColor = null
			mBeforeClockColor = null
			mAfterClockColor = null
		}

		if ((mStringFormatBefore + mStringFormatAfter).trim().isEmpty()) {
			val SBCDayOfWeekMode = Xprefs.getString("SBCDayOfWeekMode", "0")?.toIntOrNull() ?: 0

			when (SBCDayOfWeekMode) {
				0 -> {
					mStringFormatAfter = ""
					mStringFormatBefore = ""
				}

				1 -> {
					mStringFormatBefore = "\$GEEE "
					mStringFormatAfter = ""
					mBeforeSmall = false
				}

				2 -> {
					mStringFormatBefore = "\$GEEE "
					mStringFormatAfter = ""
					mBeforeSmall = true
				}

				3 -> {
					mStringFormatBefore = ""
					mStringFormatAfter = " \$GEEE"
					mAfterSmall = false
				}

				4 -> {
					mStringFormatBefore = ""
					mStringFormatAfter = " \$GEEE"
					mAfterSmall = true
				}
			}
		}

		if (mContext != null && isJetpackClock) {
			try {
				val current = android.provider.Settings.Secure.getInt(mContext.contentResolver, "clock_seconds", 0)
				val desired = if (mShowSeconds) 1 else 0
				if (current != desired) {
					android.provider.Settings.Secure.putInt(mContext.contentResolver, "clock_seconds", desired)
				}
			} catch (t: Throwable) {
			}
		}

		try {
			placeClock()
			updateClock()
		} catch (ignored: Throwable) {
		}
		//endregion clock settings

		//region vo_data
		VolteIconEnabled = Xprefs.getBoolean("VolteIconEnabled", false)
		VowifiIconEnabled = Xprefs.getBoolean("VowifiIconEnabled", false)
		//endregion

		if (key.isNotEmpty()) {
			when (key[0]) {
				"statusbarPaddings", "statusbarHeightFactor" -> {
					updateStatusbarHeight()
					scheduleHeightsUpdate()
				}

				"noCutoutEnabled" -> {
					clearDimenCaches()
					updateStatusbarHeight()
					scheduleHeightsUpdate()
				}

				"QSFooterBuildNumberEnabled", "QSFooterBuildNumberText" -> updateQSFooterBuildNumber()

				"qsStatusbarPaddings" -> {
					updateShadeHeaderPadding()
					updateStatusbarHeight()
				}

				"NotificationIconLimit" -> applyNotificationIconLimit()

				"VolteIconEnabled", "VowifiIconEnabled" -> {
					if (VolteIconEnabled || VowifiIconEnabled) {
						initVoData()
					} else {
						removeVoDataCallback()
					}
				}
			}
		}

		// After a hot reload the pack has been reconstructed and its live view
		// references were restored, but the framework does not replay
		// `onViewAttached`. Re-running the idempotent view work here is what
		// makes a hot reload look like a fresh attach. The two row-layout keys
		// are the ordinary changes that used to restart SystemUI for the same
		// work; every other setting is applied by its own section above.
		val needsLiveReapply = key.isEmpty() ||
			(key.isNotEmpty() && (key[0] == "notificationAreaMultiRow" || key[0] == "multiRowClockBottom"))
		if (needsLiveReapply && mPhoneStatusbarView != null) {
			reapplyLiveConfiguration()
		}
	}

	/**
	 * Pushes every setting that lives in the status-bar view tree back onto
	 * the views. Everything here is written to be safe to run more than once:
	 * Canary uses a FrameLayout split container whose row order and spacing
	 * are updated in-place by [setHeights].
	 */
	private fun reapplyLiveConfiguration() {
		if (mPhoneStatusbarView == null) return

		setLeftSplitAreaMargins(mLeftVerticalSplitContainer)
		repositionOngoingChip()
		updateStatusbarHeight()

		applyAllIconLimits()
		applyNotificationIconLimit()

		try {
			placeClock()
			updateClock()
		} catch (ignored: Throwable) {
		}

		if (networkOnSBEnabled && networkTrafficSB == null) {
			networkTrafficSB = NetworkTraffic.getInstance(mContext, true)
		}
		placeNTSB()
		if (networkOnSBEnabled) {
			NetworkTraffic.getInstance(mContext, true)?.update()
		}

		if (BBarEnabled) {
			placeBatteryBar()
		}
		if (BatteryBarView.hasInstance()) {
			refreshBatteryBar(BatteryBarView.getInstance()!!)
		}

		if (VolteIconEnabled || VowifiIconEnabled) {
			initVoData()
		} else {
			removeVoDataCallback()
		}

		if (StatusbarAppSwitchIconEnabled) {
			if (mAppSwitchStatusbarIcon == null) initSwitchIcon()
			setSBIcon(APP_SWITCH_SLOT, mAppSwitchStatusbarIconHolder, mAppSwitchStatusbarIcon)
		} else {
			removeSBIconSlot(APP_SWITCH_SLOT)
		}

		updateQSFooterBuildNumber()
		mStatusBarContents?.let { applyStatusBarContentPadding(it) }
		updateShadeHeaderPadding()
		setHeights()
	}

	private fun captureBuildNumberInteractor(interactor: Any) {
		if (buildNumberInteractor != null) return
		val original = try {
			getObjectField(interactor, "buildText") as? String
		} catch (ignored: Throwable) {
			null
		} ?: return
		buildNumberInteractor = interactor
		originalBuildNumberText = original
		updateQSFooterBuildNumber()
	}

	private fun registerBuildNumberFormatCallback() {
		if (mBuildNumberFormatCallback != null) return
		val callback = object : FormattedStringCallback {
			override fun onRefreshNeeded() {
				runOnMainThread { updateQSFooterBuildNumber() }
			}
		}
		buildNumberStringFormatter.registerCallback(callback)
		mBuildNumberFormatCallback = callback
	}

	/**
	 * Updates `BuildNumberInteractor.buildText` with custom or default text.
	 *
	 * Notifying `Settings.Global.DEVELOPMENT_SETTINGS_ENABLED` signals SystemUI's
	 * `DevelopmentSettingRepository` to recompose immediately.
	 */
	private fun updateQSFooterBuildNumber() {
		val interactor = buildNumberInteractor ?: return
		val original = originalBuildNumberText ?: return
		val text = if (qsBuildNumberEnabled && qsBuildNumberText.isNotEmpty()) {
			buildNumberStringFormatter.formatString(qsBuildNumberText).toString()
		} else {
			original
		}
		try {
			setObjectField(interactor, "buildText", text)
			mContext.contentResolver.notifyChange(
				Settings.Global.getUriFor(Settings.Global.DEVELOPMENT_SETTINGS_ENABLED),
				null,
			)
		} catch (ignored: Throwable) {
		}
	}

	@SuppressLint("DiscouragedApi")
	private fun getIntegerResource(resourceName: String, defaultValue: Int): Int {
		try {
			return mContext.resources.getInteger(SystemUtils.resourceIdOf(resourceName, "integer"))
		} catch (ignored: Throwable) {
			return defaultValue
		}
	}

	private fun updateClock() {
		runOnMainThread {
			updateClockColor()
			if (isJetpackClock) {
				applyJetpackClockEffect()
				updateClockCompanionViews()
				scheduleCompanionTick(restart = true)
				return@runOnMainThread
			}
			try {
				callMethod(getObjectField(mClockView, "mCalendar"), "setTimeInMillis", System.currentTimeMillis())
				mClockView!!.text = callMethod(mClockView, "getSmallTime") as CharSequence
				mClockView!!.invalidate()
				mClockContainer?.invalidate()
			} catch (ignored: Throwable) {
			}
		}
	}

	@SuppressLint("DiscouragedApi")
	override fun onPackageLoaded(PRParam: XposedModuleInterface.PackageReadyParam) {
		StatusBarIconClass = ReflectedClass.of("com.android.internal.statusbar.StatusBarIcon")
		StatusBarIconHolderClass = ReflectedClass.ofIfPossible("com.android.systemui.statusbar.phone.StatusBarIconHolder")
		isLegacyStatusBar =
			ReflectedClass.ofIfPossible(
				"com.android.systemui.statusbar.pipeline.shared.ui.binder.HomeStatusBarIconBlockListBinder",
			).clazz !=
			null

		onPreferenceUpdated()
		val filter = IntentFilter()
		filter.addAction(Constants.ACTION_PROFILE_SWITCH_AVAILABLE)
		mContext.registerReceiver(mAppProfileSwitchReceiver, filter, Context.RECEIVER_EXPORTED)

		//region needed classes
		val ClockClass = ReflectedClass.of("com.android.systemui.statusbar.policy.Clock")
		val PhoneStatusBarViewClass = ReflectedClass.of("com.android.systemui.statusbar.phone.PhoneStatusBarView")
		val NotificationIconContainerClass = ReflectedClass.of(
			"com.android.systemui.statusbar.phone.NotificationIconContainer",
		)
		NotificationIconContainerClass.clazz?.let { nicCls ->
			nicMaxIconsField = findFieldInHierarchy(nicCls, "mMaxIcons")
			nicIsStaticLayoutField = findFieldInHierarchy(nicCls, "mIsStaticLayout")
			nicLogTagField = findFieldInHierarchy(nicCls, "mLogTag")
			nicUseIncreasedIconScaleField = findFieldInHierarchy(nicCls, "mUseIncreasedIconScale")
		}
		sbivGetIconScaleIncreasedMethod = ReflectedClass.ofIfPossible(
			"com.android.systemui.statusbar.StatusBarIconView",
		).clazz?.let { findMethodInHierarchy(it, "getIconScaleIncreased") }
		viewSetMeasuredDimensionMethod = findMethodInHierarchy(
			View::class.java,
			"setMeasuredDimension",
			Int::class.javaPrimitiveType!!,
			Int::class.javaPrimitiveType!!,
		)
		val TunerServiceImplClass = ReflectedClass.of("com.android.systemui.tuner.TunerServiceImpl")

		try {
			val AbstractComposeViewClass = ReflectedClass.of("androidx.compose.ui.platform.AbstractComposeView")
			AbstractComposeViewClass.before("disposeComposition").run { param ->
				if (shouldSuppressDispose(param.thisObject)) {
					param.setResult(null)
				}
			}
		} catch (ignored: Throwable) {
		}

		val ConnectivityCallbackHandlerClass = ReflectedClass.of(
			"com.android.systemui.statusbar.connectivity.CallbackHandler",
		)
		val NotificationIconContainerAlwaysOnDisplayViewModelClass = ReflectedClass.ofIfPossible(
			"com.android.systemui.statusbar.notification.icon.ui.viewmodel.NotificationIconContainerAlwaysOnDisplayViewModel",
		)
		val NotificationIconContainerStatusBarViewModelClass = ReflectedClass.ofIfPossible(
			"com.android.systemui.statusbar.notification.icon.ui.viewmodel.NotificationIconContainerStatusBarViewModel",
		)
		val NicViewBinderClass = ReflectedClass.ofIfPossible(
			"com.android.systemui.statusbar.notification.icon.ui.viewbinder.NotificationIconContainerViewBinder",
		)
		val NicViewBinderBind2Class = ReflectedClass.ofIfPossible(
			"com.android.systemui.statusbar.notification.icon.ui.viewbinder.NotificationIconContainerViewBinder\$bind\$2",
		)
		val NicViewBinderBind4Class = ReflectedClass.ofIfPossible(
			"com.android.systemui.statusbar.notification.icon.ui.viewbinder.NotificationIconContainerViewBinder\$bind\$4",
		)
		val PrivacyItemClass = ReflectedClass.of("com.android.systemui.privacy.PrivacyItem")
		val PhoneStatusBarViewControllerClass = ReflectedClass.of(
			"com.android.systemui.statusbar.phone.PhoneStatusBarViewController",
		)
		val KeyguardStateControllerImplClass = ReflectedClass.of(
			"com.android.systemui.statusbar.policy.KeyguardStateControllerImpl",
		)
		val StatusBarIconControllerImplClass = ReflectedClass.ofIfPossible(
			"com.android.systemui.statusbar.phone.ui.StatusBarIconControllerImpl",
		).let {
			if (it.clazz !=
				null
			) {
				it
			} else {
				ReflectedClass.ofIfPossible("com.android.systemui.statusbar.phone.StatusBarIconControllerImpl")
			}
		}
		val CommandQueueClass = ReflectedClass.ofIfPossible("com.android.systemui.statusbar.CommandQueue")
		val ShadeHeaderControllerClass = ReflectedClass.of("com.android.systemui.shade.ShadeHeaderController")
		val ActivityStarterImplClass = ReflectedClass.of("com.android.systemui.statusbar.phone.ActivityStarterImpl")
		//endregion

		KeyguardStateControllerImplClass
			.after("notifyKeyguardState")
			.run { param ->
				val mKeyguardUpdateMonitor = getObjectField(param.thisObject, "mKeyguardUpdateMonitor")
				val keyguardShowing = getObjectField(mKeyguardUpdateMonitor, "mKeyguardShowing") as Boolean
				for (c in clockVisibilityCallbacks) {
					try {
						c.OnVisibilityChanged(!keyguardShowing)
					} catch (ignored: Throwable) {
					}
				}
			}

		try {
			val isClockVisibleClass = ReflectedClass.ofIfPossible(
				"com.android.systemui.statusbar.pipeline.shared.ui.viewmodel.HomeStatusBarViewModelImpl\$isClockVisible\$1",
			)
			if (isClockVisibleClass.clazz != null) {
				isClockVisibleClass
					.after("invoke")
					.run { param ->
						val args = param.args
						if (args != null && args.size >= 3 && args[0] is Boolean) {
							val allowedByPolicy = args[0] as Boolean
							val isSuppressed = args[1] as? Boolean ?: false
							val disableFlags = asDisableFlagsVisibilityModel(args[1])
								?: asDisableFlagsVisibilityModel(args[2])
							if (disableFlags != null) {
								val isClockAllowed = getBooleanField(disableFlags, "isClockAllowed")
								val visible = allowedByPolicy && !isSuppressed && isClockAllowed
								if (visible != mStatusBarClockVisible) {
									mStatusBarClockVisible = visible
									runOnMainThread { updateClockCompanionViews() }
								}
							}
						}
					}
			}
		} catch (t: Throwable) {
			log(t)
		}

		CommandQueueClass
			.afterConstruction()
			.run { param ->
				mCommandQueue = param.thisObject
				if (!isLegacyStatusBar && (VolteIconEnabled || VowifiIconEnabled)) {
					initVoData()
				}
			}

		StatusBarIconControllerImplClass
			.afterConstruction()
			.run { param ->
				mStatusBarIconController = param.thisObject
				if (mCommandQueue == null) {
					for (arg in param.args) {
						if (arg != null && arg.javaClass.name.endsWith("CommandQueue")) {
							mCommandQueue = arg
							break
						}
					}
				}
				if (isLegacyStatusBar && (VolteIconEnabled || VowifiIconEnabled)) {
					initVoData()
				}
			}

		if (NotificationIconContainerAlwaysOnDisplayViewModelClass.clazz != null) {
			NotificationIconContainerAlwaysOnDisplayViewModelClass
				.afterConstruction()
				.run { param ->
					AODNIC = param.thisObject
					runCatching { setObjectField(AODNIC, "maxIcons", aodIconLimit) }
				}

			NotificationIconContainerStatusBarViewModelClass
				.afterConstruction()
				.run { param ->
					SBNIC = param.thisObject
					runCatching { setObjectField(SBNIC, "maxIcons", NotificationIconLimit) }
				}
		}

		NicViewBinderBind2Class
			.afterConstruction()
			.run { param ->
				val vm = param.args.getOrNull(2)
					?: runCatching { getObjectField(param.thisObject, "\$viewModel") }.getOrNull()
				if (vm != null) {
					SBNIC = vm
					runCatching { setObjectField(SBNIC, "maxIcons", NotificationIconLimit) }
				}
				val view = (param.args.getOrNull(1) as? View)
					?: runCatching { getObjectField(param.thisObject, "\$view") as? View }.getOrNull()
				if (view != null) {
					mNicView = WeakReference(view)
					setNicMaxIcons(view, NotificationIconLimit)
				}
			}

		NicViewBinderClass
			.before("bind")
			.run { param ->
				val aodVmClass = NotificationIconContainerAlwaysOnDisplayViewModelClass.clazz
				val vm = param.args.firstOrNull { isAodViewModel(it, aodVmClass) } ?: return@run
				val view = param.args.firstOrNull { it is View } as? View
				bindAodNic(vm, view)
			}

		NicViewBinderBind4Class
			.afterConstruction()
			.run { param ->
				val aodVmClass = NotificationIconContainerAlwaysOnDisplayViewModelClass.clazz
				val vm = param.args.getOrNull(3)?.takeIf { isAodViewModel(it, aodVmClass) }
					?: runCatching { getObjectField(param.thisObject, "\$viewModel") }
						.getOrNull()
						?.takeIf { isAodViewModel(it, aodVmClass) }
					?: param.args.firstOrNull { isAodViewModel(it, aodVmClass) }
					?: return@run
				val view = (param.args.getOrNull(4) as? View)
					?: runCatching { getObjectField(param.thisObject, "\$view") as? View }.getOrNull()
					?: (param.args.firstOrNull { it is View } as? View)
				bindAodNic(vm, view)
			}

		initSwitchIcon()

		TunerServiceImplClass
			.afterConstruction()
			.run { param ->
				mTunerService = param.thisObject
				val mObserver = getObjectField(param.thisObject, "mObserver")
				if (mObserver != null) {
					ReflectedClass.of(mObserver.javaClass)
						.after("onChange")
						.run { _ -> wifiVisibleChanged() }
				}
			}

		TunerServiceImplClass
			.after("addTunable")
			.run { param ->
				if (param.args[1]!!.javaClass == Array<String>::class.java &&
					Arrays.asList(*(param.args[1] as Array<*>)).contains(ICON_HIDE_LIST)
				) {
					wifiVisibleChanged()
				} else if (ICON_HIDE_LIST == param.args[1]) {
					wifiVisibleChanged()
				}
			}

		ConnectivityCallbackHandlerClass
			.after("setWifiIndicators")
			.run { param ->
				val wifiVisible = getBooleanField(getObjectField(param.args[0], "statusIcon"), "visible")
				if (wifiVisible != mWifiVisible) {
					mWifiVisible = wifiVisible
					if (CombineSignalIcons) {
						wifiVisibleChanged()
					}
					if (VolteIconEnabled || VowifiIconEnabled) {
						updateVoData(false)
					}
				}
			}

		PrivacyItemClass
			.before("hashCode")
			.run { param ->
				if (HidePrivacyChip) {
					setObjectField(param.thisObject, "paused", true)
				}
			}

		//region SB Padding
		PhoneStatusBarViewClass
			.afterConstruction()
			.run { param -> mPhoneStatusbarView = param.thisObject as FrameLayout }

		PhoneStatusBarViewClass
			.after("onFinishInflate")
			.run { param ->
				mPhoneStatusbarView = param.thisObject as FrameLayout
				scheduleHeightsUpdate()
			}

		PhoneStatusBarViewClass
			.after("onAttachedToWindow")
			.run { param ->
				mPhoneStatusbarView = param.thisObject as FrameLayout
				scheduleHeightsUpdate()
			}

		PhoneStatusBarViewClass
			.after("updateStatusBarHeight")
			.run {
				val sbContentsView = resolveStatusBarContents()
				applyStatusBarContentPadding(sbContentsView)
				applyStatusBarContainerLayout()
			}
		//endregion

		//region multi row statusbar
		NotificationIconContainerClass
			.before("onMeasure")
			.run { param ->
				when {
					param.thisObject === mNotificationIconContainer ||
						(mNotificationIconContainer == null && (param.thisObject as? View)?.id == notifIconsResId) -> {
						setNicMaxIcons(param.thisObject, NotificationIconLimit)
						setNicStaticLayout(param.thisObject, false)
					}
					isCustomAodIconLimit && isAodNicView(param.thisObject) -> {
						setNicMaxIcons(param.thisObject, aodIconLimit)
					}
				}
			}

		NotificationIconContainerClass
			.after("onMeasure")
			.run { param ->
				if (param.thisObject === mNotificationIconContainer) {
					setNicStaticLayout(param.thisObject, true)
				} else if (mNotificationIconContainer == null && (param.thisObject as? View)?.id == notifIconsResId) {
					mNotificationIconContainer = param.thisObject as? ViewGroup
					setNicStaticLayout(param.thisObject, true)
				} else if (isCustomAodIconLimit && aodIconLimit > 0 && isAodNicView(param.thisObject)) {
					val vg = param.thisObject as? ViewGroup ?: return@run
					val widthSpec = param.args.getOrNull(0) as? Int ?: return@run
					if (vg.childCount == 0 || View.MeasureSpec.getMode(widthSpec) == View.MeasureSpec.EXACTLY) {
						return@run
					}
					if (!getNicUseIncreasedScale(vg)) return@run
					val scaleMethod = sbivGetIconScaleIncreasedMethod ?: return@run
					val setDimenMethod = viewSetMeasuredDimensionMethod ?: return@run
					val scale = (0 until vg.childCount).firstNotNullOfOrNull { idx ->
						val child = vg.getChildAt(idx)
						if (child != null && child.javaClass.name.endsWith("StatusBarIconView")) {
							runCatching { scaleMethod.invoke(child) as? Float }.getOrNull()
						} else {
							null
						}
					} ?: 1f
					if (scale > 1f) {
						val padH = vg.paddingLeft + vg.paddingRight
						val contentW = (vg.measuredWidth - padH).coerceAtLeast(0)
						val scaledWidth = View.resolveSize(
							kotlin.math.ceil(contentW * scale).toInt() + padH,
							widthSpec,
						)
						if (scaledWidth > vg.measuredWidth) {
							runCatching { setDimenMethod.invoke(vg, scaledWidth, vg.measuredHeight) }
						}
					}
				}
			}

		NotificationIconContainerClass
			.before("onLayout")
			.run { param ->
				when {
					param.thisObject === mNotificationIconContainer -> {
						setNicMaxIcons(param.thisObject, NotificationIconLimit)
					}
					isCustomAodIconLimit && isAodNicView(param.thisObject) -> {
						setNicMaxIcons(param.thisObject, aodIconLimit)
					}
				}
			}

		NotificationIconContainerClass
			.before("isOverflowing")
			.run { param ->
				if (isCustomAodIconLimit && aodIconLimit > 0 && isAodNicView(param.thisObject)) {
					param.result = false
				}
			}

		NotificationIconContainerClass
			.before("setMaxIconsAmount")
			.run { param ->
				if (param.args.isEmpty()) return@run
				when {
					param.thisObject === mNotificationIconContainer -> param.args[0] = NotificationIconLimit
					isCustomAodIconLimit && isAodNicView(param.thisObject) -> param.args[0] = aodIconLimit
				}
			}

		NotificationIconContainerClass
			.after("setMaxIconsAmount")
			.run { param ->
				if (param.thisObject === mNotificationIconContainer) {
					scheduleHeightsUpdate()
				}
			}
		//endregion

		PhoneStatusBarViewClass
			.after("onApplyWindowInsets")
			.run { param ->
				val sbView = param.thisObject as? View ?: return@run
				val rotation = getDisplayRotation(sbView)
				if (rotation != lastStatusBarRotation) {
					lastStatusBarRotation = rotation
					if (hasAnyActiveOrAppliedPadding()) {
						sbView.findViewById<View>(SystemUtils.idOf("status_bar_contents"))?.let {
							mStatusBarContents = it
							applyStatusBarContentPadding(it)
						}
						updateShadeHeaderPadding()
					}
				}
			}

		PhoneStatusBarViewClass
			.after("onConfigurationChanged")
			.run { param ->
				clearDimenCaches()
				mPhoneStatusbarView = param.thisObject as? FrameLayout
				mPhoneStatusbarView?.post {
					try {
						placeNTSB()
					} catch (ignored: Throwable) {}
					try {
						placeClock()
					} catch (ignored: Throwable) {}
					try {
						repositionOngoingChip()
					} catch (ignored: Throwable) {}
					scheduleHeightsUpdate()
					if (hasAnyActiveOrAppliedPadding()) {
						resolveStatusBarContents()?.let { applyStatusBarContentPadding(it) }
						updateShadeHeaderPadding()
					}
				}
				mainHandler.postDelayed({
					if (BatteryBarView.hasInstance()) {
						BatteryBarView.getInstance()?.let { refreshBatteryBar(it) }
					}
				}, 2000L)
			}

		ActivityStarterImplClass
			.afterConstruction()
			.run { param ->
				if (mActivityStarter == null) {
					mActivityStarter = param.thisObject
				}
			}

		val clickListener = ClickListener()

		ShadeHeaderControllerClass
			.after("onInit")
			.run { param ->
				mShadeHeaderController = param.thisObject
				val mView = getObjectField(param.thisObject, "mView") as View
				mShadeHeaderView = mView
				applyShadeHeaderPaddingOnly(mView)

				mView.removeOnLayoutChangeListener(shadeHeaderLayoutListener)
				mView.addOnLayoutChangeListener(shadeHeaderLayoutListener)

				mView.findViewById<View>(SystemUtils.idOf("clock")).setOnClickListener(clickListener)
				mView.findViewById<View>(SystemUtils.idOf("clock")).setOnLongClickListener(clickListener)

				mView.findViewById<View>(SystemUtils.idOf("date")).setOnClickListener(clickListener)
				mView.findViewById<View>(SystemUtils.idOf("date")).setOnLongClickListener(clickListener)
			}

		// The Compose shade header draws its date and battery as plain content - add clicks when they are composed
		resolveComposeClickApi()
		hookComposeShadeHeaderPadding()
		hookComposeModifierClick(
			"com.android.systemui.shade.ui.composable.VariableDayDateKt",
			Pattern.compile("VariableDayDate.*"),
			"date",
		) { launchCalendar() }

		val hasComposeBatteryInfo = try {
			ReflectedClass.ofIfPossible(
				"com.android.systemui.shade.ui.composable.ShadeHeaderKt",
			).clazz?.declaredMethods?.any { it.name.startsWith("BatteryInfo") } == true
		} catch (t: Throwable) {
			false
		}
		if (hasComposeBatteryInfo) {
			hookComposeModifierClick(
				"com.android.systemui.shade.ui.composable.ShadeHeaderKt",
				Pattern.compile("BatteryInfo.*"),
				"battery",
			) { launchBatteryUsage() }
		} else {
			// legacy ShadeHeaderController hosts a ComposeView that renders the battery with BatteryWithEstimate.
			hookComposeModifierClick(
				"com.android.systemui.statusbar.pipeline.battery.ui.composable.BatteryWithEstimateKt",
				Pattern.compile("BatteryWithEstimate.*"),
				"battery",
			) { launchBatteryUsage() }
		}

		ShadeHeaderControllerClass
			.before("updateConstraintsForInsets")
			.run { param ->
				mShadeHeaderController = param.thisObject
				if (param.args.isNotEmpty() && param.args[0] is View) {
					val view = param.args[0] as View
					mShadeHeaderView = view
					applyShadeHeaderPaddingOnly(view)
				}
			}

		ShadeHeaderControllerClass
			.after(Pattern.compile("^updateVisibility(?:\\$\\d+)?$"))
			.run {
				if (mShadeHeaderView != null && mShadeHeaderView!!.visibility == View.VISIBLE) {
					applyShadeHeaderPaddingOnly(mShadeHeaderView)
				}
			}

		PhoneStatusBarViewControllerClass
			.after("onViewAttached")
			.run { param ->
				mClockView = mPhoneStatusbarView!!.findViewById(SystemUtils.idOf("clock"))
				updateClockColor()

				mPhoneStatusbarView!!.removeOnLayoutChangeListener(phoneBarLayoutListener)
				mPhoneStatusbarView!!.addOnLayoutChangeListener(phoneBarLayoutListener)
				applyPhoneStatusBarViewHeight()

				mStatusBarContents = mPhoneStatusbarView!!.findViewById(SystemUtils.idOf("status_bar_contents"))
				applyStatusBarContentPadding(mStatusBarContents)

				mStatusbarStartSide = mPhoneStatusbarView!!.findViewById(SystemUtils.idOf("status_bar_start_side_except_heads_up"))
				mStatusbarEndSide = mPhoneStatusbarView!!.findViewById(SystemUtils.idOf("status_bar_end_side_content"))
				attachChipHierarchyListeners()

				mSystemIconArea = mPhoneStatusbarView!!.findViewById(SystemUtils.idOf("statusIcons"))

				if (isJetpackClock) {
					mJetpackClockView = findDirectComposeView(mStatusbarStartSide)
					setupOngoingChipComposeView()
				}

				createCenterIconArea()
				makeLeftSplitArea()

				if (BBarEnabled) {
					placeBatteryBar()
				}

				if (VolteIconEnabled || VowifiIconEnabled) {
					initVoData()
				}

				if (networkOnSBEnabled) {
					networkTrafficSB = NetworkTraffic.getInstance(mContext, true)
					placeNTSB()
				}

				placeClock()
				setHeights()
			}

		val hasComposeClock = ReflectedClass.ofIfPossible("com.android.systemui.clock.ui.composable.ClockKt").clazz != null
		if (hasComposeClock) {
			try {
				val clockInteractorClass = ReflectedClass.of("com.android.systemui.clock.domain.interactor.ClockInteractor")
				clockInteractorClass.after("getClockTextFormatString").run { param ->
					val orig: String = param.getResult()
					val customFormat = orig.replace(Regex("(?<!H)H(?!H)"), "HH").trim()
					param.setResult(customFormat)
				}
			} catch (t: Throwable) {
				log("ClockInteractor not found, skipping Android 17 Compose hook.")
			}

			ReflectedClass.of("androidx.compose.ui.platform.ComposeView").after("setContent").run { param ->
				if (param.thisObject === mJetpackClockView) {
					setupOngoingChipComposeView()
					placeOngoingChip()
				}
			}

			ReflectedClass.ofIfPossible("com.android.systemui.statusbar.chips.ui.compose.OngoingActivityChipsKt")
				.before("OngoingActivityChips").run { param ->
					val composer = param.args.firstOrNull { it != null && it.javaClass.name.contains("Composer") }
					if (getHostComposeView(composer) === mJetpackClockView) param.setResult(null)
				}

			ReflectedClass.ofIfPossible("com.android.systemui.clock.ui.composable.ClockKt")
				.before(Pattern.compile("Clock.*")).run { param ->
					val composer = param.args.firstOrNull { it != null && it.javaClass.name.contains("Composer") }
					if (getHostComposeView(composer) === mOngoingChipComposeView) param.setResult(null)
				}
		}
		isJetpackClock = hasComposeClock
		ClockClass
			.before("getSmallTime")
			.run { param ->
				if (isJetpackClock) return@run
				setObjectField(param.thisObject, "mAmPmStyle", AM_PM_STYLE_GONE)
				setObjectField(param.thisObject, "mShowSeconds", mShowSeconds)
			}

		ClockClass
			.after("getSmallTime")
			.run { param ->
				if (param.thisObject != mClockView) return@run
				if (isJetpackClock) return@run

				val result = SpannableStringBuilder()
				result.append(getFormattedString(mStringFormatBefore, mBeforeSmall, mBeforeClockColor))
				val clockText = SpannableStringBuilder.valueOf(param.getResult<CharSequence>())
				if (clockColor != null) {
					clockText.setSpan(ForegroundColorSpan(clockColor!!), 0, clockText.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
				}
				result.append(clockText)
				if (mAmPmStyle != AM_PM_STYLE_GONE) {
					result.append(getFormattedString("\$Ga", mAmPmStyle == AM_PM_STYLE_SMALL, clockColor))
				}
				result.append(getFormattedString(mStringFormatAfter, mAfterSmall, mAfterClockColor))

				if (getAdditionalInstanceField(param.thisObject, "stringFormatCallBack") == null) {
					val callback = object : FormattedStringCallback {
						override fun onRefreshNeeded() {
							if (!mShowSeconds) updateClock()
						}
					}
					stringFormatter.registerCallback(callback)
					setAdditionalInstanceField(param.thisObject, "stringFormatCallBack", callback)
				}
				param.setResult(result)
			}

		ClockClass
			.after("onDarkChanged")
			.run { param ->
				if (param.thisObject != mClockView) return@run
				updateClockColor()
				if (BatteryBarView.hasInstance()) {
					refreshBatteryBar(BatteryBarView.getInstance()!!)
				}
			}

		val MobileIconsInteractorImplClass = ReflectedClass.of(
			"com.android.systemui.statusbar.pipeline.mobile.domain.interactor.MobileIconsInteractorImpl",
		)
		val ReadonlyStateFlowClass = ReflectedClass.of("kotlinx.coroutines.flow.ReadonlyStateFlow")

		MobileIconsInteractorImplClass
			.after("getMobileConnectionInteractorForSubId")
			.run { param ->
				if (HideRoamingState) {
					setObjectField(
						param.getResult<Any?>(),
						"isRoaming",
						ReadonlyStateFlowClass.clazz!!.constructors[0].newInstance(getStateFlowImplOf(false)),
					)
				}
			}

		//region QS footer build number
		registerBuildNumberFormatCallback()
		try {
			ReflectedClass.of("com.android.systemui.development.domain.interactor.BuildNumberInteractor")
				.after("<init>")
				.run { param ->
					param.thisObject?.let { captureBuildNumberInteractor(it) }
				}
		} catch (ignored: Throwable) {
		}

		// The interactor can be built before this pack installs its hooks
		// `onActivated` is the first method the view model runs when QS opens
		try {
			ReflectedClass.of("com.android.systemui.development.ui.viewmodel.BuildNumberViewModel")
				.before("onActivated")
				.run { param ->
					val interactor = try {
						getObjectField(param.thisObject, "buildNumberInteractor")
					} catch (ignored: Throwable) {
						null
					}
					interactor?.let { captureBuildNumberInteractor(it) }
				}
		} catch (ignored: Throwable) {
		}
		//endregion
	}

	private fun createCenterIconArea() {
		mCenteredIconArea = LinearLayout(mContext)
		val lp = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT)
		lp.gravity = Gravity.CENTER
		mCenteredIconArea!!.layoutParams = lp
		mPhoneStatusbarView!!.addView(mCenteredIconArea!!)
	}

	private val shadeHeaderLayoutListener =
		View.OnLayoutChangeListener { v, left, _, right, _, oldLeft, _, oldRight, _ ->
			if (!shouldUpdateShadeHeaderPadding()) return@OnLayoutChangeListener
			if ((mShadeHeaderCustomPaddingApplied && !isLandscapeStatusBar()) ||
				(right - left) != (oldRight - oldLeft) ||
				left != oldLeft
			) {
				applyShadeHeaderPaddingOnly(v)
			}
		}

	private val phoneBarLayoutListener =
		View.OnLayoutChangeListener { _, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom ->
			if (left != oldLeft || top != oldTop || right != oldRight || bottom != oldBottom) {
				scheduleHeightsUpdate()
			}
		}

	private val splitContainerLayoutListener =
		View.OnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
			if ((bottom - top) != (oldBottom - oldTop)) {
				scheduleHeightsUpdate()
			}
		}

	private fun updateClockColor() {
		mClockView?.let { clockView ->
			currentClockColor = clockView.textColors.defaultColor
			mBeforeClockView?.setTextColor(currentClockColor)
			mAfterClockView?.setTextColor(currentClockColor)
			if (!isJetpackClock) {
				applyClockTextEffect(clockView)
			}
		}
		applyClockTextEffect(mBeforeClockView)
		applyClockTextEffect(mAfterClockView)

		if (mClockView != null) {
			for (callback in mTextColorCallbacks) {
				callback.onTextColorChanged(currentClockColor)
			}
		}
	}

	private fun updateStatusbarHeight() {
		try {
			callMethod(mPhoneStatusbarView, "updateStatusBarHeight")
		} catch (ignored: Throwable) {
		}
	}

	private fun resolveDisplay(view: View?): Display? {
		runCatching { view?.display }.getOrNull()?.let { return it }
		runCatching { mPhoneStatusbarView?.display }.getOrNull()?.let { return it }
		runCatching {
			val dm = mContext.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
			dm?.getDisplay(Display.DEFAULT_DISPLAY)
		}.getOrNull()?.let { return it }
		return runCatching { (view?.context ?: mContext).display }.getOrNull()
	}

	private fun getDisplayRotation(view: View?): Int =
		runCatching { resolveDisplay(view)?.rotation }.getOrNull() ?: Surface.ROTATION_0

	private fun resolveCutoutSide(cutoutStart: Int, cutoutEnd: Int, rotation: Int, isRtl: Boolean): CutoutSide {
		if (cutoutStart > cutoutEnd) return CutoutSide.START
		if (cutoutEnd > cutoutStart) return CutoutSide.END
		if (cutoutStart == 0 && cutoutEnd == 0) return CutoutSide.NONE
		val onStart = if (isRtl) rotation == Surface.ROTATION_270 else rotation == Surface.ROTATION_90
		return if (onStart) CutoutSide.START else CutoutSide.END
	}

	private fun getDimensionPixelSize(view: View?, resName: String, defaultValue: Int): Int = try {
		(view?.resources ?: mContext.resources).getDimensionPixelSize(SystemUtils.dimenIdOf(resName))
	} catch (ignored: Throwable) {
		defaultValue
	}

	private fun getCutoutSafeInsets(view: View?): Pair<Int, Int> = try {
		val insetsCutout = (view?.rootWindowInsets ?: mPhoneStatusbarView?.rootWindowInsets)?.displayCutout
		val displayCutout = resolveDisplay(view)?.cutout
		val cutout = if (insetsCutout != null && (insetsCutout.safeInsetLeft > 0 || insetsCutout.safeInsetRight > 0)) {
			insetsCutout
		} else {
			displayCutout ?: insetsCutout
		}
		if (cutout != null) {
			val isRtl = (view?.layoutDirection ?: mContext.resources.configuration.layoutDirection) == View.LAYOUT_DIRECTION_RTL
			if (isRtl) {
				cutout.safeInsetRight to cutout.safeInsetLeft
			} else {
				cutout.safeInsetLeft to cutout.safeInsetRight
			}
		} else {
			0 to 0
		}
	} catch (ignored: Throwable) {
		0 to 0
	}

	private fun setPaddingRelativeIfChanged(view: View, start: Int, end: Int) {
		if (view.paddingStart != start || view.paddingEnd != end) {
			view.setPaddingRelative(start, view.paddingTop, end, view.paddingBottom)
		}
	}

	private fun computeStockSbFallback(view: View, cutoutStart: Int, cutoutEnd: Int): Pair<Int, Int> {
		val defaultStart = getDimensionPixelSize(view, "status_bar_padding_start", 0)
		val defaultEnd = getDimensionPixelSize(view, "status_bar_padding_end", 0)
		val parentPaddingStart = mPhoneStatusbarView?.paddingStart ?: 0
		val parentPaddingEnd = mPhoneStatusbarView?.paddingEnd ?: 0
		val stockStart = if (parentPaddingStart >= cutoutStart) {
			defaultStart
		} else {
			maxOf(cutoutStart - parentPaddingStart, defaultStart)
		}
		val stockEnd = if (parentPaddingEnd >= cutoutEnd) {
			defaultEnd
		} else {
			maxOf(cutoutEnd - parentPaddingEnd, defaultEnd)
		}
		return stockStart to stockEnd
	}

	private fun applyStatusBarContentPadding(sbContentsView: View?) {
		if (sbContentsView == null) return
		val landscape = isLandscapeStatusBar(sbContentsView)
		val hasCustomForOrientation = if (landscape) hasCustomLandscapeShadePadding() else hasCustomPortraitPadding()

		if (!hasCustomForOrientation) {
			if (!sbContentPaddingApplied) {
				// Leave stock padding (including rounded_corner_content_padding) completely untouched.
				if (landscape) {
					if (origSbLandscapeStart == null) {
						origSbLandscapeStart = sbContentsView.paddingStart
						origSbLandscapeEnd = sbContentsView.paddingEnd
					}
				} else {
					if (origSbPortraitStart == null) {
						origSbPortraitStart = sbContentsView.paddingStart
						origSbPortraitEnd = sbContentsView.paddingEnd
					}
				}
				return
			}

			val (cutoutStart, cutoutEnd) = getCutoutSafeInsets(sbContentsView)
			val fallback = computeStockSbFallback(sbContentsView, cutoutStart, cutoutEnd)
			val stockStart = (if (landscape) origSbLandscapeStart else origSbPortraitStart) ?: fallback.first
			val stockEnd = (if (landscape) origSbLandscapeEnd else origSbPortraitEnd) ?: fallback.second
			setPaddingRelativeIfChanged(sbContentsView, stockStart, stockEnd)
			sbContentPaddingApplied = false
			return
		}

		// Snapshot original stock padding before our first mutation in this orientation.
		if (landscape && origSbLandscapeStart == null) {
			origSbLandscapeStart = sbContentsView.paddingStart
			origSbLandscapeEnd = sbContentsView.paddingEnd
		} else if (!landscape && origSbPortraitStart == null) {
			origSbPortraitStart = sbContentsView.paddingStart
			origSbPortraitEnd = sbContentsView.paddingEnd
		}

		val screenWidth = sbContentsView.context.resources.displayMetrics.widthPixels
		val (cutoutStart, cutoutEnd) = getCutoutSafeInsets(sbContentsView)
		val (stockStart, stockEnd) = computeStockSbFallback(sbContentsView, cutoutStart, cutoutEnd)

		val paddingStart: Int
		val paddingEnd: Int
		if (landscape) {
			val rotation = getDisplayRotation(sbContentsView)
			val isRtl = sbContentsView.layoutDirection == View.LAYOUT_DIRECTION_RTL
			when (resolveCutoutSide(cutoutStart, cutoutEnd, rotation, isRtl)) {
				CutoutSide.START -> {
					paddingStart = stockStart
					paddingEnd = if (LandscapeSBPaddingEnd != PADDING_DEFAULT) {
						(LandscapeSBPaddingEnd * screenWidth / 100f).roundToInt()
					} else {
						stockEnd
					}
				}

				CutoutSide.END -> {
					paddingStart = if (LandscapeSBPaddingStart != PADDING_DEFAULT) {
						(LandscapeSBPaddingStart * screenWidth / 100f).roundToInt()
					} else {
						stockStart
					}
					paddingEnd = stockEnd
				}

				CutoutSide.NONE -> {
					paddingStart = if (LandscapeSBPaddingStart != PADDING_DEFAULT) {
						(LandscapeSBPaddingStart * screenWidth / 100f).roundToInt()
					} else {
						stockStart
					}
					paddingEnd = if (LandscapeSBPaddingEnd != PADDING_DEFAULT) {
						(LandscapeSBPaddingEnd * screenWidth / 100f).roundToInt()
					} else {
						stockEnd
					}
				}
			}
		} else {
			paddingStart = if (SBPaddingStart != PADDING_DEFAULT) {
				(SBPaddingStart * screenWidth / 100f).roundToInt()
			} else {
				stockStart
			}
			paddingEnd = if (SBPaddingEnd != PADDING_DEFAULT) {
				(SBPaddingEnd * screenWidth / 100f).roundToInt()
			} else {
				stockEnd
			}
		}

		setPaddingRelativeIfChanged(sbContentsView, paddingStart, paddingEnd)
		sbContentPaddingApplied = true
	}

	private fun hasCustomPortraitPadding(): Boolean =
		SBPaddingStart != PADDING_DEFAULT || SBPaddingEnd != PADDING_DEFAULT

	private fun hasCustomLandscapeShadePadding(): Boolean =
		LandscapeSBPaddingStart != PADDING_DEFAULT || LandscapeSBPaddingEnd != PADDING_DEFAULT

	private fun hasAnyActiveOrAppliedPadding(): Boolean =
		hasCustomPortraitPadding() ||
			hasCustomLandscapeShadePadding() ||
			sbContentPaddingApplied ||
			mShadeHeaderCustomPaddingApplied ||
			composeHeaderPaddingApplied

	private fun shouldUpdateShadeHeaderPadding(): Boolean =
		(isLandscapeStatusBar(mShadeHeaderView) && hasCustomLandscapeShadePadding()) || mShadeHeaderCustomPaddingApplied

	private fun getQsPanelPaddingPx(view: View): Int {
		if (cachedQsPanelPaddingPx < 0) {
			cachedQsPanelPaddingPx = getDimensionPixelSize(view, "qs_panel_padding", 0)
		}
		return cachedQsPanelPaddingPx
	}

	private fun clearDimenCaches() {
		cachedRawStatusBarHeightOrientation = -1
		cachedRawStatusBarHeightDensityDpi = -1
		cachedRawStatusBarHeightPx = 0
		cachedStatusBarIconSizePx = -1
		cachedQsPanelPaddingPx = -1
		cachedLargeScreenShadeHeaderLeftPaddingPx = -1
	}

	private fun applyShadeHeaderPaddingOnly(view: View?) {
		if (view == null) return
		val landscape = isLandscapeStatusBar(view)
		if (!landscape && !mShadeHeaderCustomPaddingApplied) {
			// Snapshot stock portrait padding before landscape ever overrides it.
			if (origShadePortraitStart == null) {
				origShadePortraitStart = view.paddingStart
				origShadePortraitEnd = view.paddingEnd
			}
			return
		}
		if (!shouldUpdateShadeHeaderPadding()) return

		try {
			val hasCustomPadding = hasCustomLandscapeShadePadding()
			if (!landscape) {
				if (mShadeHeaderCustomPaddingApplied) {
					val fallbackPortrait = getQsPanelPaddingPx(view)
					setPaddingRelativeIfChanged(
						view,
						origShadePortraitStart ?: fallbackPortrait,
						origShadePortraitEnd ?: fallbackPortrait,
					)
					mShadeHeaderCustomPaddingApplied = false
				}
				return
			}

			val (cutoutStart, cutoutEnd) = getCutoutSafeInsets(view)
			if (cachedLargeScreenShadeHeaderLeftPaddingPx < 0) {
				cachedLargeScreenShadeHeaderLeftPaddingPx =
					getDimensionPixelSize(view, "large_screen_shade_header_left_padding", 0)
			}
			val defaultLeft = maxOf(cutoutStart, cachedLargeScreenShadeHeaderLeftPaddingPx)
			val defaultRight = maxOf(cutoutEnd, getQsPanelPaddingPx(view))

			if (!hasCustomPadding) {
				if (mShadeHeaderCustomPaddingApplied) {
					setPaddingRelativeIfChanged(view, defaultLeft, defaultRight)
					mShadeHeaderCustomPaddingApplied = false
				}
				return
			}

			val screenWidth = view.context.resources.displayMetrics.widthPixels
			val rotation = getDisplayRotation(view)
			val isRtl = view.layoutDirection == View.LAYOUT_DIRECTION_RTL
			val cutoutSide = resolveCutoutSide(cutoutStart, cutoutEnd, rotation, isRtl)

			val paddingStart = if (cutoutSide == CutoutSide.START || LandscapeSBPaddingStart == PADDING_DEFAULT) {
				defaultLeft
			} else {
				(LandscapeSBPaddingStart * SHADE_HEADER_LANDSCAPE_MULTIPLIER * screenWidth / 100f).roundToInt()
			}
			val paddingEnd = if (cutoutSide == CutoutSide.END || LandscapeSBPaddingEnd == PADDING_DEFAULT) {
				defaultRight
			} else {
				(LandscapeSBPaddingEnd * SHADE_HEADER_LANDSCAPE_MULTIPLIER * screenWidth / 100f).roundToInt()
			}

			setPaddingRelativeIfChanged(view, paddingStart, paddingEnd)
			mShadeHeaderCustomPaddingApplied = true
		} catch (ignored: Throwable) {}
	}

	private fun updateShadeHeaderPadding() {
		bumpComposeHeaderPaddingVersion()
		val headerView = mShadeHeaderView ?: return
		headerView.post {
			try {
				val controller = mShadeHeaderController
				val insets = if (controller != null) {
					headerView.rootWindowInsets ?: mPhoneStatusbarView?.rootWindowInsets
						?: (getObjectField(controller, "lastInsets") as? WindowInsets)
				} else {
					null
				}
				if (controller != null && insets != null) {
					// ShadeHeaderController.before("updateConstraintsForInsets") invokes applyShadeHeaderPaddingOnly().
					callMethod(controller, "updateConstraintsForInsets", headerView, insets)
				} else {
					applyShadeHeaderPaddingOnly(headerView)
				}
				headerView.requestLayout()
				headerView.invalidate()
			} catch (ignored: Throwable) {}
		}
	}

	//region double row left area
	private fun shouldSuppressDispose(view: Any?): Boolean {
		val target = view as? View ?: return false
		return synchronized(reparentingViews) {
			(reparentingViews[target] ?: 0) > 0
		}
	}

	private fun withoutDisposingComposition(targetView: View?, block: () -> Unit) {
		if (targetView == null) {
			block()
			return
		}
		synchronized(reparentingViews) {
			reparentingViews[targetView] = (reparentingViews[targetView] ?: 0) + 1
		}
		try {
			block()
		} finally {
			synchronized(reparentingViews) {
				val next = (reparentingViews[targetView] ?: 1) - 1
				if (next <= 0) {
					reparentingViews.remove(targetView)
				} else {
					reparentingViews[targetView] = next
				}
			}
		}
	}

	private fun resolveStatusBarContents(): View? =
		mStatusBarContents
			?: mPhoneStatusbarView?.findViewById<View>(SystemUtils.idOf("status_bar_contents"))?.also {
				mStatusBarContents = it
			}

	@SuppressLint("DiscouragedApi")
	private fun makeLeftSplitArea() {
		val sbView = mPhoneStatusbarView ?: return
		val nic = sbView.findViewById<ViewGroup>(SystemUtils.idOf("notificationIcons")) ?: return
		mNotificationIconContainer = nic

		val notifContainer = LinearLayout(mContext).apply {
			isBaselineAligned = false
			gravity = Gravity.CENTER_VERTICAL
			clipChildren = false
		}
		mNotificationContainerContainer = notifContainer

		val splitContainer = mLeftVerticalSplitContainer?.also { existing ->
			existing.removeAllViews()
			(existing.parent as? ViewGroup)?.removeView(existing)
		} ?: FrameLayout(mContext).apply {
			clipChildren = false
		}.also { mLeftVerticalSplitContainer = it }

		splitContainer.layoutTransition = null
		val parent = nic.parent as? ViewGroup ?: return
		val originalParams = nic.layoutParams
		val lp: ViewGroup.LayoutParams = when {
			parent is LinearLayout -> (originalParams as? LinearLayout.LayoutParams)?.let { LinearLayout.LayoutParams(it) }
				?: LinearLayout.LayoutParams(originalParams)

			parent is FrameLayout -> (originalParams as? FrameLayout.LayoutParams)?.let { FrameLayout.LayoutParams(it) }
				?: FrameLayout.LayoutParams(originalParams)

			originalParams is ViewGroup.MarginLayoutParams -> ViewGroup.MarginLayoutParams(originalParams)

			else -> ViewGroup.LayoutParams(originalParams)
		}
		lp.height = ViewGroup.LayoutParams.MATCH_PARENT
		if (lp is ViewGroup.MarginLayoutParams) {
			setLeftSplitAreaMargins(lp)
		}

		splitContainer.layoutParams = lp
		splitContainer.removeOnLayoutChangeListener(splitContainerLayoutListener)
		splitContainer.addOnLayoutChangeListener(splitContainerLayoutListener)

		val extraRow = ShyLinearLayout(mContext).apply {
			isBaselineAligned = false
			gravity = Gravity.CENTER_VERTICAL
			clipChildren = false
		}
		mLeftExtraRowContainer = extraRow
		splitContainer.addView(
			extraRow,
			0,
			FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
		)

		mNotificationIconArea = parent
		parent.clipChildren = false
		parent.clipToPadding = false

		parent.addView(splitContainer, parent.indexOfChild(nic))
		parent.removeView(nic)
		splitContainer.addView(
			notifContainer,
			FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
		)

		repositionOngoingChip()

		notifContainer.addView(nic)
		(nic.layoutParams as? LinearLayout.LayoutParams)?.let { nicLp ->
			nicLp.weight = 100f
			nicLp.gravity = Gravity.CENTER_VERTICAL
			nic.layoutParams = nicLp
		}
		applyNotificationIconLimit()
		attachNotificationHierarchyListener()
		applyStatusBarContainerLayout()
	}

	/**
	 * Re-registers the notification-container observer against the current
	 * pack instance.
	 */
	private fun attachNotificationHierarchyListener() {
		val icons = mNotificationIconContainer ?: return
		icons.setOnHierarchyChangeListener(object : ViewGroup.OnHierarchyChangeListener {
			override fun onChildViewAdded(parent: View, child: View) {
				scheduleHeightsUpdate()
			}

			override fun onChildViewRemoved(parent: View, child: View) {
				scheduleHeightsUpdate()
			}
		})
	}

	/**
	 * Re-registers the start-side ongoing-chip observer against the current
	 * pack instance so hot-reloaded instances don't leave retired closures attached.
	 */
	private fun attachChipHierarchyListeners() {
		val chipAndNotifContainer = mPhoneStatusbarView?.findViewById<ViewGroup?>(
			SystemUtils.idOf("start_side_notif_and_chip_container"),
		)
		if (isJetpackClock) {
			mStatusbarStartSide?.setOnHierarchyChangeListener(null)
			chipAndNotifContainer?.setOnHierarchyChangeListener(null)
			return
		}
		val chipHierarchyListener = object : ViewGroup.OnHierarchyChangeListener {
			override fun onChildViewAdded(parent: View, child: View?) {
				if (isNotificationMultiRowActive() && child != null && child !== mClockView &&
					child !== mJetpackClockView && child !== mOngoingChipComposeView &&
					child.javaClass.name.endsWith("ComposeView")
				) {
					mOngoingChipComposeView = child
					repositionOngoingChip()
					scheduleHeightsUpdate()
				}
			}

			override fun onChildViewRemoved(parent: View, child: View?) {
			}
		}
		mStatusbarStartSide?.setOnHierarchyChangeListener(chipHierarchyListener)
		chipAndNotifContainer?.setOnHierarchyChangeListener(chipHierarchyListener)
	}

	private val ongoingChipLayoutListener = View.OnLayoutChangeListener { _, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom ->
		if ((right - left) != (oldRight - oldLeft) || (bottom - top) != (oldBottom - oldTop)) {
			scheduleHeightsUpdate()
		}
	}

	private fun repositionOngoingChip() {
		if (isJetpackClock) {
			placeOngoingChip()
			return
		}
		val notifContainer = mNotificationContainerContainer ?: return
		if (!isNotificationMultiRowActive()) {
			val chip = mOngoingChipComposeView ?: return
			val originalParent = origChipParent?.get()
			if (chip.parent === notifContainer && originalParent != null && originalParent !== notifContainer) {
				withoutDisposingComposition(chip) {
					reAddView(originalParent, chip, origChipIndex.coerceAtMost(originalParent.childCount))
				}
			}
			return
		}
		if ((mOngoingChipComposeView == null || mOngoingChipComposeView?.parent == null) && mPhoneStatusbarView != null) {
			mOngoingChipComposeView =
				findNestedComposeView(mPhoneStatusbarView!!.findViewById(SystemUtils.idOf("status_bar_start_side_except_heads_up")))
		}
		val chip = mOngoingChipComposeView ?: return
		if (chip.parent !== notifContainer) {
			(chip.parent as? ViewGroup)?.let { prevParent ->
				if (origChipParent?.get() == null) {
					origChipParent = WeakReference(prevParent)
					origChipIndex = prevParent.indexOfChild(chip).coerceAtLeast(0)
				}
			}
			withoutDisposingComposition(chip) {
				reAddView(notifContainer, chip, 0)
			}
		}
		chip.removeOnLayoutChangeListener(ongoingChipLayoutListener)
		chip.addOnLayoutChangeListener(ongoingChipLayoutListener)
	}

	/** Direct-child ComposeView lookup used to find SystemUI's Jetpack Compose clock host. */
	private fun findDirectComposeView(parent: ViewGroup?): View? {
		if (parent == null) return null
		for (i in 0 until parent.childCount) {
			val child = parent.getChildAt(i) ?: continue
			if (child !== mClockView && child !== mJetpackClockView && child !== mOngoingChipComposeView &&
				child.javaClass.name.endsWith("ComposeView")
			) {
				return child
			}
		}
		return null
	}

	/** Recursive ComposeView lookup used to locate dynamically attached non-Jetpack ongoing chips. */
	private fun findNestedComposeView(parent: ViewGroup?): View? {
		findDirectComposeView(parent)?.let { return it }
		if (parent == null) return null
		for (i in 0 until parent.childCount) {
			val child = parent.getChildAt(i)
			if (child is ViewGroup &&
				child !== mLeftVerticalSplitContainer &&
				child !== mNotificationContainerContainer &&
				child !== mLeftExtraRowContainer &&
				child !== mClockContainer
			) {
				findNestedComposeView(child)?.let { return it }
			}
		}
		return null
	}

	private fun isNotificationMultiRowActive(): Boolean = notificationAreaMultiRow && !isLandscapeStatusBar()

	private fun isLandscapeStatusBar(refView: View? = null): Boolean {
		val res = refView?.resources ?: mPhoneStatusbarView?.resources ?: mContext.resources
		return res.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
	}

	private fun setLeftSplitAreaMargins(layoutParams: ViewGroup.MarginLayoutParams) {
		if (isNotificationMultiRowActive() || isLandscapeStatusBar()) {
			layoutParams.topMargin = 0
			layoutParams.bottomMargin = 0
		} else {
			val margin = ResourceTools.dpToPx(mContext, 4)
			layoutParams.topMargin = margin
			layoutParams.bottomMargin = margin
		}
	}

	private fun setLeftSplitAreaMargins(view: View?) {
		val layoutParams = view?.layoutParams as? ViewGroup.MarginLayoutParams ?: return
		val oldTop = layoutParams.topMargin
		val oldBottom = layoutParams.bottomMargin
		setLeftSplitAreaMargins(layoutParams)
		if (layoutParams.topMargin != oldTop || layoutParams.bottomMargin != oldBottom) {
			view.layoutParams = layoutParams
		}
	}

	private fun updateSplitRowLayout(view: View, gravity: Int, bottomMargin: Int, height: Int) {
		val lp = view.layoutParams as? FrameLayout.LayoutParams ?: return
		if (lp.gravity != gravity || lp.bottomMargin != bottomMargin || lp.topMargin != 0 || lp.height != height) {
			lp.gravity = gravity
			lp.bottomMargin = bottomMargin
			lp.topMargin = 0
			lp.height = height
			view.layoutParams = lp
		}
	}

	private fun setHeights() {
		if (mPhoneStatusbarView == null) return
		val notifContainer = mNotificationContainerContainer ?: return
		val extraRow = mLeftExtraRowContainer ?: return
		val nic = mNotificationIconContainer ?: return

		val targetPhoneHeight = getPhoneStatusBarHeight()
		val topInset = getStatusBarContentTopInset()
		val statusbarHeight = maxOf(0, targetPhoneHeight - getStatusBarContentsTopPadding() - topInset)
		if (statusbarHeight <= 0) return

		applyStatusBarContainerLayout(targetPhoneHeight, statusbarHeight, topInset)

		val splitHeight = maxOf(1, statusbarHeight / 2)
		val hasExtraRow = extraRow.visibility == View.VISIBLE
		var hasNotificationRowContent = nic.visibility == View.VISIBLE && nic.childCount > 0
		for (i in 0 until notifContainer.childCount) {
			if (hasNotificationRowContent) break
			val child = notifContainer.getChildAt(i)
			hasNotificationRowContent = child !== nic &&
				child.visibility == View.VISIBLE &&
				maxOf(child.width, child.measuredWidth) > 0 &&
				maxOf(child.height, child.measuredHeight) > 0
		}
		val splitRows = isNotificationMultiRowActive() && hasExtraRow && hasNotificationRowContent

		val halfSpacing = maxOf(1, ResourceTools.dpToPx(mContext, 1))
		val defaultRowHeight = ResourceTools.dpToPx(mContext, 20)
		var iconSize = cachedStatusBarIconSizePx
		if (iconSize < 0) {
			iconSize = getDimensionPixelSize(nic, "status_bar_icon_size", 0).let {
				if (it > 0) it else getAndroidDimensionPixelSize(mContext, "status_bar_icon_size", defaultRowHeight)
			}
			cachedStatusBarIconSizePx = iconSize
		}
		val activeClockHeight = (if (isJetpackClock) mJetpackClockView else mClockView)?.measuredHeight ?: 0
		val maxRowHeight = maxOf(1, splitHeight - halfSpacing)
		val useCompactClockRow = isJetpackClock && !multiRowClockBottom
		val clockRowHeight = if (useCompactClockRow) {
			minOf(maxRowHeight, ResourceTools.dpToPx(mContext, 22))
		} else {
			minOf(maxRowHeight, maxOf(iconSize, defaultRowHeight, activeClockHeight))
		}
		val clockBottomOffset = if (useCompactClockRow) ResourceTools.dpToPx(mContext, 2) else 0

		val topRowContainer = if (!multiRowClockBottom) extraRow else notifContainer
		val bottomRowContainer = if (!multiRowClockBottom) notifContainer else extraRow
		val topRowHeight = if (!multiRowClockBottom) {
			clockRowHeight
		} else {
			minOf(maxRowHeight, maxOf(iconSize, defaultRowHeight))
		}

		if (splitRows) {
			updateSplitRowLayout(
				topRowContainer,
				Gravity.BOTTOM or Gravity.START,
				maxOf(0, splitHeight + halfSpacing - clockBottomOffset),
				topRowHeight,
			)
			updateSplitRowLayout(bottomRowContainer, Gravity.BOTTOM or Gravity.START, 0, splitHeight)
		} else {
			updateSplitRowLayout(extraRow, Gravity.CENTER_VERTICAL, 0, ViewGroup.LayoutParams.MATCH_PARENT)
			updateSplitRowLayout(notifContainer, Gravity.CENTER_VERTICAL, 0, ViewGroup.LayoutParams.MATCH_PARENT)
		}

		// Keep empty notification row INVISIBLE (not GONE) so child ongoing chips continue measuring.
		val notificationVisibility = if (hasNotificationRowContent) View.VISIBLE else View.INVISIBLE
		if (notifContainer.visibility != notificationVisibility) {
			notifContainer.visibility = notificationVisibility
		}
		applyBounds(nic, ViewGroup.LayoutParams.MATCH_PARENT)
		if (networkOnSBEnabled && networkTrafficSB != null) {
			val trafficHeight = if (networkTrafficPosition == POSITION_LEFT && splitRows) clockRowHeight else statusbarHeight
			applyBounds(networkTrafficSB, trafficHeight)
		}
	}

	private fun getPhoneStatusBarHeight(): Int {
		var height = if (isLandscapeStatusBar()) {
			getTargetPhoneStatusBarHeight()
		} else {
			maxOf(getTargetPhoneStatusBarHeight(), getStatusBarInsetsHeight())
		}
		if (height <= 0) {
			height = maxOf(getViewHeight(mPhoneStatusbarView), getViewHeight(resolveStatusBarContents()))
		}
		return height
	}

	private fun getStatusBarInsetsHeight(): Int = try {
		mPhoneStatusbarView?.rootWindowInsets
			?.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars())
			?.top ?: 0
	} catch (ignored: Throwable) {
		0
	}

	private fun getTargetPhoneStatusBarHeight(): Int = try {
		val context = mPhoneStatusbarView?.context ?: mContext
		val landscape = isLandscapeStatusBar(mPhoneStatusbarView)
		val targetOrientation = if (landscape) {
			Configuration.ORIENTATION_LANDSCAPE
		} else {
			Configuration.ORIENTATION_PORTRAIT
		}
		val densityDpi = context.resources.configuration.densityDpi
		val baseHeight = if (cachedRawStatusBarHeightOrientation == targetOrientation &&
			cachedRawStatusBarHeightDensityDpi == densityDpi &&
			cachedRawStatusBarHeightPx > 0
		) {
			cachedRawStatusBarHeightPx
		} else {
			val config = Configuration(context.resources.configuration)
			config.orientation = targetOrientation
			val orientationContext = context.createConfigurationContext(config)
			var height = getAndroidDimensionPixelSize(
				orientationContext,
				if (landscape) "status_bar_height_landscape" else "status_bar_height_portrait",
				0,
			)
			if (height <= 0) {
				height = getAndroidDimensionPixelSize(orientationContext, "status_bar_height", 0)
			}
			if (height > 0) {
				cachedRawStatusBarHeightOrientation = targetOrientation
				cachedRawStatusBarHeightDensityDpi = densityDpi
				cachedRawStatusBarHeightPx = height
			}
			height
		}
		if (landscape) baseHeight else (baseHeight * statusbarHeightFactor / 100f).roundToInt()
	} catch (ignored: Throwable) {
		0
	}

	private fun getViewHeight(view: View?): Int {
		if (view == null) return 0
		var height = view.height
		if (height <= 0) {
			height = view.measuredHeight
		}
		if (height <= 0 && view.layoutParams != null && view.layoutParams.height > 0) {
			height = view.layoutParams.height
		}
		return height
	}

	private fun getStatusBarContentsTopPadding(): Int {
		resolveStatusBarContents()?.let { return it.paddingTop }
		return try {
			mContext.resources.getDimensionPixelSize(SystemUtils.dimenIdOf("status_bar_padding_top"))
		} catch (ignored: Throwable) {
			0
		}
	}

	private fun getStatusBarContentTopInset(): Int {
		if (!noCutoutEnabled) return 0
		if (isNotificationMultiRowActive() || isLandscapeStatusBar()) return 0
		return ResourceTools.dpToPx(mContext, 6)
	}

	@SuppressLint("DiscouragedApi")
	private fun getAndroidDimensionPixelSize(context: Context, resourceName: String, defaultValue: Int): Int = try {
		val resId = context.resources.getIdentifier(resourceName, "dimen", "android")
		if (resId == 0) defaultValue else context.resources.getDimensionPixelSize(resId)
	} catch (ignored: Throwable) {
		defaultValue
	}

	private fun applyStatusBarContainerLayout(
		targetPhoneHeight: Int = getPhoneStatusBarHeight(),
		contentHeight: Int = maxOf(0, targetPhoneHeight - getStatusBarContentsTopPadding() - getStatusBarContentTopInset()),
		topInset: Int = getStatusBarContentTopInset(),
	) {
		applyPhoneStatusBarViewHeight(targetPhoneHeight)
		applyBounds(resolveStatusBarContents(), ViewGroup.LayoutParams.MATCH_PARENT, unclip = true)
		applyBounds(mStatusbarStartSide, ViewGroup.LayoutParams.MATCH_PARENT, unclip = true)
		setStatusBarTranslationY(mStatusbarStartSide, topInset.toFloat())
		applyBounds(mNotificationIconArea, ViewGroup.LayoutParams.MATCH_PARENT, unclip = true)
		applyBounds(mStatusbarStartSide?.parent as? View, ViewGroup.LayoutParams.MATCH_PARENT, unclip = true)

		applyBounds(
			mCenteredIconArea,
			contentHeight,
			zeroMargins = true,
			unclip = true,
			verticalGravity = Gravity.CENTER_VERTICAL,
		)
		setStatusBarTranslationY(mCenteredIconArea, topInset.toFloat())

		// Keep system_icons at MATCH_PARENT so it never fights FlexStatusIconContainer (MultiStatusbarRows).
		val systemIconParent = mSystemIconArea?.parent as? View
		if (systemIconParent != null && systemIconParent.visibility != View.GONE) {
			applyBounds(
				systemIconParent,
				ViewGroup.LayoutParams.MATCH_PARENT,
				zeroMargins = true,
				unclip = true,
				verticalGravity = Gravity.CENTER_VERTICAL,
			)
			setStatusBarTranslationY(systemIconParent, topInset.toFloat())
			applyBounds(mSystemIconArea, ViewGroup.LayoutParams.MATCH_PARENT, zeroMargins = true, verticalGravity = Gravity.CENTER_VERTICAL)
			setStatusBarTranslationY(mSystemIconArea, 0f)
		} else if (mStatusbarEndSide != null) {
			applyBounds(mStatusbarEndSide, ViewGroup.LayoutParams.MATCH_PARENT, unclip = true)
			setStatusBarTranslationY(mStatusbarEndSide, topInset.toFloat())
		} else if (mSystemIconArea != null) {
			applyBounds(mSystemIconArea, ViewGroup.LayoutParams.MATCH_PARENT, zeroMargins = true, unclip = true, verticalGravity = Gravity.CENTER_VERTICAL)
			setStatusBarTranslationY(mSystemIconArea, topInset.toFloat())
		}

		mLeftVerticalSplitContainer?.let { split ->
			setLeftSplitAreaMargins(split)
			var leftContentHeight = contentHeight
			(split.layoutParams as? ViewGroup.MarginLayoutParams)?.let { lp ->
				leftContentHeight -= lp.topMargin + lp.bottomMargin
			}
			applyBounds(split, maxOf(1, leftContentHeight))
			setStatusBarTranslationY(split, topInset.toFloat())
		}

		setVerticalGravity(mLeftExtraRowContainer, Gravity.CENTER_VERTICAL)
		setVerticalGravity(mNotificationContainerContainer, Gravity.CENTER_VERTICAL)
		setVerticalGravity(mSystemIconArea, Gravity.CENTER_VERTICAL)

		mClockView?.let { cv ->
			val updatedGravity = mergeVerticalGravity(cv.gravity, Gravity.CENTER_VERTICAL)
			if (cv.gravity != updatedGravity) cv.gravity = updatedGravity
			setVerticalGravity(cv, Gravity.CENTER_VERTICAL)
		}
		mJetpackClockView?.let { setVerticalGravity(it, Gravity.CENTER_VERTICAL) }
		mClockContainer?.let { setVerticalGravity(it, Gravity.CENTER_VERTICAL) }
	}

	private fun setStatusBarTranslationY(view: View?, translationY: Float) {
		if (view != null && view.translationY != translationY) {
			view.translationY = translationY
		}
	}

	private fun applyPhoneStatusBarViewHeight(targetHeight: Int = getPhoneStatusBarHeight()) {
		val bar = mPhoneStatusbarView ?: return
		if (targetHeight <= 0) return

		applyBounds(bar, targetHeight)
		val needsCustom = statusbarHeightFactor != 100 || isNotificationMultiRowActive()
		if (needsCustom || mLastAppliedStatusBarHeight > 0) {
			applyStatusBarAncestorHeights(targetHeight, mLastAppliedStatusBarHeight)
			mLastAppliedStatusBarHeight = if (needsCustom) targetHeight else 0
		}
	}

	private fun applyStatusBarAncestorHeights(targetHeight: Int, previousHeight: Int) {
		val rootView = mPhoneStatusbarView?.rootView ?: return
		var parent: Any? = mPhoneStatusbarView?.parent
		while (parent is View && parent !== rootView) {
			val layoutParams = parent.layoutParams
			val parentHeight = parent.height
			val ownsPreviousHeight = previousHeight > 0 &&
				(parentHeight == previousHeight || (layoutParams != null && layoutParams.height == previousHeight))
			if (parentHeight > 0 && (parentHeight < targetHeight || ownsPreviousHeight)) {
				applyBounds(parent, targetHeight)
			}
			if (parent is ViewGroup) {
				if (parent.clipChildren) parent.clipChildren = false
				if (parent.clipToPadding) parent.clipToPadding = false
			}
			parent = parent.parent
		}
	}

	private fun applyBounds(
		view: View?,
		height: Int,
		zeroMargins: Boolean = false,
		unclip: Boolean = false,
		verticalGravity: Int? = null,
	) {
		if (view == null || height == 0 || height < ViewGroup.LayoutParams.WRAP_CONTENT) return
		val lp = view.layoutParams ?: return
		var changed = false
		if (lp.height != height) {
			lp.height = height
			changed = true
		}
		if (zeroMargins && lp is ViewGroup.MarginLayoutParams) {
			if (lp.topMargin != 0) {
				lp.topMargin = 0
				changed = true
			}
			if (lp.bottomMargin != 0) {
				lp.bottomMargin = 0
				changed = true
			}
		}
		if (verticalGravity != null) {
			if (lp is LinearLayout.LayoutParams) {
				val updated = mergeVerticalGravity(lp.gravity, verticalGravity)
				if (lp.gravity != updated) {
					lp.gravity = updated
					changed = true
				}
			} else if (lp is FrameLayout.LayoutParams) {
				val updated = mergeVerticalGravity(lp.gravity, verticalGravity)
				if (lp.gravity != updated) {
					lp.gravity = updated
					changed = true
				}
			}
		}
		if (changed) {
			view.layoutParams = lp
		}
		if (unclip && view is ViewGroup) {
			if (view.clipChildren) view.clipChildren = false
			if (view.clipToPadding) view.clipToPadding = false
		}
	}

	private fun setVerticalGravity(view: View?, verticalGravity: Int) {
		if (view == null) return
		if (view is LinearLayout) {
			val updated = mergeVerticalGravity(view.gravity, verticalGravity)
			if (view.gravity != updated) view.gravity = updated
		}
		val lp = view.layoutParams ?: return
		if (lp is LinearLayout.LayoutParams) {
			val updated = mergeVerticalGravity(lp.gravity, verticalGravity)
			if (lp.gravity != updated) {
				lp.gravity = updated
				view.layoutParams = lp
			}
		} else if (lp is FrameLayout.LayoutParams) {
			val updated = mergeVerticalGravity(lp.gravity, verticalGravity)
			if (lp.gravity != updated) {
				lp.gravity = updated
				view.layoutParams = lp
			}
		}
	}

	private fun mergeVerticalGravity(originalGravity: Int, verticalGravity: Int): Int {
		val base = if (originalGravity < 0) 0 else originalGravity
		return (base and Gravity.VERTICAL_GRAVITY_MASK.inv()) or verticalGravity
	}

	private fun findFieldInHierarchy(clazz: Class<*>?, name: String): Field? {
		var cls = clazz
		while (cls != null && cls != Any::class.java) {
			runCatching { cls.getDeclaredField(name) }.getOrNull()?.let { f ->
				f.isAccessible = true
				return f
			}
			cls = cls.superclass
		}
		return null
	}

	private fun findMethodInHierarchy(clazz: Class<*>?, name: String, vararg params: Class<*>): Method? {
		var cls = clazz
		while (cls != null) {
			runCatching { cls.getDeclaredMethod(name, *params) }.getOrNull()?.let { m ->
				m.isAccessible = true
				return m
			}
			cls = cls.superclass
		}
		return null
	}

	private fun setNicMaxIcons(target: Any?, value: Int) {
		val targetObj = target ?: return
		nicMaxIconsField?.let { runCatching { it.setInt(targetObj, value) } }
	}

	private fun setNicStaticLayout(target: Any?, value: Boolean) {
		val targetObj = target ?: return
		nicIsStaticLayoutField?.let { runCatching { it.setBoolean(targetObj, value) } }
	}

	private fun getNicLogTag(target: Any?): String? {
		val targetObj = target ?: return null
		return nicLogTagField?.let { runCatching { it.get(targetObj) as? String }.getOrNull() }
	}

	private fun getNicUseIncreasedScale(target: Any?): Boolean {
		val targetObj = target ?: return false
		return nicUseIncreasedIconScaleField?.let { runCatching { it.getBoolean(targetObj) }.getOrDefault(false) } ?: false
	}

	private fun isAodViewModel(arg: Any?, aodVmClass: Class<*>?): Boolean =
		arg != null && (aodVmClass?.isInstance(arg) == true || arg.javaClass.name.endsWith("AlwaysOnDisplayViewModel"))

	private fun bindAodNic(vm: Any?, view: View?) {
		val sameVm = AODNIC === vm
		val sameView = view != null && mAodNicView?.get() === view
		if (vm != null) {
			AODNIC = vm
			runCatching { setObjectField(AODNIC, "maxIcons", aodIconLimit) }
		}
		if (view != null) {
			mAodNicView = WeakReference(view)
			aodNicViewCache[view] = true
			setNicMaxIcons(view, aodIconLimit)
			if (!sameVm || !sameView) {
				view.post { view.requestLayout() }
			}
		}
	}

	private fun applyAllIconLimits() {
		if (AODNIC != null) {
			runCatching { setObjectField(AODNIC, "maxIcons", aodIconLimit) }
		}
		if (SBNIC != null) {
			runCatching { setObjectField(SBNIC, "maxIcons", NotificationIconLimit) }
		}
		mAodNicView?.get()?.let { nic ->
			setNicMaxIcons(nic, aodIconLimit)
			nic.post { nic.requestLayout() }
		}
		mNicView?.get()?.let { nic ->
			setNicMaxIcons(nic, NotificationIconLimit)
		}
		mNotificationIconContainer?.let { nic ->
			setNicMaxIcons(nic, NotificationIconLimit)
		}
	}

	private fun isAodNicView(target: Any?): Boolean {
		val view = target as? View ?: return false
		if (view === mAodNicView?.get()) return true
		if (view === mNotificationIconContainer) return false
		aodNicViewCache[view]?.let { return it }
		val logTag = getNicLogTag(view)
		if (logTag == "aod") {
			aodNicViewCache[view] = true
			return true
		}
		val id = view.id
		val matchedById = id != View.NO_ID && id != 0 &&
			(id == aodNicResId || id == leftAlignedAodNicResId)
		if (matchedById) {
			aodNicViewCache[view] = true
			return true
		}
		if (logTag != null || (id != View.NO_ID && id != 0) || view.isAttachedToWindow) {
			aodNicViewCache[view] = false
		}
		return false
	}

	private fun applyNotificationIconLimit() {
		val notifIcons = mNotificationIconContainer ?: return
		val invoked = runCatching { callMethod(notifIcons, "setMaxIconsAmount", NotificationIconLimit) }.isSuccess
		if (!invoked) {
			setNicMaxIcons(notifIcons, NotificationIconLimit)
			notifIcons.post { notifIcons.requestLayout() }
		}
		scheduleHeightsUpdate()
	}
	//endregion

	//region battery bar related
	private fun refreshBatteryBar(instance: BatteryBarView) {
		BatteryBarView.setStaticColor(batteryLevels, batteryColors, indicateCharging, chargingColor, indicateFastCharging, fastChargingColor, indicatePowerSave, powerSaveColor, BBarTransitColors, BBAnimateCharging)
		instance.visibility = if (BBarEnabled) View.VISIBLE else View.GONE
		instance.setColorful(BBarColorful)
		instance.setOnlyWhileCharging(BBOnlyWhileCharging)
		instance.setOnTop(!BBOnBottom)
		instance.setAlphaPct(BBOpacity)
		instance.setBarHeight(Math.round(BBarHeight / 10f) + 5)
		instance.setCenterBased(BBSetCentered)
		instance.refreshLayout()
	}

	private fun placeBatteryBar() {
		try {
			val batteryBarView = BatteryBarView.getInstance(mContext)!!
			try {
				(batteryBarView.parent as ViewGroup).removeView(batteryBarView)
			} catch (ignored: Throwable) {
			}
			mPhoneStatusbarView!!.addView(batteryBarView)
			refreshBatteryBar(BatteryBarView.getInstance()!!)
		} catch (ignored: Throwable) {
		}
	}
	//endregion

	//region statusbar icon holder
	private fun getStatusbarIconFor(icon: Icon, slotName: String): Any? {
		try {
			val statusbarIcon = ObjenesisHelper.newInstance(StatusBarIconClass!!.clazz)

			setObjectField(statusbarIcon, "visible", true)

			setObjectField(
				statusbarIcon,
				"user",
				UserHandle::class.java.getDeclaredConstructor(Int::class.javaPrimitiveType).newInstance(0),
			)
			setObjectField(statusbarIcon, "pkg", BuildConfig.APPLICATION_ID)
			setObjectField(statusbarIcon, "icon", icon)
			setObjectField(statusbarIcon, "iconLevel", 0)
			setObjectField(statusbarIcon, "number", 0)
			setObjectField(statusbarIcon, "contentDescription", slotName)

			return statusbarIcon
		} catch (ignored: Throwable) {
			return null
		}
	}

	private fun getStatusbarIconHolderFor(statusbarIcon: Any?): Any? {
		val holderClass = StatusBarIconHolderClass?.clazz ?: return null
		if (statusbarIcon == null) return null

		runCatching { StatusBarIconHolderClass?.callStaticMethod("fromIcon", statusbarIcon) }
			.getOrNull()
			?.let { return it }

		val iconClass = StatusBarIconClass?.clazz ?: return null
		val holder = runCatching { ObjenesisHelper.newInstance(holderClass) }.getOrNull() ?: return null
		var cls: Class<*>? = holderClass
		while (cls != null && cls != Any::class.java) {
			val field = cls.declaredFields.firstOrNull { f ->
				!Modifier.isStatic(f.modifiers) && f.type == iconClass
			}
			if (field != null) {
				field.isAccessible = true
				field.set(holder, statusbarIcon)
				return holder
			}
			cls = cls.superclass
		}
		return null
	}
	//endregion

	//region vo_data related
	private fun ensureVoIcons() {
		if (volteStatusbarIcon == null) {
			val volteIcon = Icon.createWithResource(BuildConfig.APPLICATION_ID, R.drawable.ic_volte)
			volteStatusbarIcon = getStatusbarIconFor(volteIcon, VO_LTE_SLOT)
			volteStatusbarIconHolder = getStatusbarIconHolderFor(volteStatusbarIcon)
		}
		if (vowifiStatusbarIcon == null) {
			val vowifiIcon = Icon.createWithResource(BuildConfig.APPLICATION_ID, R.drawable.ic_vowifi)
			vowifiStatusbarIcon = getStatusbarIconFor(vowifiIcon, VO_WIFI_SLOT)
			vowifiStatusbarIconHolder = getStatusbarIconHolderFor(vowifiStatusbarIcon)
		}
	}

	private fun initVoData() {
		try {
			ensureVoIcons()
			if (!telephonyCallbackRegistered) {
				SystemUtils.TelephonyManager()!!.registerTelephonyCallback(voDataExec, voDataCallback)
				telephonyCallbackRegistered = true
			}
		} catch (ignored: Exception) {
		}

		updateVoData(true)
	}

	private fun removeVoDataCallback() {
		unregisterVoDataCallback()
		lastVolteAvailable = false
		lastVowifiAvailable = false
		removeSBIconSlot(VO_LTE_SLOT)
		removeSBIconSlot(VO_WIFI_SLOT)
	}

	private fun unregisterVoDataCallback() {
		if (!telephonyCallbackRegistered) return
		try {
			SystemUtils.TelephonyManager()!!.unregisterTelephonyCallback(voDataCallback)
		} catch (ignored: Exception) {
		}
		telephonyCallbackRegistered = false
	}

	private inner class ServerStateCallback :
		TelephonyCallback(),
		TelephonyCallback.ServiceStateListener {
		override fun onServiceStateChanged(serviceState: ServiceState) {
			updateVoData(false)
		}
	}

	private fun resolveTmVoMethods(tm: Any) {
		if (tmVoMethodsResolved) return
		tmVoMethodsResolved = true
		val cls = tm.javaClass
		tmIsWifiCallingAvailableMethod = runCatching { cls.getMethod("isWifiCallingAvailable") }.getOrNull()
			?: runCatching { cls.getDeclaredMethod("isWifiCallingAvailable").apply { isAccessible = true } }.getOrNull()
		tmIsVolteAvailableMethod = runCatching { cls.getMethod("isVolteAvailable") }.getOrNull()
			?: runCatching { cls.getDeclaredMethod("isVolteAvailable").apply { isAccessible = true } }.getOrNull()
	}

	private fun useCommandQueueIcons(): Boolean =
		!isLegacyStatusBar || (mSystemIconArea?.parent as? View)?.visibility == View.GONE

	private fun updateVoData(force: Boolean) {
		val useCommandQueue = useCommandQueueIcons()
		if (!useCommandQueue && mStatusBarIconController == null && mCommandQueue == null) return
		if (useCommandQueue && mCommandQueue == null) return
		val tm = SystemUtils.TelephonyManager() ?: return
		resolveTmVoMethods(tm)

		val voWifiAvailable = runCatching {
			tmIsWifiCallingAvailableMethod?.invoke(tm) as? Boolean == true
		}.getOrDefault(false)
		val volteStateAvailable = runCatching {
			tmIsVolteAvailableMethod?.invoke(tm) as? Boolean == true
		}.getOrDefault(false)

		val showVowifi = VowifiIconEnabled && voWifiAvailable
		val showVolte = VolteIconEnabled && volteStateAvailable && !voWifiAvailable

		if (lastVolteAvailable != showVolte || force) {
			lastVolteAvailable = showVolte
			if (showVolte) {
				setSBIcon(VO_LTE_SLOT, volteStatusbarIconHolder, volteStatusbarIcon)
			} else {
				removeSBIconSlot(VO_LTE_SLOT)
			}
		}

		if (lastVowifiAvailable != showVowifi || force) {
			lastVowifiAvailable = showVowifi
			if (showVowifi) {
				setSBIcon(VO_WIFI_SLOT, vowifiStatusbarIconHolder, vowifiStatusbarIcon)
			} else {
				removeSBIconSlot(VO_WIFI_SLOT)
			}
		}
	}

	private val mainHandler = Handler(Looper.getMainLooper())

	private fun runOnMainThread(action: () -> Unit) {
		if (Looper.myLooper() == Looper.getMainLooper()) {
			action()
		} else {
			mainHandler.post(action)
		}
	}

	private fun setSBIcon(slot: String, holder: Any?, icon: Any?) {
		runOnMainThread {
			if (!useCommandQueueIcons() && mStatusBarIconController != null && holder != null) {
				try {
					callMethod(mStatusBarIconController, "setIcon", slot, holder)
					return@runOnMainThread
				} catch (ignored: Throwable) {
				}
			}
			if (mCommandQueue != null && icon != null) {
				try {
					callMethod(mCommandQueue, "setIcon", slot, icon)
				} catch (ignored: Throwable) {
				}
			}
		}
	}

	private fun removeSBIconSlot(slot: String) {
		runOnMainThread {
			if (!useCommandQueueIcons() && mStatusBarIconController != null) {
				try {
					callMethod(mStatusBarIconController, "removeAllIconsForSlot", slot, false)
					return@runOnMainThread
				} catch (ignored: Throwable) {
				}
			}
			if (mCommandQueue != null) {
				try {
					callMethod(mCommandQueue, "removeIcon", slot)
				} catch (ignored: Throwable) {
				}
			}
		}
	}
	//endregion

	//region network traffic related
	private fun placeNTSB() {
		if (networkTrafficSB == null) {
			return
		}
		var detachedFromParent = false
		try {
			(networkTrafficSB!!.parent as ViewGroup).removeView(networkTrafficSB!!)
			detachedFromParent = true
		} catch (ignored: Exception) {
		}
		if (!networkOnSBEnabled) {
			if (detachedFromParent) scheduleHeightsUpdate()
			return
		}

		try {
			when (networkTrafficPosition) {
				POSITION_RIGHT -> {
					val systemIcons = mSystemIconArea?.parent as? ViewGroup
					val endSideContent = mStatusbarEndSide
						?: (systemIcons?.parent as? ViewGroup)
						?: mPhoneStatusbarView?.findViewById(SystemUtils.idOf("status_bar_end_side_content"))
					if (endSideContent != null) {
						var insertIndex = if (systemIcons != null) endSideContent.indexOfChild(systemIcons) else 0
						if (insertIndex == -1) insertIndex = 0
						endSideContent.addView(networkTrafficSB!!, insertIndex)
						networkTrafficSB!!.setPaddingRelative(rightClockPadding, 0, leftClockPadding, 0)
					}
				}

				POSITION_LEFT -> {
					if (isNotificationMultiRowActive()) {
						mLeftExtraRowContainer!!.addView(networkTrafficSB!!, mLeftExtraRowContainer!!.childCount)
					} else {
						val sbStart = mStatusbarStartSide!!
						sbStart.addView(networkTrafficSB!!, 1.coerceAtMost(sbStart.childCount))
					}
					networkTrafficSB!!.setPaddingRelative(0, 0, leftClockPadding, 0)
				}

				POSITION_CENTER -> {
					mStatusbarStartSide!!.addView(networkTrafficSB!!)
					networkTrafficSB!!.setPaddingRelative(rightClockPadding, 0, rightClockPadding, 0)
				}
			}
			(networkTrafficSB!!.layoutParams as? LinearLayout.LayoutParams)?.let { ntsbLayoutP ->
				ntsbLayoutP.gravity = Gravity.CENTER_VERTICAL
				networkTrafficSB!!.layoutParams = ntsbLayoutP
			}
			scheduleHeightsUpdate()
		} catch (ignored: Throwable) {
		}
	}
	//endregion

	//region icon tap related (Compose shade header)
	private data class ComposeModifierMeta(
		val modifierIndex: Int,
		val composerIndex: Int,
		val changedIndex: Int,
		val defaultIndex: Int,
	)

	private var composeFunction0Class: Class<*>? = null
	private var composeModifierClass: Class<*>? = null
	private var composeEmptyModifier: Any? = null
	private var composeClickableMethod: Method? = null
	private var composeUnit: Any? = null
	private var composeClickApiResolved = false
	private val composeClickHandlers = HashMap<String, Any>()
	private val composeWrappedModifiers: MutableSet<Any> =
		Collections.synchronizedSet(Collections.newSetFromMap(WeakHashMap()))
	private var composePaddingApiResolved = false
	private var composePaddingMethod: Method? = null
	private var composeStateGetIntMethod: Method? = null
	private var composeStateSetIntMethod: Method? = null
	private var composePaddingVersionState: Any? = null
	private var composePaddingVersion = 0
	private var composeHeaderPaddingApplied = false
	private var lastStatusBarRotation = -1
	private var localConfigurationCompositionLocal: Any? = null
	private var composerConsumeMethod: Method? = null

	private class IdentityWeakKey(target: Any) {
		val ref = WeakReference(target)
		private val hash = System.identityHashCode(target)
		override fun hashCode(): Int = hash
		override fun equals(other: Any?): Boolean =
			this === other || (other is IdentityWeakKey && ref.get().let { a -> a != null && a === other.ref.get() })
	}

	private val composePaddingBaseModifiers = object : LinkedHashMap<IdentityWeakKey, Any>(32, 0.75f, true) {
		override fun removeEldestEntry(eldest: MutableMap.MutableEntry<IdentityWeakKey, Any>?): Boolean = size > 64
	}
	private val composeModifierMetaCache = ConcurrentHashMap<Method, ComposeModifierMeta>()

	private fun resolveComposeModifierMeta(method: Method, modifierClass: Class<*>): ComposeModifierMeta {
		return composeModifierMetaCache.computeIfAbsent(method) { m ->
			val params = m.parameterTypes
			val modifierIndex = params.indexOfFirst { it == modifierClass }
			if (modifierIndex == -1) {
				return@computeIfAbsent ComposeModifierMeta(-1, -1, -1, -1)
			}
			val composerIndex = params.indexOfLast { it.name.endsWith("Composer") }
			if (composerIndex <= modifierIndex) {
				return@computeIfAbsent ComposeModifierMeta(modifierIndex, composerIndex, -1, -1)
			}
			val trailingInts = params.lastIndex - composerIndex
			val allTrailingInts = trailingInts >= 1 &&
				(composerIndex + 1..params.lastIndex).all { params[it] == Int::class.javaPrimitiveType }
			if (!allTrailingInts) {
				return@computeIfAbsent ComposeModifierMeta(modifierIndex, composerIndex, -1, -1)
			}
			val expectedChangedWords = maxOf(1, (composerIndex + 9) / 10)
			val hasDefault = trailingInts > expectedChangedWords
			val changedWordEnd = params.lastIndex - (if (hasDefault) 1 else 0)
			val rawChangedIndex = composerIndex + 1 + (modifierIndex / 10)
			val changedIndex = if (rawChangedIndex <= changedWordEnd) rawChangedIndex else -1
			val defaultIndex = if (hasDefault) params.lastIndex else -1
			ComposeModifierMeta(modifierIndex, composerIndex, changedIndex, defaultIndex)
		}
	}

	/** Resolves and caches Compose's `Modifier` class and `Modifier.Companion`. */
	private fun ensureComposeModifierBase(candidateClass: Class<*>? = null): Class<*>? {
		val modifierClass = composeModifierClass
			?: candidateClass
			?: ReflectedClass.ofIfPossible("androidx.compose.ui.Modifier").clazz
			?: return null
		composeModifierClass = modifierClass
		if (composeEmptyModifier == null) {
			composeEmptyModifier = try {
				modifierClass.getField("Companion").get(null)
			} catch (ignored: Throwable) {
				null
			}
		}
		return modifierClass
	}

	/** True when exact modifier already came from [composeClickableModifier]. */
	private fun isComposeModifierWrapped(modifier: Any, label: String): Boolean =
		composeWrappedModifiers.contains(modifier) || modifier.toString().contains("PXNShadeHeaderClick($label)")

	private fun rememberComposeModifier(modifier: Any) {
		composeWrappedModifiers.add(modifier)
	}

	/** Functional interface Compose calls `Function0` have a zero-arg invoke. */
	private fun isComposeFunction0(type: Class<*>): Boolean =
		type.isInterface && type.declaredMethods.any { it.name == "invoke" && it.parameterCount == 0 }

	/** Resolve Compose classes loaded by SystemUI */
	private fun resolveComposeClickApi() {
		if (composeClickApiResolved) return
		composeClickApiResolved = true
		try {
			val clickable = ReflectedClass.ofIfPossible("androidx.compose.foundation.ClickableKt").clazz
				?: return
			composeClickableMethod = clickable.declaredMethods
				.filter {
					it.name.startsWith("clickable") &&
						it.parameterTypes.isNotEmpty() &&
						it.returnType == it.parameterTypes[0] &&
						it.parameterTypes.lastOrNull() == Int::class.javaPrimitiveType &&
						it.parameterTypes.count { type -> isComposeFunction0(type) } == 1
				}
				.minByOrNull { it.parameterCount }
			val method = composeClickableMethod ?: return
			ensureComposeModifierBase(method.parameterTypes.getOrNull(0))
			composeFunction0Class = method.parameterTypes.firstOrNull { isComposeFunction0(it) }
			val loader = composeFunction0Class?.classLoader ?: return
			composeUnit = try {
				Class.forName("kotlin.Unit", false, loader).getField("INSTANCE").get(null)
			} catch (t: Throwable) {
				null
			}
		} catch (t: Throwable) {
			log("StatusbarMods: could not resolve the Compose click API", t)
		}
	}

	/** `Function0<Unit>` for SystemUI's Compose classes, one cached proxy per click target. */
	private fun composeFunction0(label: String, block: () -> Unit): Any? {
		composeClickHandlers[label]?.let { return it }
		val function0 = composeFunction0Class ?: return null
		return try {
			Proxy.newProxyInstance(
				function0.classLoader,
				arrayOf(function0),
				InvocationHandler { proxy, method, args ->
					when (method.name) {
						"invoke" -> {
							block()
							composeUnit
						}

						"equals" -> proxy === args?.getOrNull(0)

						"hashCode" -> System.identityHashCode(proxy)

						"toString" -> "PXNShadeHeaderClick($label)"

						else -> null
					}
				},
			).also { composeClickHandlers[label] = it }
		} catch (t: Throwable) {
			log("StatusbarMods: could not build the Compose $label click", t)
			null
		}
	}

	/** `original.then(Modifier.clickable(onClick))`, with the click built reflectively. */
	private fun composeClickableModifier(original: Any, onClick: Any): Any? {
		val method = composeClickableMethod ?: return null
		val function0 = composeFunction0Class
		val args = arrayOfNulls<Any?>(method.parameterCount)
		method.parameterTypes.forEachIndexed { index, type ->
			args[index] = when {
				index == 0 -> original
				type == Boolean::class.javaPrimitiveType -> true
				type == Int::class.javaPrimitiveType -> 0
				type == function0 -> onClick
				else -> null
			}
		}
		return try {
			method.invoke(null, *args)
		} catch (t: Throwable) {
			log("StatusbarMods: could not attach the Compose click", t)
			null
		}
	}

	/**
	 * Appends a clickable modifier to the first `Modifier` argument of a Compose method.
	 */
	private fun hookComposeModifierClick(
		className: String,
		methodPattern: Pattern,
		label: String,
		onClick: () -> Unit,
	) {
		try {
			ReflectedClass.ofIfPossible(className)
				.takeIf { it.clazz != null }
				?.before(methodPattern)
				?.run { param ->
					val modifierClass = composeModifierClass ?: return@run
					val method = param.method as? Method ?: return@run
					val meta = resolveComposeModifierMeta(method, modifierClass)
					val index = meta.modifierIndex
					if (index == -1) return@run
					val originalModifier = param.args.getOrNull(index)
					// BatteryWithEstimate re-invokes with the modifier from the previous composition.
					if (originalModifier != null && isComposeModifierWrapped(originalModifier, label)) return@run
					// Some call sites (the expanded QS header) pass no modifier at all.
					val modifier = originalModifier ?: composeEmptyModifier ?: return@run
					val clickHandler = composeFunction0(label, onClick) ?: return@run
					val clickableModifier = composeClickableModifier(modifier, clickHandler) ?: return@run
					param.args[index] = clickableModifier
					rememberComposeModifier(clickableModifier)

					// Clear Compose's "use the default value" bit only when a $default word exists.
					if (originalModifier == null && meta.defaultIndex >= 0 && index < Int.SIZE_BITS) {
						val defaultMask = param.args.getOrNull(meta.defaultIndex) as? Int
						if (defaultMask != null) {
							param.args[meta.defaultIndex] = defaultMask and (1 shl index).inv()
						}
					}
				}
		} catch (t: Throwable) {
			log("StatusbarMods: could not hook the Compose shade $label", t)
		}
	}

	/** Resolve Compose `Modifier.padding` and an int snapshot state for live QS header updates. */
	private fun resolveComposePaddingApi() {
		if (composePaddingApiResolved) return
		try {
			val modifierClass = ensureComposeModifierBase() ?: return
			val paddingKt = ReflectedClass.ofIfPossible("androidx.compose.foundation.layout.PaddingKt").clazz
			composePaddingMethod = paddingKt?.declaredMethods?.firstOrNull { method ->
				Modifier.isStatic(method.modifiers) &&
					(method.name == "padding" || method.name.startsWith("padding-")) &&
					!method.name.endsWith("\$default") &&
					method.parameterCount == 5 &&
					method.parameterTypes[0] == modifierClass &&
					method.returnType == modifierClass &&
					(1..4).all { method.parameterTypes[it] == Float::class.javaPrimitiveType }
			}

			ReflectedClass.ofIfPossible("androidx.compose.runtime.ParcelableSnapshotMutableIntState").clazz?.let { cls ->
				composeStateGetIntMethod = cls.getDeclaredMethod("getIntValue")
				composeStateSetIntMethod = cls.getDeclaredMethod("setIntValue", Int::class.javaPrimitiveType)
				if (composePaddingVersionState == null) {
					composePaddingVersionState = cls.getConstructor(Int::class.javaPrimitiveType).newInstance(0)
				}
			}

			ReflectedClass.ofIfPossible("androidx.compose.ui.platform.AndroidCompositionLocals_androidKt").clazz?.let { cls ->
				if (localConfigurationCompositionLocal == null) {
					localConfigurationCompositionLocal = getStaticObjectField(cls, "LocalConfiguration")
				}
				if (localViewCompositionLocal == null) {
					localViewCompositionLocal = getStaticObjectField(cls, "LocalView")
				}
			}
			val localClass = ReflectedClass.ofIfPossible("androidx.compose.runtime.CompositionLocal").clazz
			val composerClass = ReflectedClass.ofIfPossible("androidx.compose.runtime.Composer").clazz
			if (composerClass != null && localClass != null) {
				composerConsumeMethod = findMethodInHierarchy(composerClass, "consume", localClass)
			}
			composePaddingApiResolved = true
		} catch (t: Throwable) {
			log("StatusbarMods: could not resolve Compose padding API", t)
		}
	}

	private fun bumpComposeHeaderPaddingVersion() {
		val state = composePaddingVersionState ?: return
		val setInt = composeStateSetIntMethod ?: return
		val update = Runnable {
			try {
				setInt.invoke(state, ++composePaddingVersion)
			} catch (ignored: Throwable) {}
		}
		if (Looper.myLooper() == Looper.getMainLooper()) update.run() else mainHandler.post(update)
	}

	private fun consumeLocal(composer: Any?, local: Any?): Any? =
		if (composer != null && local != null) runCatching { composerConsumeMethod?.invoke(composer, local) }.getOrNull() else null

	private fun getComposeQsHeaderExtraPaddingDp(
		composeView: View? = null,
		composeConfig: Configuration? = null,
	): Pair<Float, Float>? {
		val refView: View? = composeView ?: mShadeHeaderView ?: mPhoneStatusbarView
		val landscape = if (composeConfig != null) {
			composeConfig.orientation == Configuration.ORIENTATION_LANDSCAPE &&
				(composeConfig.screenWidthDp <= 0 || composeConfig.screenHeightDp <= 0 || composeConfig.screenWidthDp > composeConfig.screenHeightDp)
		} else {
			isLandscapeStatusBar(refView)
		}
		if (!landscape || !hasCustomLandscapeShadePadding()) return null

		val dm = (composeView?.resources ?: refView?.context?.resources ?: mContext.resources).displayMetrics ?: return null
		val screenWidth = if (dm.widthPixels > 0 && dm.heightPixels > 0) maxOf(dm.widthPixels, dm.heightPixels) else dm.widthPixels
		val density = dm.density
		if (screenWidth <= 0 || density <= 0f) return null

		val rotation = getDisplayRotation(refView)
		val (cutoutStart, cutoutEnd) = getCutoutSafeInsets(refView)
		val isRtl = (composeConfig?.layoutDirection ?: refView?.layoutDirection ?: mContext.resources.configuration.layoutDirection) ==
			View.LAYOUT_DIRECTION_RTL
		val cutoutSide = resolveCutoutSide(cutoutStart, cutoutEnd, rotation, isRtl)
		val basePaddingDp = refView?.let { (getDimensionPixelSize(it, "qs_panel_padding", 0) / density).takeIf { dp -> dp > 0f } } ?: 16f
		val startDp = if (cutoutSide != CutoutSide.START && LandscapeSBPaddingStart != PADDING_DEFAULT) {
			((LandscapeSBPaddingStart * SHADE_HEADER_LANDSCAPE_MULTIPLIER * screenWidth / 100f) / density - basePaddingDp)
				.coerceAtLeast(0f)
		} else {
			0f
		}
		val endDp = if (cutoutSide != CutoutSide.END && LandscapeSBPaddingEnd != PADDING_DEFAULT) {
			((LandscapeSBPaddingEnd * SHADE_HEADER_LANDSCAPE_MULTIPLIER * screenWidth / 100f) / density - basePaddingDp)
				.coerceAtLeast(0f)
		} else {
			0f
		}
		return if (startDp > 0f || endDp > 0f) startDp to endDp else null
	}

	/**
	 * Applies landscape-only asymmetric edge padding on QPR2 Compose QS/shade headers
	 * (`CutoutAwareShadeHeader` and `ExpandedShadeHeader`), unwrapping cleanly on revert.
	 */
	private fun hookComposeShadeHeaderPadding() {
		resolveComposePaddingApi()
		val modifierClass = composeModifierClass ?: return
		val paddingMethod = composePaddingMethod ?: return

		try {
			ReflectedClass.ofIfPossible("com.android.systemui.shade.ui.composable.ShadeHeaderKt")
				.takeIf { it.clazz != null }
				?.before(Pattern.compile("^(?:CutoutAwareShadeHeader|ExpandedShadeHeader)$"))
				?.run { param ->
					if (!hasCustomLandscapeShadePadding() && !composeHeaderPaddingApplied) return@run

					val method = param.method as? Method ?: return@run
					val meta = resolveComposeModifierMeta(method, modifierClass)
					val modifierIndex = meta.modifierIndex
					if (modifierIndex == -1) return@run

					val composer = if (meta.composerIndex >= 0) param.args.getOrNull(meta.composerIndex) else null
					val composeConfig = consumeLocal(composer, localConfigurationCompositionLocal) as? Configuration
					val composeView = consumeLocal(composer, localViewCompositionLocal) as? View

					try {
						composePaddingVersionState?.let { composeStateGetIntMethod?.invoke(it) }
					} catch (ignored: Throwable) {}

					val extraPadding = getComposeQsHeaderExtraPaddingDp(composeView, composeConfig)
					if (extraPadding == null && !composeHeaderPaddingApplied) return@run

					val rawModifier = param.args.getOrNull(modifierIndex)
					val baseModifier = rawModifier?.let {
						synchronized(composePaddingBaseModifiers) {
							composePaddingBaseModifiers[IdentityWeakKey(it)] ?: it
						}
					}

					var clearModifierChangedBits = false
					if (extraPadding != null) {
						val targetBase = baseModifier ?: composeEmptyModifier ?: return@run
						val paddedModifier = try {
							paddingMethod.invoke(
								null,
								targetBase,
								extraPadding.first,
								0f,
								extraPadding.second,
								0f,
							)
						} catch (t: Throwable) {
							log("StatusbarMods: could not build Compose padding modifier", t)
							null
						} ?: return@run
						synchronized(composePaddingBaseModifiers) {
							composePaddingBaseModifiers.keys.removeIf { it.ref.get() == null }
							composePaddingBaseModifiers[IdentityWeakKey(paddedModifier)] = targetBase
						}
						composeHeaderPaddingApplied = true
						param.args[modifierIndex] = paddedModifier
						clearModifierChangedBits = true
					} else if (rawModifier != null && baseModifier != null && rawModifier !== baseModifier) {
						synchronized(composePaddingBaseModifiers) {
							composePaddingBaseModifiers.remove(IdentityWeakKey(rawModifier))
						}
						param.args[modifierIndex] = baseModifier
						clearModifierChangedBits = true
					} else if (composeHeaderPaddingApplied) {
						if (rawModifier == null && meta.defaultIndex >= 0 && composeEmptyModifier != null) {
							param.args[modifierIndex] = composeEmptyModifier
						}
						clearModifierChangedBits = true
					}

					if (clearModifierChangedBits) {
						if (meta.changedIndex >= 0) {
							val changed = param.args.getOrNull(meta.changedIndex) as? Int
							val shift = (if (modifierIndex < 10) 1 else 0) + (modifierIndex % 10) * 3
							if (changed != null && shift + 1 < Int.SIZE_BITS) {
								param.args[meta.changedIndex] = changed and (0x3 shl shift).inv()
							}
						}
						if (rawModifier == null &&
							param.args.getOrNull(modifierIndex) != null &&
							meta.defaultIndex >= 0 &&
							modifierIndex < Int.SIZE_BITS
						) {
							val defaultMask = param.args.getOrNull(meta.defaultIndex) as? Int
							if (defaultMask != null) {
								param.args[meta.defaultIndex] = defaultMask and (1 shl modifierIndex).inv()
							}
						}
					}
				}
		} catch (t: Throwable) {
			log("StatusbarMods: could not hook Compose QS header padding", t)
		}
	}

	private fun launchCalendar() {
		val starter = mActivityStarter ?: return
		val today = CalendarContract.CONTENT_URI.buildUpon().appendPath("time")
		today.appendPath(System.currentTimeMillis().toString())
		runCatching {
			callMethod(starter, "postStartActivityDismissingKeyguard", Intent(Intent.ACTION_VIEW, today.build()), 0)
		}
	}

	private fun launchBatteryUsage() {
		val starter = mActivityStarter ?: return
		val intent = Intent().setClassName(
			"com.android.settings",
			"com.android.settings.Settings\$PowerUsageAdvancedActivity",
		)
		val launched = runCatching {
			callMethod(starter, "postStartActivityDismissingKeyguard", intent, 0)
		}.isSuccess
		if (!launched) {
			runCatching {
				callMethod(
					starter,
					"postStartActivityDismissingKeyguard",
					Intent(Intent.ACTION_POWER_USAGE_SUMMARY),
					0,
				)
			}
		}
	}
	//endregion

	//region icon tap related
	internal inner class ClickListener :
		View.OnClickListener,
		View.OnLongClickListener {
		override fun onClick(v: View) {
			val name = mContext.resources.getResourceName(v.id)

			if (name.endsWith("clock")) {
				callMethod(mActivityStarter, "postStartActivityDismissingKeyguard", Intent(AlarmClock.ACTION_SHOW_ALARMS), 0)
			} else if (name.endsWith("date")) {
				val builder = CalendarContract.CONTENT_URI.buildUpon()
				builder.appendPath("time")
				builder.appendPath(System.currentTimeMillis().toString())
				val todayIntent = Intent(Intent.ACTION_VIEW, builder.build())
				callMethod(mActivityStarter, "postStartActivityDismissingKeyguard", todayIntent, 0)
			}
		}

		override fun onLongClick(v: View): Boolean {
			val name = mContext.resources.getResourceName(v.id)

			if (name.endsWith("clock") || name.endsWith("date")) {
				val mIntent = Intent(Intent.ACTION_MAIN)
				mIntent.setClassName(
					"com.android.settings",
					"com.android.settings.Settings\$DateTimeSettingsActivity",
				)
				callMethod(mActivityStarter, "startActivity", mIntent, true)
				return true
			}
			return false
		}
	}
	//endregion

	//region clock and date related
	private fun companionTextSizePx(): Float {
		val fromClock = mClockView?.textSize ?: 0f
		if (fromClock > 0f) return fromClock

		val fromDimen = try {
			mContext.resources.getDimensionPixelSize(SystemUtils.dimenIdOf("status_bar_clock_size")).toFloat()
		} catch (t: Throwable) {
			0f
		}
		return if (fromDimen > 0f) fromDimen else 42f
	}

	private fun clockTypeface(): Typeface {
		val composeClock = Typeface.create(COMPOSE_CLOCK_FAMILY, Typeface.NORMAL)
		val family = if (composeClock.getSystemFontFamilyName() == COMPOSE_CLOCK_FAMILY) {
			composeClock
		} else {
			mClockView?.typeface ?: Typeface.DEFAULT
		}
		return Typeface.create(family, CLOCK_FONT_WEIGHT, false)
	}

	private fun applyClockTextEffect(textView: TextView?) {
		StatusbarTextEffects.applyTo(textView, clockTextEffect)
	}

	private fun applyJetpackClockEffect() {
		val view = mJetpackClockView ?: return
		val density = view.resources?.displayMetrics?.density ?: return
		if (hasAppliedClockEffect &&
			lastClockEffectView?.get() === view &&
			lastClockEffectColor == clockColor &&
			lastClockEffectMode == clockTextEffect &&
			lastClockEffectDensity == density
		) {
			return
		}
		val effect = StatusbarTextEffects.buildRenderEffect(clockColor, clockTextEffect, density)
		view.setRenderEffect(effect)
		val padPx = if (clockTextEffect != StatusbarTextEffects.EFFECT_NONE) {
			kotlin.math.ceil(2f * density).toInt()
		} else {
			0
		}
		if (view.paddingEnd != padPx || view.paddingBottom != padPx) {
			view.setPaddingRelative(0, 0, padPx, padPx)
		}
		view.invalidate()
		hasAppliedClockEffect = true
		lastClockEffectView = WeakReference(view)
		lastClockEffectColor = clockColor
		lastClockEffectMode = clockTextEffect
		lastClockEffectDensity = density
	}

	private fun makeCompanionView(): TextView {
		val sizePx = companionTextSizePx()
		return TextView(mContext).apply {
			setSingleLine(true)
			gravity = Gravity.CENTER_VERTICAL
			includeFontPadding = false
			setPadding(0, 0, 0, 0)
			setTextSize(TypedValue.COMPLEX_UNIT_PX, sizePx)
			typeface = clockTypeface()
			setTextColor(currentClockColor)
			applyClockTextEffect(this)
			layoutParams = LinearLayout.LayoutParams(
				ViewGroup.LayoutParams.WRAP_CONTENT,
				ViewGroup.LayoutParams.MATCH_PARENT,
			).apply { gravity = Gravity.CENTER_VERTICAL }
		}
	}

	private fun ensureClockContainer(clock: View): LinearLayout {
		val existing = mClockContainer
		if (existing != null && clock.parent === existing && existing.parent != null) {
			return existing
		}

		(existing?.parent as? ViewGroup)?.removeView(existing)

		val container = LinearLayout(mContext).apply {
			orientation = LinearLayout.HORIZONTAL
			gravity = Gravity.CENTER_VERTICAL
			clipChildren = false
			clipToPadding = false
			layoutParams = LinearLayout.LayoutParams(
				ViewGroup.LayoutParams.WRAP_CONTENT,
				ViewGroup.LayoutParams.MATCH_PARENT,
			).apply { gravity = Gravity.CENTER_VERTICAL }
		}

		val before = makeCompanionView()
		val after = makeCompanionView()

		container.addView(before)

		withoutDisposingComposition(clock) {
			(clock.parent as? ViewGroup)?.removeView(clock)
			clock.layoutParams = LinearLayout.LayoutParams(
				ViewGroup.LayoutParams.WRAP_CONTENT,
				ViewGroup.LayoutParams.MATCH_PARENT,
			).apply { gravity = Gravity.CENTER_VERTICAL }
			container.addView(clock)
		}

		container.addView(after)

		mClockContainer = container
		mBeforeClockView = before
		mAfterClockView = after

		registerCompanionFormatCallback()
		applyJetpackClockEffect()
		updateClockCompanionViews()
		scheduleCompanionTick()
		return container
	}

	private fun scheduleCompanionTick(restart: Boolean = false) {
		if (!isJetpackClock) return
		if (mCompanionTickScheduled) {
			if (!restart) return
			mainHandler.removeCallbacks(mCompanionTick)
		}

		mCompanionTickScheduled = true
		val period = if (mShowSeconds) 1000L else 60_000L
		mainHandler.postDelayed(mCompanionTick, period - System.currentTimeMillis() % period + 100L)
	}

	private fun registerCompanionFormatCallback() {
		if (mCompanionFormatCallback != null) return
		val callback = object : FormattedStringCallback {
			override fun onRefreshNeeded() {
				runOnMainThread { updateClockCompanionViews() }
			}
		}
		stringFormatter.registerCallback(callback)
		mCompanionFormatCallback = callback
	}

	private fun updateClockCompanionViews() {
		val before = mBeforeClockView
		val after = mAfterClockView
		if (before == null || after == null) return

		val beforeContent = getFormattedString(mStringFormatBefore, mBeforeSmall, mBeforeClockColor)
		before.text = fullHeightLineBox(beforeContent)
		before.setTextColor(currentClockColor)

		val afterText = SpannableStringBuilder()
		if (mAmPmStyle != AM_PM_STYLE_GONE) {
			afterText.append(getFormattedString("\$Ga", mAmPmStyle == AM_PM_STYLE_SMALL, clockColor))
		}
		afterText.append(getFormattedString(mStringFormatAfter, mAfterSmall, mAfterClockColor))
		after.text = fullHeightLineBox(afterText)
		after.setTextColor(currentClockColor)

		val prevBeforeVis = before.visibility
		val prevAfterVis = after.visibility
		val newBeforeVis = if (mStatusBarClockVisible && beforeContent.isNotEmpty()) View.VISIBLE else View.GONE
		val newAfterVis = if (mStatusBarClockVisible && afterText.isNotEmpty()) View.VISIBLE else View.GONE
		before.visibility = newBeforeVis
		after.visibility = newAfterVis
		if (newBeforeVis != prevBeforeVis || newAfterVis != prevAfterVis) {
			scheduleHeightsUpdate()
		}
	}

	private fun getHostComposeView(composer: Any?): View? {
		if (composer == null) return null
		return try {
			val local = localViewCompositionLocal
				?: ReflectedClass.ofIfPossible("androidx.compose.ui.platform.AndroidCompositionLocals_androidKt")
					.clazz?.let { getStaticObjectField(it, "LocalView") }?.also { localViewCompositionLocal = it }
				?: return null
			var v = callMethod(composer, "consume", local) as? View
			while (v != null && v !== mJetpackClockView && v !== mOngoingChipComposeView) {
				v = v.parent as? View
			}
			v
		} catch (_: Throwable) {
			null
		}
	}

	private fun setupOngoingChipComposeView() {
		val clockView = mJetpackClockView ?: return
		val ongoingView = mOngoingChipComposeView
			?: (clockView.javaClass.getConstructor(Context::class.java).newInstance(clockView.context) as View).also {
				mOngoingChipComposeView = it
			}
		val content = runCatching {
			callMethod(getObjectField(clockView, "content"), "getValue")
		}.getOrNull() ?: return
		val existingContent = runCatching {
			callMethod(getObjectField(ongoingView, "content"), "getValue")
		}.getOrNull()
		if (existingContent !== content) {
			runCatching { callMethod(ongoingView, "setContent", content) }
		}
	}

	private fun placeOngoingChip() {
		val chipView = mOngoingChipComposeView ?: return
		val startSide = mStatusbarStartSide ?: return
		val notifContainer = mNotificationContainerContainer
		val useMultiRowNotifRow = isNotificationMultiRowActive() && notifContainer != null
		val targetArea: ViewGroup = if (useMultiRowNotifRow) notifContainer!! else startSide

		chipView.removeOnLayoutChangeListener(ongoingChipLayoutListener)
		chipView.addOnLayoutChangeListener(ongoingChipLayoutListener)

		val desiredIndex = if (useMultiRowNotifRow) {
			0
		} else {
			val clockIdx = targetArea.indexOfChild(mClockContainer)
			val ntIdx = targetArea.indexOfChild(networkTrafficSB)
			when {
				clockIdx >= 0 -> clockIdx + 1
				ntIdx >= 0 -> ntIdx + 1
				else -> 1
			}
		}
		val currentParent = chipView.parent as? ViewGroup
		val currentIndex = if (currentParent === targetArea) targetArea.indexOfChild(chipView) else -1
		val alreadyInPlace = currentParent === targetArea &&
			currentIndex == desiredIndex.coerceAtMost((targetArea.childCount - 1).coerceAtLeast(0))
		if (alreadyInPlace) return

		withoutDisposingComposition(chipView) {
			currentParent?.removeView(chipView)
			// Compute target index after detaching from targetArea to avoid off-by-one shifts.
			val targetIndex = if (useMultiRowNotifRow) {
				0
			} else {
				val clockIdx = targetArea.indexOfChild(mClockContainer)
				val ntIdx = targetArea.indexOfChild(networkTrafficSB)
				when {
					clockIdx >= 0 -> clockIdx + 1
					ntIdx >= 0 -> ntIdx + 1
					else -> 1
				}
			}.coerceAtMost(targetArea.childCount)
			chipView.layoutParams = ((chipView.layoutParams as? LinearLayout.LayoutParams)
				?: LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT)).apply {
				gravity = Gravity.CENTER_VERTICAL
			}
			targetArea.addView(chipView, targetIndex)
			targetArea.requestLayout()
		}
		if (useMultiRowNotifRow) scheduleHeightsUpdate()
	}

	private fun placeClock() {
		var viewToMove: View? = mClockView
		if (isJetpackClock) {
			if (mJetpackClockView != null && mJetpackClockView!!.parent == null) {
				mJetpackClockView = null
			}
			if (mJetpackClockView == null) {
				mJetpackClockView = findDirectComposeView(mStatusbarStartSide)
			}
			setupOngoingChipComposeView()
			viewToMove = mJetpackClockView?.let { ensureClockContainer(it) }
		}
		if (viewToMove == null) return

		val parent = viewToMove.parent as ViewGroup?
		var targetArea: ViewGroup? = null
		var index: Int? = null

		when (clockPosition) {
			POSITION_LEFT -> {
				if (isNotificationMultiRowActive()) {
					targetArea = mLeftExtraRowContainer
					index = 0
					val startPadding = if (clockMultiRowStartOffset > 0) {
						ResourceTools.dpToPx(mContext, clockMultiRowStartOffset)
					} else {
						0
					}
					viewToMove.setPaddingRelative(startPadding, 0, leftClockPadding, 0)
				} else {
					targetArea = mStatusbarStartSide
					index = 1
					viewToMove.setPaddingRelative(0, 0, leftClockPadding, 0)
				}
			}

			POSITION_CENTER -> {
				targetArea = mCenteredIconArea as ViewGroup?
				viewToMove.setPaddingRelative(rightClockPadding, 0, rightClockPadding, 0)
			}

			POSITION_RIGHT -> {
				viewToMove.setPaddingRelative(rightClockPadding, 0, 0, 0)
				val systemIcons = mSystemIconArea?.parent as? ViewGroup
				val endSideContent = mStatusbarEndSide
					?: (systemIcons?.parent as? ViewGroup)
					?: mPhoneStatusbarView?.findViewById(SystemUtils.idOf("status_bar_end_side_content"))

				val hasComposeEndSide = endSideContent != null && (0 until endSideContent.childCount).any {
					endSideContent.getChildAt(it)?.javaClass?.name?.endsWith("ComposeView") == true
				}
				val isComposeStatusBar = !isLegacyStatusBar ||
					(systemIcons == null || systemIcons.visibility == View.GONE) ||
					hasComposeEndSide

				targetArea = if (isComposeStatusBar && endSideContent != null) {
					endSideContent
				} else {
					systemIcons ?: endSideContent
				}
				// Leaving index as null appends it to the very end (right-most element)
			}
		}

		if (targetArea == null || targetArea == parent) return

		val movingCompose = viewToMove === mClockContainer
		withoutDisposingComposition(if (movingCompose) mJetpackClockView else null) {
			if (parent != null) parent.removeView(viewToMove)

			val lp = (viewToMove.layoutParams as? LinearLayout.LayoutParams)
				?: LinearLayout.LayoutParams(
					ViewGroup.LayoutParams.WRAP_CONTENT,
					ViewGroup.LayoutParams.MATCH_PARENT,
				)
			lp.width = ViewGroup.LayoutParams.WRAP_CONTENT
			lp.height = ViewGroup.LayoutParams.MATCH_PARENT
			lp.gravity = Gravity.CENTER_VERTICAL
			viewToMove.layoutParams = lp
			viewToMove.visibility = View.VISIBLE

			if (index != null && index <= targetArea.childCount) {
				targetArea.addView(viewToMove, index)
			} else {
				targetArea.addView(viewToMove)
			}
			targetArea.requestLayout()
			scheduleHeightsUpdate()
		}

		if (isJetpackClock) {
			placeOngoingChip()
		}
	}

	private fun asDisableFlagsVisibilityModel(o: Any?): Any? =
		if (o != null && o.javaClass.name.endsWith("StatusBarDisableFlagsVisibilityModel")) o else null

	private val stringFormatter = StringFormatter()
	private val buildNumberStringFormatter = StringFormatter()

	private fun fullHeightLineBox(content: CharSequence): CharSequence =
		SpannableStringBuilder(ZERO_WIDTH_SPACE).append(content)

	private fun getFormattedString(dateFormat: String, small: Boolean, @Nullable @ColorInt textColor: Int?): CharSequence {
		if (dateFormat.isEmpty()) return ""

		val formatted = SpannableStringBuilder(stringFormatter.formatString(dateFormat))

		if (small) {
			val style: CharacterStyle = RelativeSizeSpan(0.7f)
			formatted.setSpan(style, 0, formatted.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
		}
		if (textColor != null) {
			formatted.setSpan(ForegroundColorSpan(textColor), 0, formatted.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
		}

		return formatted
	}
	//endregion

	//region callbacks
	fun interface ClockVisibilityCallback : Callback {
		fun OnVisibilityChanged(isVisible: Boolean)
	}

	private fun wifiVisibleChanged() {
		try {
			var hideListString = Settings.Secure.getString(
				getObjectField(mTunerService, "mContentResolver") as ContentResolver,
				ICON_HIDE_LIST,
			)

			if (CombineSignalIcons && mWifiVisible) {
				if (hideListString == null || hideListString.isEmpty()) {
					hideListString = "mobile"
				} else if (!hideListString.contains("mobile")) {
					hideListString = "$hideListString,mobile"
				}
			}
			@Suppress("UNCHECKED_CAST")
			val tunables = callMethod(getObjectField(mTunerService, "mTunableLookup"), "get", ICON_HIDE_LIST) as Set<Any?>

			val finalHideListString = hideListString
			mPhoneStatusbarView!!.post {
				for (tunable in tunables) {
					callMethod(tunable, "onTuningChanged", ICON_HIDE_LIST, finalHideListString)
				}
			}
		} catch (ignored: Throwable) {
		}
	}
	//endregion

	override fun onSaveHotReloadState(outState: MutableMap<String, Any?>) {
		// Framework objects only. Module-owned views (NetworkTraffic,
		// BatteryBarView) are deliberately not carried over: their classes come
		// from this generation's loader, so the next generation cannot cast
		// them. They are remembered as plain Views so the stale copy can be
		// detached instead of duplicated.
		outState["phoneStatusbarView"] = mPhoneStatusbarView
		outState["clockView"] = mClockView
		outState["systemIconArea"] = mSystemIconArea
		outState["statusbarStartSide"] = mStatusbarStartSide
		outState["statusbarEndSide"] = mStatusbarEndSide
		outState["centeredIconArea"] = mCenteredIconArea
		outState["notificationIconContainer"] = mNotificationIconContainer
		outState["notificationIconArea"] = mNotificationIconArea
		outState["notificationContainerContainer"] = mNotificationContainerContainer
		outState["leftVerticalSplitContainer"] = mLeftVerticalSplitContainer
		outState["leftExtraRowContainer"] = mLeftExtraRowContainer
		outState["jetpackClockView"] = mJetpackClockView
		outState["ongoingChipComposeView"] = mOngoingChipComposeView
		outState["clockContainer"] = mClockContainer
		outState["beforeClockView"] = mBeforeClockView
		outState["afterClockView"] = mAfterClockView
		outState["statusBarContents"] = mStatusBarContents
		outState["lastAppliedStatusBarHeight"] = mLastAppliedStatusBarHeight
		outState["origChipParent"] = origChipParent?.get()
		outState["origChipIndex"] = origChipIndex
		outState["shadeHeaderView"] = mShadeHeaderView
		outState["shadeHeaderController"] = mShadeHeaderController
		outState["shadeHeaderCustomPaddingApplied"] = mShadeHeaderCustomPaddingApplied
		outState["origShadePortraitStart"] = origShadePortraitStart
		outState["origShadePortraitEnd"] = origShadePortraitEnd
		outState["sbContentPaddingApplied"] = sbContentPaddingApplied
		outState["origSbPortraitStart"] = origSbPortraitStart
		outState["origSbPortraitEnd"] = origSbPortraitEnd
		outState["origSbLandscapeStart"] = origSbLandscapeStart
		outState["origSbLandscapeEnd"] = origSbLandscapeEnd
		outState["composePaddingVersionState"] = composePaddingVersionState
		outState["composePaddingVersion"] = composePaddingVersion
		outState["composeHeaderPaddingApplied"] = composeHeaderPaddingApplied
		outState["lastStatusBarRotation"] = lastStatusBarRotation
		synchronized(composePaddingBaseModifiers) {
			if (composePaddingBaseModifiers.isNotEmpty()) {
				val snapshot = IdentityHashMap<Any, Any>()
				for ((k, v) in composePaddingBaseModifiers) {
					k.ref.get()?.let { target -> snapshot[target] = v }
				}
				if (snapshot.isNotEmpty()) {
					outState["composePaddingBaseModifiers"] = snapshot
				}
			}
		}
		outState["aodNic"] = AODNIC
		outState["sbNic"] = SBNIC
		outState["nicView"] = mNicView?.get()
		outState["aodNicView"] = mAodNicView?.get()
		outState["iconController"] = mStatusBarIconController
		outState["commandQueue"] = mCommandQueue
		outState["tunerService"] = mTunerService
		outState["activityStarter"] = mActivityStarter
		outState["buildNumberInteractor"] = buildNumberInteractor
		outState["originalBuildNumberText"] = originalBuildNumberText
		outState["currentClockColor"] = currentClockColor
		outState["statusBarClockVisible"] = mStatusBarClockVisible
		outState["isJetpackClock"] = isJetpackClock
		outState["isLegacyStatusBar"] = isLegacyStatusBar
		outState["staleNetworkTraffic"] = networkTrafficSB
		outState["staleBatteryBar"] = if (BatteryBarView.hasInstance()) BatteryBarView.getInstance() else null
	}

	override fun onRestoreHotReloadState(savedState: Map<String, Any?>) {
		mPhoneStatusbarView = savedState["phoneStatusbarView"] as? FrameLayout
		mClockView = savedState["clockView"] as? TextView
		mSystemIconArea = savedState["systemIconArea"] as? LinearLayout
		mStatusbarStartSide = savedState["statusbarStartSide"] as? ViewGroup
		mStatusbarEndSide = savedState["statusbarEndSide"] as? ViewGroup
		mCenteredIconArea = savedState["centeredIconArea"] as? View
		mNotificationIconContainer = savedState["notificationIconContainer"] as? ViewGroup
		mNotificationIconArea = savedState["notificationIconArea"] as? ViewGroup
		mNotificationContainerContainer = savedState["notificationContainerContainer"] as? LinearLayout
		mLeftVerticalSplitContainer = savedState["leftVerticalSplitContainer"] as? FrameLayout
		mLeftExtraRowContainer = savedState["leftExtraRowContainer"] as? LinearLayout
		mJetpackClockView = savedState["jetpackClockView"] as? View
		mOngoingChipComposeView = savedState["ongoingChipComposeView"] as? View
		mClockContainer = savedState["clockContainer"] as? LinearLayout
		mBeforeClockView = savedState["beforeClockView"] as? TextView
		mAfterClockView = savedState["afterClockView"] as? TextView
		mStatusBarContents = savedState["statusBarContents"] as? View
		mLastAppliedStatusBarHeight = savedState["lastAppliedStatusBarHeight"] as? Int ?: 0
		origChipParent = (savedState["origChipParent"] as? ViewGroup)?.let { WeakReference(it) }
		origChipIndex = savedState["origChipIndex"] as? Int ?: 0
		mShadeHeaderView = savedState["shadeHeaderView"] as? View
		mShadeHeaderController = savedState["shadeHeaderController"]
		mShadeHeaderCustomPaddingApplied = savedState["shadeHeaderCustomPaddingApplied"] as? Boolean ?: false
		origShadePortraitStart = savedState["origShadePortraitStart"] as? Int
		origShadePortraitEnd = savedState["origShadePortraitEnd"] as? Int
		sbContentPaddingApplied = savedState["sbContentPaddingApplied"] as? Boolean ?: false
		origSbPortraitStart = savedState["origSbPortraitStart"] as? Int
		origSbPortraitEnd = savedState["origSbPortraitEnd"] as? Int
		origSbLandscapeStart = savedState["origSbLandscapeStart"] as? Int
		origSbLandscapeEnd = savedState["origSbLandscapeEnd"] as? Int
		composePaddingVersionState = savedState["composePaddingVersionState"]
		composePaddingVersion = savedState["composePaddingVersion"] as? Int ?: 0
		composeHeaderPaddingApplied = savedState["composeHeaderPaddingApplied"] as? Boolean ?: false
		lastStatusBarRotation = savedState["lastStatusBarRotation"] as? Int ?: -1
		@Suppress("UNCHECKED_CAST")
		(savedState["composePaddingBaseModifiers"] as? Map<Any, Any>)?.let { saved ->
			synchronized(composePaddingBaseModifiers) {
				composePaddingBaseModifiers.clear()
				for ((k, v) in saved) {
					composePaddingBaseModifiers[IdentityWeakKey(k)] = v
				}
			}
		}
		AODNIC = savedState["aodNic"]
		SBNIC = savedState["sbNic"]
		mNicView = (savedState["nicView"] as? View)?.let { WeakReference(it) }
		mAodNicView = (savedState["aodNicView"] as? View)?.let { view ->
			aodNicViewCache[view] = true
			WeakReference(view)
		}
		mStatusBarIconController = savedState["iconController"]
		mCommandQueue = savedState["commandQueue"]
		mTunerService = savedState["tunerService"]
		mActivityStarter = savedState["activityStarter"]
		buildNumberInteractor = savedState["buildNumberInteractor"]
		originalBuildNumberText = savedState["originalBuildNumberText"] as? String
		currentClockColor = savedState["currentClockColor"] as? Int ?: currentClockColor
		mStatusBarClockVisible = savedState["statusBarClockVisible"] as? Boolean ?: true
		isJetpackClock = savedState["isJetpackClock"] as? Boolean ?: isJetpackClock
		isLegacyStatusBar = savedState["isLegacyStatusBar"] as? Boolean ?: isLegacyStatusBar

		// A view owned by the retired generation is still attached to the live
		// hierarchy. Removing it here lets the new generation build its own
		// copy; leaving it would duplicate the indicator.
		removeStaleView(savedState["staleNetworkTraffic"])
		removeStaleView(savedState["staleBatteryBar"])

		attachNotificationHierarchyListener()
		attachChipHierarchyListeners()
		mPhoneStatusbarView?.let {
			it.removeOnLayoutChangeListener(phoneBarLayoutListener)
			it.addOnLayoutChangeListener(phoneBarLayoutListener)
		}
		mLeftVerticalSplitContainer?.let {
			it.removeOnLayoutChangeListener(splitContainerLayoutListener)
			it.addOnLayoutChangeListener(splitContainerLayoutListener)
		}
		mShadeHeaderView?.let {
			it.removeOnLayoutChangeListener(shadeHeaderLayoutListener)
			it.addOnLayoutChangeListener(shadeHeaderLayoutListener)
		}
		mOngoingChipComposeView?.let {
			it.removeOnLayoutChangeListener(ongoingChipLayoutListener)
			it.addOnLayoutChangeListener(ongoingChipLayoutListener)
		}
		registerCompanionFormatCallback()
		registerBuildNumberFormatCallback()
		if (isJetpackClock) {
			applyJetpackClockEffect()
			scheduleCompanionTick(restart = true)
		}
	}

	private fun removeStaleView(saved: Any?) {
		val view = saved as? View ?: return
		(view.parent as? ViewGroup)?.removeView(view)
	}

	override fun onUnloaded() {
		runCatching { mContext.unregisterReceiver(mAppProfileSwitchReceiver) }
		mPhoneStatusbarView?.removeOnLayoutChangeListener(phoneBarLayoutListener)
		mLeftVerticalSplitContainer?.removeOnLayoutChangeListener(splitContainerLayoutListener)
		mShadeHeaderView?.removeOnLayoutChangeListener(shadeHeaderLayoutListener)
		mOngoingChipComposeView?.removeOnLayoutChangeListener(ongoingChipLayoutListener)
		mPhoneStatusbarView?.removeCallbacks(mSetHeightsRunnable)
		reparentingViews.clear()
		mainHandler.removeCallbacksAndMessages(null)
		mJetpackClockView?.setRenderEffect(null)
		mJetpackClockView?.setPaddingRelative(0, 0, 0, 0)
		hasAppliedClockEffect = false
		lastClockEffectView = null
		StatusbarTextEffects.applyTo(mClockView, StatusbarTextEffects.EFFECT_NONE)
		StatusbarTextEffects.applyTo(mBeforeClockView, StatusbarTextEffects.EFFECT_NONE)
		StatusbarTextEffects.applyTo(mAfterClockView, StatusbarTextEffects.EFFECT_NONE)
		mClockView?.let { runCatching { removeAdditionalInstanceField(it, "stringFormatCallBack") } }
		mCompanionTickScheduled = false
		mCompanionFormatCallback = null
		mBuildNumberFormatCallback = null
		stringFormatter.release()
		buildNumberStringFormatter.release()
		buildNumberInteractor = null
		originalBuildNumberText = null
		aodNicViewCache.clear()
		nicMaxIconsField = null
		nicIsStaticLayoutField = null
		nicLogTagField = null
		nicUseIncreasedIconScaleField = null
		sbivGetIconScaleIncreasedMethod = null
		viewSetMeasuredDimensionMethod = null
		composeModifierMetaCache.clear()
		synchronized(composePaddingBaseModifiers) {
			composePaddingBaseModifiers.clear()
		}
		composeWrappedModifiers.clear()
		composeClickHandlers.clear()
		composePaddingVersionState = null
		localViewCompositionLocal = null
		localConfigurationCompositionLocal = null
		composerConsumeMethod = null
		clearDimenCaches()
		unregisterVoDataCallback()
		tmVoMethodsResolved = false
		tmIsWifiCallingAvailableMethod = null
		tmIsVolteAvailableMethod = null
	}

	fun interface StatusbarTextColorCallback {
		fun onTextColorChanged(textColor: Int)
	}
}
