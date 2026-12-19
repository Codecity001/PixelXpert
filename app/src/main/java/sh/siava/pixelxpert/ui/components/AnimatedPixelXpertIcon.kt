package sh.siava.pixelxpert.ui.components

import android.content.res.Configuration
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import sh.siava.pixelxpert.BuildConfig
import sh.siava.pixelxpert.R
import sh.siava.pixelxpert.theme.PxnMotionScheme
import sh.siava.pixelxpert.theme.PxnTheme

/** Check state driving each stage of [AnimatedPixelXpertIcon]. */
internal enum class SplashCheckState { RUNNING, DONE, FAILED }

// Exact SVG path data copied verbatim from res/drawable/ic_launcher_foreground.xml.
private const val GEAR_PATH =
	"M11.994,16.5V23C12.299,23.004 12.601,22.889 12.832,22.658C13.019,22.47 13.103,22.281 13.223,21.775C13.343,21.273 13.438,21.075 13.648,20.89C14.06,20.526 14.645,20.485 15.086,20.79C15.158,20.84 15.351,21.036 15.517,21.227C15.975,21.757 16.191,21.888 16.676,21.867C16.883,21.858 16.97,21.821 17.104,21.758C17.458,21.593 17.699,21.224 17.758,20.879C17.782,20.735 17.781,20.553 17.678,20.138C17.542,19.59 17.53,19.469 17.592,19.235C17.686,18.882 17.915,18.6 18.231,18.448C18.241,18.443 18.221,18.453 18.231,18.448C18.36,18.385 18.478,18.328 18.655,18.32C18.888,18.31 18.947,18.331 19.258,18.448C19.304,18.465 19.356,18.484 19.414,18.506C19.924,18.693 20.108,18.727 20.361,18.68C20.738,18.61 21.034,18.388 21.204,18.049C21.301,17.853 21.328,17.715 21.328,17.523C21.328,17.309 21.299,17.191 21.22,17.029C21.168,16.924 21.004,16.707 20.819,16.499C20.644,16.304 20.447,16.031 20.402,15.939C20.395,15.924 20.409,15.952 20.402,15.939C20.342,15.819 20.309,15.752 20.309,15.495C20.309,15.236 20.371,15.112 20.439,14.977C20.449,14.958 20.427,15.001 20.439,14.977C20.63,14.588 20.959,14.368 21.431,14.313C22.037,14.243 22.157,14.22 22.335,14.136C22.761,13.936 23.013,13.493 23,13.035H16.38C15.913,15.022 14.123,16.5 11.994,16.5C11.996,16.5 11.992,16.5 11.994,16.5Z"
private const val PIVOT_PATH =
	"M13.5,12C13.5,12.828 12.828,13.5 12,13.5C11.172,13.5 10.5,12.828 10.5,12C10.5,11.172 11.172,10.5 12,10.5C12.828,10.5 13.5,11.172 13.5,12Z"
private const val WRENCH_HEAD_PATH =
	"M16.275,9.125L14.703,10.697C14.406,10.081 13.904,9.582 13.286,9.289L14.875,7.7L14.179,7.003C13.983,6.808 13.983,6.492 14.179,6.296L15.225,5.25L13.454,3.478C13.258,3.283 13.256,2.962 13.481,2.802C13.665,2.671 13.863,2.562 14.075,2.475C14.442,2.325 14.825,2.25 15.225,2.25C15.625,2.25 16.004,2.325 16.363,2.475C16.721,2.625 17.042,2.841 17.325,3.125L20.521,6.321C20.717,6.517 20.717,6.833 20.521,7.028L19.475,8.075H22.3L22.646,8.421C22.842,8.617 22.842,8.933 22.646,9.128L19.804,11.971C19.608,12.167 19.292,12.167 19.097,11.971L18.75,11.625V8.8L17.704,9.846C17.508,10.042 17.192,10.042 16.997,9.846L16.275,9.125Z"
private const val WRENCH_HANDLE_PATH =
	"M10.732,14.719L7.901,17.55V18.768C7.901,18.9 7.849,19.028 7.755,19.121L5.23,21.646C5.035,21.841 4.718,21.841 4.523,21.646L2.405,19.528C2.21,19.333 2.21,19.017 2.405,18.821L4.93,16.296C5.024,16.202 5.151,16.15 5.284,16.15H6.501L9.315,13.336C9.617,13.942 10.118,14.432 10.732,14.719Z"
