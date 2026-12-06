package sh.siava.pixelxpert.xposed.utils.toolkit

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import sh.siava.pixelxpert.xposed.utils.reflection.Reflection

/**
 * Scales Quick Settings tile Compose `TextStyle` instances without mutating the
 * shared `MaterialTheme.typography` singletons in-place.
 */
object ComposeFontUtils {
	private const val SP_TYPE = 0x100000000L
	private const val TYPE_MASK = 0xFF00000000L
	private const val EPOCH_STATE_CLASS = "androidx.compose.runtime.ParcelableSnapshotMutableIntState"
	private val SPAN_FIELDS = arrayOf(
		"textForegroundStyle", "fontSize", "fontWeight", "fontStyle", "fontSynthesis",
		"fontFamily", "fontFeatureSettings", "letterSpacing", "baselineShift",
		"textGeometricTransform", "localeList", "background", "textDecoration",
		"shadow", "platformStyle", "drawStyle",
	)

	var TILE_LABEL_STYLE = "TextAppearance.TileDetailsEntryTitle"
	var TILE_SUBTITLE_STYLE = "TextAppearance.TileDetailsEntrySubTitle"

	private val mainHandler by lazy { Handler(Looper.getMainLooper()) }
	private var cachedLabel: Pair<Float, Any>? = null
	private var cachedSub: Pair<Float, Any>? = null
	private var scaleEpochState: Any? = null

	@SuppressLint("DiscouragedApi")
	fun scaleTileTextStyle(context: Context, textStyle: Any, labelScale: Float, secondaryLabelScale: Float): Any {
		if (textStyle === cachedLabel?.second || textStyle === cachedSub?.second) return textStyle

		return try {
			val spanStyle = Reflection.getObjectField(textStyle, "spanStyle") ?: return textStyle
			val fontSize = unpackSp(Reflection.getLongField(spanStyle, "fontSize")) ?: return textStyle
			val labelSp = ResourceTools.getSpTextSizeFromStyle(context, TILE_LABEL_STYLE) ?: 14f
			val subSp = ResourceTools.getSpTextSizeFromStyle(context, TILE_SUBTITLE_STYLE) ?: 12f

			val (scale, isPrimary) = when (fontSize) {
				labelSp -> labelScale to true
				subSp -> secondaryLabelScale to false
				else -> return textStyle
			}

			// Read inside LargeTileLabels so Compose recomposes tile labels on slider changes.
			touchEpochState(textStyle.javaClass.classLoader)
			if (scale == 1f) return textStyle

			val cached = if (isPrimary) cachedLabel else cachedSub
			if (cached != null && cached.first == scale) return cached.second

			val spanCtor = spanStyle.javaClass.declaredConstructors
				.first { it.parameterCount == 16 && !it.parameterTypes[0].isPrimitive }
				.apply { isAccessible = true }
			val styleCtor = textStyle.javaClass.declaredConstructors
				.first { it.parameterCount == 3 }
				.apply { isAccessible = true }
			val newSpan = spanCtor.newInstance(
				*Array(SPAN_FIELDS.size) { i ->
					val name = SPAN_FIELDS[i]
					if (name == "fontSize") packSp(fontSize * scale) else Reflection.getObjectField(spanStyle, name)
				},
			)
			styleCtor.newInstance(
				newSpan,
				Reflection.getObjectField(textStyle, "paragraphStyle"),
				Reflection.getObjectField(textStyle, "platformStyle"),
			).also { if (isPrimary) cachedLabel = scale to it else cachedSub = scale to it }
		} catch (_: Throwable) {
			textStyle
		}
	}

	fun invalidateScale(): Boolean {
		val state = scaleEpochState ?: return false
		mainHandler.post {
			runCatching {
				Reflection.callMethod(state, "setIntValue", (Reflection.callMethod(state, "getIntValue") as Int) + 1)
			}
		}
		return true
	}

	private fun touchEpochState(classLoader: ClassLoader?) {
		runCatching {
			val state = scaleEpochState ?: Class.forName(EPOCH_STATE_CLASS, false, classLoader)
				.getConstructor(Int::class.javaPrimitiveType)
				.newInstance(0)
				.also { scaleEpochState = it }
			Reflection.callMethod(state, "getIntValue")
		}
	}

	private fun unpackSp(packed: Long): Float? =
		if ((packed and TYPE_MASK) == SP_TYPE) Float.fromBits((packed and 0xFFFFFFFFL).toInt()) else null

	private fun packSp(sp: Float): Long = SP_TYPE or (sp.toRawBits().toLong() and 0xFFFFFFFFL)
}
