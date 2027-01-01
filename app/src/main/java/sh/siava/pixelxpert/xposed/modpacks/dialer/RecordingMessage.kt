package sh.siava.pixelxpert.xposed.modpacks.dialer

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Resources
import android.speech.tts.TextToSpeech
import io.github.libxposed.api.XposedModuleInterface
import sh.siava.pixelxpert.xposed.XPrefs.Xprefs
import sh.siava.pixelxpert.xposed.XposedModPack
import sh.siava.pixelxpert.xposed.annotations.DialerModPack
import sh.siava.pixelxpert.xposed.utils.reflection.ReflectedClass
import java.io.File
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Proxy
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Silences Google Dialer's call-recording and Call Notes (Fermat) disclosure
 * announcements without muting any other Dialer audio (Hold for Me, Call Screen,
 * Scam Detection, Audio Emoji, ringtones, or call voice) and without breaking
 * Call Notes recording/transcription.
 *
 * Primary path: hooks `AudioCaptureDisclaimerController`'s playback entry point
 * and swaps the disclaimer's `InjectableAudio` with a tiny valid silent PCM WAV
 * (`RawInjectableAudio`), so both local and remote streams complete cleanly.
 *
 * Fallback path (older pre-Fermat Dialer builds): intercepts `Resources` string
 * lookups and `TextToSpeech.speak` for known recording prompt texts.
 */
@Suppress("RedundantThrows")
@DialerModPack
class RecordingMessage(context: Context) : XposedModPack(context) {

	private companion object {
		private const val SILENT_WAV_NAME = "px_silent_prompt.wav"
		private const val WAV_SAMPLE_RATE = 16000
		private const val WAV_DURATION_MS = 50
		private const val WAV_DATA_BYTES = (WAV_SAMPLE_RATE * 2 * WAV_DURATION_MS) / 1000 // 1600 bytes
		private const val WAV_TOTAL_BYTES = 44 + WAV_DATA_BYTES

		@JvmStatic
		@Volatile
		private var removeRecodingMessage = false

		@JvmStatic
		private val matchedResourceIds: MutableSet<Int> = ConcurrentHashMap.newKeySet()

		@JvmStatic
		private val KNOWN_RESOURCE_NAMES = arrayOf(
			"call_recording_starting_voice",
			"call_recording_ending_voice",
			"call_recording_speaker_starting_voice",
			"call_recording_speaker_ending_voice",
			"call_notes_starting_voice",
			"call_notes_ending_voice",
		)

		@JvmStatic
		private fun isRecordingOrNotesText(text: String?): Boolean {
			if (text == null) return false
			val lower = text.lowercase(Locale.ROOT).trim()
			return lower.isEmpty() || lower.contains("recording") || lower.contains("recorded") ||
				lower.contains("call notes") || lower.contains("transcript") || lower.contains("transcrib") ||
				lower.contains("this call is being") || lower.contains("this call is now")
		}

		@JvmStatic
		private fun ensureSilentWav(context: Context): File? = runCatching {
			val file = File(context.codeCacheDir, SILENT_WAV_NAME)
			if (file.isFile && file.length() == WAV_TOTAL_BYTES.toLong()) return file

			val buf = ByteBuffer.allocate(WAV_TOTAL_BYTES).order(ByteOrder.LITTLE_ENDIAN)
			buf.put("RIFF".toByteArray(Charsets.US_ASCII))
			buf.putInt(WAV_TOTAL_BYTES - 8)
			buf.put("WAVE".toByteArray(Charsets.US_ASCII))
			buf.put("fmt ".toByteArray(Charsets.US_ASCII))
			buf.putInt(16) // PCM chunk size
			buf.putShort(1) // AudioFormat = PCM
			buf.putShort(1) // NumChannels = Mono
			buf.putInt(WAV_SAMPLE_RATE) // SampleRate = 16000 Hz
			buf.putInt(WAV_SAMPLE_RATE * 2) // ByteRate
			buf.putShort(2) // BlockAlign
			buf.putShort(16) // BitsPerSample
			buf.put("data".toByteArray(Charsets.US_ASCII))
			buf.putInt(WAV_DATA_BYTES)
			// Remaining WAV_DATA_BYTES are already 0 (digital silence)

			val tmp = File(context.codeCacheDir, "$SILENT_WAV_NAME.tmp")
			tmp.writeBytes(buf.array())
			if (!tmp.renameTo(file)) {
				file.writeBytes(buf.array())
				tmp.delete()
			}
			file
		}.getOrNull()
	}

