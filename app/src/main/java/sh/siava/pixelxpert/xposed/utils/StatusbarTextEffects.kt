package sh.siava.pixelxpert.xposed.utils

import android.graphics.BlendMode
import android.graphics.Color
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RenderEffect
import android.graphics.Shader
import android.widget.TextView

/**
 * Shared density-scaled text shadow and outline effects for status bar clocks
 * and the network traffic indicator.
 */
object StatusbarTextEffects {
	const val EFFECT_NONE = 0
	const val EFFECT_DROP_SHADOW = 1
	const val EFFECT_OUTLINE = 2

	private const val SHADOW_COLOR = 0x99000000.toInt()

	fun applyTo(textView: TextView?, effect: Int) {
		val tv = textView ?: return
		val density = tv.resources?.displayMetrics?.density ?: return
		when (effect) {
			EFFECT_DROP_SHADOW -> tv.setShadowLayer(1.0f * density, 0.5f * density, 0.75f * density, SHADOW_COLOR)
			EFFECT_OUTLINE -> tv.setShadowLayer(0.75f * density, 0f, 0f, Color.BLACK)
			else -> tv.setShadowLayer(0f, 0f, 0f, 0)
		}
		tv.invalidate()
	}

	fun buildRenderEffect(color: Int?, effect: Int, density: Float): RenderEffect? {
		val foreground = color?.let {
			RenderEffect.createColorFilterEffect(PorterDuffColorFilter(it, PorterDuff.Mode.SRC_IN))
		}
		return try {
			when (effect) {
				EFFECT_DROP_SHADOW -> {
					val radius = (1.0f * density).coerceAtLeast(0.5f)
					val blur = RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.DECAL)
					val tinted = RenderEffect.createColorFilterEffect(
						PorterDuffColorFilter(SHADOW_COLOR, PorterDuff.Mode.SRC_IN),
						blur,
					)
					val offsetShadow = RenderEffect.createOffsetEffect(0.5f * density, 0.75f * density, tinted)
					val fg = foreground ?: RenderEffect.createOffsetEffect(0f, 0f)
					RenderEffect.createBlendModeEffect(offsetShadow, fg, BlendMode.SRC_OVER)
				}

				EFFECT_OUTLINE -> {
					val radius = (0.75f * density).coerceAtLeast(0.5f)
					val blur = RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.DECAL)
					val outline = RenderEffect.createColorFilterEffect(
						PorterDuffColorFilter(Color.BLACK, PorterDuff.Mode.SRC_IN),
						blur,
					)
					val fg = foreground ?: RenderEffect.createOffsetEffect(0f, 0f)
					RenderEffect.createBlendModeEffect(outline, fg, BlendMode.SRC_OVER)
				}

				else -> foreground
			}
		} catch (_: Throwable) {
			foreground
		}
	}
}