private const val DROID_PATH =
	"M12,2C10.687,2 9.386,2.259 8.173,2.761C7.191,3.168 6.282,3.728 5.479,4.419L4.569,3.508C4.276,3.215 3.801,3.215 3.508,3.508C3.215,3.801 3.215,4.276 3.508,4.569L4.418,5.479C3.728,6.282 3.168,7.191 2.761,8.173C2.387,9.077 2.148,10.03 2.05,11H9.171C9.583,9.835 10.694,9 12,9V2Z"
private const val EYE_PATH =
	"M7.987,9.518C8.816,9.518 9.487,8.846 9.487,8.018C9.487,7.189 8.816,6.518 7.987,6.518C7.159,6.518 6.487,7.189 6.487,8.018C6.487,8.846 7.159,9.518 7.987,9.518Z"

private const val VECTOR_VIEWPORT_SIZE = 24f
private const val VECTOR_FILL_FRACTION = 0.88f
private const val WRENCH_SLIDE_OFFSET = 3.4f
private const val PHASE_STAGGER_MS = 260L
private const val GEAR_TO_POP_DELAY_MS = 340L
private const val POST_ANIMATION_HOLD_MS = 250L
private const val EASTER_EGG_TAP_TARGET = 7
private const val EASTER_EGG_RESET_MS = 3000L

private val CENTER_PIVOT = Offset(12f, 12f)
private val DROID_PIVOT = Offset(10.5f, 10.5f)
private val EYE_PIVOT = Offset(7.987f, 8.018f)
private val CLASSIC_DROID_COLOR = Color(0xFF3DDC84)
private val CLASSIC_GEAR_COLOR = Color(0xFF4285F4)

private class ParsedIconPaths {
	val gear: Path = parse(GEAR_PATH)
	val pivot: Path = parse(PIVOT_PATH)
	val wrenchHead: Path = parse(WRENCH_HEAD_PATH)
	val wrenchHandle: Path = parse(WRENCH_HANDLE_PATH)
	val droid: Path = parse(DROID_PATH, PathFillType.EvenOdd)
	val eye: Path = parse(EYE_PATH, PathFillType.EvenOdd)

	private fun parse(data: String, fillType: PathFillType = PathFillType.NonZero): Path =
		PathParser().parsePathString(data).toPath().apply { this.fillType = fillType }
}

private suspend fun failShake(shake: Animatable<Float, *>, eyeScaleY: Animatable<Float, *>, reduced: Boolean) {
	if (reduced) {
		eyeScaleY.snapTo(0.28f)
		shake.snapTo(0f)
		return
	}
	coroutineScope {
		launch { eyeScaleY.animateTo(0.28f, tween(160)) }
		launch {
			shake.animateTo(-4f, tween(70))
			shake.animateTo(4f, tween(80))
			shake.animateTo(-2.5f, tween(80))
			shake.animateTo(2f, tween(75))
			shake.animateTo(0f, tween(75))
		}
	}
}

/**
 * Bare-vector animated PixelXpert icon driven by the three check stages.
 * No circular background disc is drawn; the Bugdroid eye uses [BlendMode.Clear]
 * inside an offscreen layer so it stays transparently cut out on any surface.
 */