	@Suppress("SENSELESS_COMPARISON")
	override fun onUnloaded() {
		matchedResourceIds.clear()
		DialerDexResolver.clearCache()
	}

	override fun onPreferenceUpdated(vararg key: String?) {
		removeRecodingMessage = Xprefs.getBoolean("DialerRemoveRecordMessage", false)
	}

	@Suppress("SENSELESS_COMPARISON")
	override fun onPackageLoaded(PRParam: XposedModuleInterface.PackageReadyParam) {
		val cl = PRParam?.classLoader
		if (cl != null) {
			ReflectedClass.setDefaultClassloader(cl)
		}

		val targetPkg = PRParam?.packageName ?: "com.google.android.dialer"

		startTrackedThread("px-dialer-disclaimer-init") {
			val targets = DialerDexResolver.resolve(mContext, cl)
			if (targets != null) {
				installDisclaimerControllerHook(targets, cl ?: mContext.classLoader)
			} else {
				log("AudioCaptureDisclaimerController not found; installing legacy fallback hooks")
				installLegacyFallbackHooks(targetPkg)
			}
		}
	}

	private fun installDisclaimerControllerHook(
		targets: DialerDexResolver.ResolvedTargets,
		classLoader: ClassLoader,
	) {
		ensureSilentWav(mContext)

		ReflectedClass.of(targets.controllerClass)
			.before(targets.playMethod)
			.run { param ->
				if (!removeRecodingMessage || param.args.isEmpty()) return@run
				val originalDisclaimer = param.args[0] ?: return@run
				val silentWav = ensureSilentWav(mContext) ?: return@run

				runCatching {
					val silentAudio = targets.rawAudioCtor.newInstance(silentWav)
					val proxy = Proxy.newProxyInstance(
						classLoader,
						arrayOf(targets.disclaimerInterface),
					) { _, method, args ->
						if (method == targets.audioGetter) {
							silentAudio
						} else {
							try {
								method.invoke(originalDisclaimer, *(args ?: emptyArray()))
							} catch (e: InvocationTargetException) {
								throw e.targetException
							}
						}
					}
					param.args[0] = proxy
				}.onFailure {
					log("Failed to substitute silent disclaimer audio: ${it.message}")
				}
			}
	}

	@SuppressLint("DiscouragedApi")
	private fun installLegacyFallbackHooks(targetPkg: String) {
		val res = mContext.resources
		for (resName in KNOWN_RESOURCE_NAMES) {
			val strId = res.getIdentifier(resName, "string", targetPkg)
			if (strId > 0) matchedResourceIds.add(strId)
		}

		if (matchedResourceIds.isNotEmpty()) {
			ReflectedClass.of(Resources::class.java).before("getText").run { param ->
				if (removeRecodingMessage && param.args.isNotEmpty() && param.args[0] is Int) {
					if (matchedResourceIds.contains(param.args[0] as Int)) param.setResult("")
				}
			}

			ReflectedClass.of(Resources::class.java).before("getString").run { param ->
				if (removeRecodingMessage && param.args.isNotEmpty() && param.args[0] is Int) {
					if (matchedResourceIds.contains(param.args[0] as Int)) param.setResult("")
				}
			}
		}

		val ttsClass = ReflectedClass.ofIfPossible("android.speech.tts.TextToSpeech")
		if (ttsClass.clazz != null) {
			ttsClass.before("speak").run { param ->
				if (removeRecodingMessage && param.args.isNotEmpty() && param.args[0] != null) {
					if (isRecordingOrNotesText(param.args[0].toString())) param.setResult(TextToSpeech.SUCCESS)
				}
			}
		}
	}
}