@Composable
internal fun AnimatedPixelXpertIcon(
	rootState: SplashCheckState,
	serviceState: SplashCheckState,
	pixelState: SplashCheckState,
	themed: Boolean,
	modifier: Modifier = Modifier,
	onAnimationFinished: () -> Unit = {},
) {
	val appContext = LocalContext.current.applicationContext
	val currentOnFinished by rememberUpdatedState(onAnimationFinished)
	val paths = remember { ParsedIconPaths() }
	val reduced = remember(appContext) {
		runCatching {
			Settings.Global.getFloat(appContext.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
		}.getOrDefault(false)
	}

	val fgColor = colorResource(R.color.launcher_fg)
	val errorColor = colorResource(R.color.error)
	val pivotColor = if (rootState == SplashCheckState.FAILED) errorColor else fgColor
	val droidColor = if (rootState == SplashCheckState.FAILED) errorColor else {
		if (themed) colorResource(R.color.launcher_accent) else CLASSIC_DROID_COLOR
	}
	val wrenchColor = if (serviceState == SplashCheckState.FAILED) errorColor else fgColor
	val gearColor = if (pixelState == SplashCheckState.FAILED) errorColor else {
		if (themed) colorResource(R.color.launcher_accent_variant) else CLASSIC_GEAR_COLOR
	}

	val pivotPopScale = remember { Animatable(0f) }
	val pivotAlpha = remember { Animatable(0f) }
	val pivotPulseScale = remember { Animatable(1f) }
	val pivotPulseAlpha = remember { Animatable(1f) }
	val droidRotation = remember { Animatable(26f) }
	val droidScale = remember { Animatable(0.55f) }
	val droidAlpha = remember { Animatable(0f) }
	val eyeScaleY = remember { Animatable(0.08f) }
	val wrenchSlide = remember { Animatable(0f) }
	val wrenchScale = remember { Animatable(0.3f) }
	val wrenchAlpha = remember { Animatable(0f) }
	val gearRotation = remember { Animatable(-30f) }
	val gearScale = remember { Animatable(0.55f) }
	val gearAlpha = remember { Animatable(0f) }
	val containerScale = remember { Animatable(1f) }
	val shakeOffsetDp = remember { Animatable(0f) }

	var phase1StartMs by remember { mutableLongStateOf(0L) }
	var phase2StartMs by remember { mutableLongStateOf(0L) }
	var notifiedFinished by remember { mutableStateOf(false) }

	val anyFailed = rootState == SplashCheckState.FAILED ||
		serviceState == SplashCheckState.FAILED ||
		pixelState == SplashCheckState.FAILED
	val isAnyFailed by rememberUpdatedState(anyFailed)
	val allDone = rootState == SplashCheckState.DONE &&
		serviceState == SplashCheckState.DONE &&
		pixelState == SplashCheckState.DONE
	val isPulsing = !reduced && !anyFailed && !allDone

	LaunchedEffect(Unit) {
		if (reduced) {
			pivotPopScale.snapTo(1f)
			pivotAlpha.snapTo(1f)
		} else {
			coroutineScope {
				launch { pivotPopScale.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 420f)) }
				launch { pivotAlpha.animateTo(1f, tween(220)) }
			}
		}
	}

	LaunchedEffect(isPulsing) {
		if (isPulsing) {
			while (true) {
				coroutineScope {
					launch { pivotPulseScale.animateTo(1.20f, tween(450, easing = FastOutSlowInEasing)) }
					launch { pivotPulseAlpha.animateTo(1f, tween(450, easing = FastOutSlowInEasing)) }
				}
				coroutineScope {
					launch { pivotPulseScale.animateTo(0.90f, tween(450, easing = FastOutSlowInEasing)) }
					launch { pivotPulseAlpha.animateTo(0.68f, tween(450, easing = FastOutSlowInEasing)) }
				}
			}
		} else if (reduced) {
			pivotPulseScale.snapTo(1f)
			pivotPulseAlpha.snapTo(1f)
		} else {
			coroutineScope {
				launch { pivotPulseScale.animateTo(1f, tween(180)) }
				launch { pivotPulseAlpha.animateTo(1f, tween(180)) }
			}
		}
	}

	LaunchedEffect(rootState) {
		when (rootState) {
			SplashCheckState.RUNNING -> Unit
			SplashCheckState.DONE -> {
				phase1StartMs = SystemClock.elapsedRealtime()
				if (reduced) {
					droidRotation.snapTo(0f); droidScale.snapTo(1f); droidAlpha.snapTo(1f); eyeScaleY.snapTo(1f)
				} else {
					coroutineScope {
						launch { droidRotation.animateTo(0f, spring(dampingRatio = 0.65f, stiffness = 360f)) }
						launch { droidScale.animateTo(1f, spring(dampingRatio = 0.65f, stiffness = 360f)) }
						launch { droidAlpha.animateTo(1f, tween(260, easing = PxnMotionScheme.emphasized)) }
						launch {
							eyeScaleY.animateTo(1f, tween(200))
							delay(80L)
							if (!isAnyFailed) {
								eyeScaleY.animateTo(0.1f, tween(110))
								eyeScaleY.animateTo(1f, tween(120))
							}
						}
					}
				}
			}
			SplashCheckState.FAILED -> {
				if (reduced) {
					droidRotation.snapTo(0f); droidScale.snapTo(1f); droidAlpha.snapTo(1f)
					failShake(shakeOffsetDp, eyeScaleY, true)
				} else {
					coroutineScope {
						launch { droidRotation.animateTo(0f, spring(dampingRatio = 0.65f, stiffness = 360f)) }
						launch { droidScale.animateTo(1f, spring(dampingRatio = 0.65f, stiffness = 360f)) }
						launch { droidAlpha.animateTo(1f, tween(220)) }
						launch { failShake(shakeOffsetDp, eyeScaleY, false) }
					}
				}
			}
		}
	}

	LaunchedEffect(serviceState) {
		when (serviceState) {
			SplashCheckState.RUNNING -> Unit
			SplashCheckState.DONE -> {
				if (!reduced) {
					val wait = if (phase1StartMs > 0L) {
						(PHASE_STAGGER_MS - (SystemClock.elapsedRealtime() - phase1StartMs)).coerceAtLeast(0L)
					} else {
						PHASE_STAGGER_MS
					}
					if (wait > 0L) delay(wait)
				}
				phase2StartMs = SystemClock.elapsedRealtime()
				if (reduced) {
					wrenchSlide.snapTo(1f); wrenchScale.snapTo(1f); wrenchAlpha.snapTo(1f)
				} else {
					coroutineScope {
						launch { wrenchSlide.animateTo(1f, spring(dampingRatio = 0.68f, stiffness = 380f)) }
						launch { wrenchScale.animateTo(1f, spring(dampingRatio = 0.68f, stiffness = 380f)) }
						launch { wrenchAlpha.animateTo(1f, tween(240, easing = PxnMotionScheme.emphasized)) }
					}
				}
			}
			SplashCheckState.FAILED -> {
				if (reduced) {
					wrenchSlide.snapTo(1f); wrenchScale.snapTo(1f); wrenchAlpha.snapTo(1f)
					failShake(shakeOffsetDp, eyeScaleY, true)
				} else {
					coroutineScope {
						launch { wrenchSlide.animateTo(1f, spring(dampingRatio = 0.68f, stiffness = 380f)) }
						launch { wrenchScale.animateTo(1f, spring(dampingRatio = 0.68f, stiffness = 380f)) }
						launch { wrenchAlpha.animateTo(1f, tween(220)) }
						launch { failShake(shakeOffsetDp, eyeScaleY, false) }
					}
				}
			}
		}
	}

	// Gate Phase 3 on serviceState DONE so parallel threads never invert order.
	val readyForPhase3 = pixelState == SplashCheckState.FAILED ||
		(pixelState == SplashCheckState.DONE && serviceState == SplashCheckState.DONE)

	LaunchedEffect(readyForPhase3, pixelState) {
		if (!readyForPhase3) return@LaunchedEffect
		when (pixelState) {
			SplashCheckState.RUNNING -> Unit
			SplashCheckState.DONE -> {
				if (!reduced) {
					val wait = if (phase2StartMs > 0L) {
						(PHASE_STAGGER_MS - (SystemClock.elapsedRealtime() - phase2StartMs)).coerceAtLeast(0L)
					} else {
						PHASE_STAGGER_MS * 2
					}
					if (wait > 0L) delay(wait)
				}
				if (reduced) {
					gearRotation.snapTo(0f); gearScale.snapTo(1f); gearAlpha.snapTo(1f)
					delay(POST_ANIMATION_HOLD_MS)
					if (!notifiedFinished) { notifiedFinished = true; currentOnFinished() }
				} else {
					coroutineScope {
						launch { gearRotation.animateTo(0f, spring(dampingRatio = 0.65f, stiffness = 360f)) }
						launch { gearScale.animateTo(1f, spring(dampingRatio = 0.65f, stiffness = 360f)) }
						launch { gearAlpha.animateTo(1f, tween(240, easing = PxnMotionScheme.emphasized)) }
						launch {
							delay(GEAR_TO_POP_DELAY_MS)
							coroutineScope {
								launch {
									containerScale.animateTo(1.06f, tween(140))
									containerScale.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = 420f))
								}
								launch { eyeScaleY.animateTo(0.1f, tween(110)); eyeScaleY.animateTo(1f, tween(120)) }
							}
							delay(POST_ANIMATION_HOLD_MS)
							if (!notifiedFinished) { notifiedFinished = true; currentOnFinished() }
						}
					}
				}
			}
			SplashCheckState.FAILED -> {
				if (reduced) {
					gearRotation.snapTo(0f); gearScale.snapTo(1f); gearAlpha.snapTo(1f)
					failShake(shakeOffsetDp, eyeScaleY, true)
				} else {
					coroutineScope {
						launch { gearRotation.animateTo(0f, spring(dampingRatio = 0.65f, stiffness = 360f)) }
						launch { gearScale.animateTo(1f, spring(dampingRatio = 0.65f, stiffness = 360f)) }
						launch { gearAlpha.animateTo(1f, tween(220)) }
						launch { failShake(shakeOffsetDp, eyeScaleY, false) }
					}
				}
			}
		}
	}

	Canvas(
		modifier = modifier.graphicsLayer {
			compositingStrategy = CompositingStrategy.Offscreen
			scaleX = containerScale.value
			scaleY = containerScale.value
			translationX = shakeOffsetDp.value * density
		},
	) {
		val vectorScale = (size.minDimension * VECTOR_FILL_FRACTION) / VECTOR_VIEWPORT_SIZE
		val inset = (size.minDimension - VECTOR_VIEWPORT_SIZE * vectorScale) / 2f

		withTransform({
			translate(left = inset, top = inset)
			scale(scaleX = vectorScale, scaleY = vectorScale, pivot = Offset.Zero)
		}) {
			// 1. Bugdroid head + immediate BlendMode.Clear eye cutout so it only punches the head.
			if (droidAlpha.value > 0.001f) {
				withTransform({
					rotate(degrees = droidRotation.value, pivot = DROID_PIVOT)
					scale(scaleX = droidScale.value, scaleY = droidScale.value, pivot = DROID_PIVOT)
				}) {
					drawPath(path = paths.droid, color = droidColor, alpha = droidAlpha.value)
					withTransform({ scale(scaleX = 1f, scaleY = eyeScaleY.value, pivot = EYE_PIVOT) }) {
						drawPath(path = paths.eye, color = Color.Black, alpha = droidAlpha.value, blendMode = BlendMode.Clear)
					}
				}
			}
			// 2. Bottom-right quarter gear.
			if (gearAlpha.value > 0.001f) {
				withTransform({
					rotate(degrees = gearRotation.value, pivot = CENTER_PIVOT)
					scale(scaleX = gearScale.value, scaleY = gearScale.value, pivot = CENTER_PIVOT)
				}) {
					drawPath(path = paths.gear, color = gearColor, alpha = gearAlpha.value)
				}
			}
			// 3. Diagonal wrench halves.
			if (wrenchAlpha.value > 0.001f) {
				val slide = WRENCH_SLIDE_OFFSET * (1f - wrenchSlide.value)
				withTransform({
					translate(left = -slide, top = slide)
					scale(scaleX = wrenchScale.value, scaleY = wrenchScale.value, pivot = CENTER_PIVOT)
				}) {
					drawPath(path = paths.wrenchHead, color = wrenchColor, alpha = wrenchAlpha.value)
				}
				withTransform({
					translate(left = slide, top = -slide)
					scale(scaleX = wrenchScale.value, scaleY = wrenchScale.value, pivot = CENTER_PIVOT)
				}) {
					drawPath(path = paths.wrenchHandle, color = wrenchColor, alpha = wrenchAlpha.value)
				}
			}
			// 4. Center pivot dot.
			val totalPivotScale = pivotPopScale.value * pivotPulseScale.value
			val totalPivotAlpha = pivotAlpha.value * pivotPulseAlpha.value
			if (totalPivotAlpha > 0.001f && totalPivotScale > 0.001f) {
				withTransform({ scale(scaleX = totalPivotScale, scaleY = totalPivotScale, pivot = CENTER_PIVOT) }) {
					drawPath(path = paths.pivot, color = pivotColor, alpha = totalPivotAlpha)
				}
			}
		}
	}
}

/**
 * Settings tab header that reuses the exact [AnimatedPixelXpertIcon] splash
 * animation and opens the Hook Audit report after 7 taps.
 */
@Composable
internal fun SettingsHeroHeader(
	themed: Boolean,
	onOpenHookAudit: () -> Unit,
	modifier: Modifier = Modifier,
) {
	val haptic = LocalHapticFeedback.current
	val currentOnOpenHookAudit by rememberUpdatedState(onOpenHookAudit)
	val interactionSource = remember { MutableInteractionSource() }
	var tapCount by remember { mutableIntStateOf(0) }
	var lastTapMs by remember { mutableLongStateOf(0L) }

	LaunchedEffect(tapCount) {
		if (tapCount > 0) {
			delay(EASTER_EGG_RESET_MS)
			tapCount = 0
		}
	}

	val remaining = (EASTER_EGG_TAP_TARGET - tapCount).coerceAtLeast(1)

	Column(
		modifier = modifier.fillMaxWidth().padding(top = 20.dp, bottom = 12.dp),
		horizontalAlignment = Alignment.CenterHorizontally,
	) {
		AnimatedPixelXpertIcon(
			rootState = SplashCheckState.DONE,
			serviceState = SplashCheckState.DONE,
			pixelState = SplashCheckState.DONE,
			themed = themed,
			modifier = Modifier
				.size(116.dp)
				.clickable(interactionSource = interactionSource, indication = null) {
					val now = SystemClock.elapsedRealtime()
					val next = if (now - lastTapMs > EASTER_EGG_RESET_MS) 1 else tapCount + 1
					lastTapMs = now
					if (next >= EASTER_EGG_TAP_TARGET) {
						tapCount = 0
						haptic.performHapticFeedback(HapticFeedbackType.LongPress)
						currentOnOpenHookAudit()
					} else {
						tapCount = next
						haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
					}
				},
		)

		Spacer(Modifier.height(10.dp))
		Text(
			text = stringResource(R.string.app_name),
			style = MaterialTheme.typography.headlineSmall,
			fontWeight = FontWeight.Medium,
			color = MaterialTheme.colorScheme.onSurface,
		)
		Spacer(Modifier.height(6.dp))
		Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {
			Text(
				text = "v${BuildConfig.VERSION_NAME}",
				style = MaterialTheme.typography.labelMedium,
				color = MaterialTheme.colorScheme.onSecondaryContainer,
				modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
			)
		}
		// Fixed height prevents rows below from shifting when the hint appears.
		Box(modifier = Modifier.height(22.dp).padding(top = 4.dp), contentAlignment = Alignment.Center) {
			// Fully qualified: inside Column > Box the ColumnScope overload would otherwise
			// be picked via the outer implicit receiver, which Compose's DSL marker forbids.
			androidx.compose.animation.AnimatedVisibility(
				visible = tapCount in 4 until EASTER_EGG_TAP_TARGET,
				enter = fadeIn(tween(150)),
				exit = fadeOut(tween(250)),
			) {
				Text(
					text = pluralStringResource(R.plurals.hook_audit_easter_egg_steps, remaining, remaining),
					style = MaterialTheme.typography.labelSmall,
					color = MaterialTheme.colorScheme.onSurfaceVariant,
				)
			}
		}
	}
}

@Preview(name = "Splash Classic Light", showBackground = true)
@Composable
private fun PreviewSplashIcon() {
	PxnTheme(darkTheme = false) {
		AnimatedPixelXpertIcon(
			rootState = SplashCheckState.DONE,
			serviceState = SplashCheckState.DONE,
			pixelState = SplashCheckState.DONE,
			themed = false,
			modifier = Modifier.size(120.dp),
		)
	}
}

@Preview(name = "Settings Hero Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PreviewSettingsHeroDark() {
	PxnTheme(darkTheme = true) {
		SettingsHeroHeader(themed = true, onOpenHookAudit = {})
	}
}
