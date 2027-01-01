package sh.siava.pixelxpert.xposed.inspector

import android.content.Context
import sh.siava.pixelxpert.Constants
import sh.siava.pixelxpert.ui.debug.model.AuditStatus
import sh.siava.pixelxpert.ui.debug.model.ModuleAuditResult
import sh.siava.pixelxpert.ui.debug.model.ProcessAuditReport
import sh.siava.pixelxpert.ui.debug.model.TargetAuditItem
import sh.siava.pixelxpert.xposed.modpacks.dialer.DialerDexResolver

/**
 * Single-pass reflection inspector for Google Dialer (`com.google.android.dialer`).
 *
 * Verifies the R8-resolved `AudioCaptureDisclaimerController` and
 * `RawInjectableAudio` targets used by `RecordingMessage`.
 */
object DialerInspector {

	fun inspect(context: Context, classLoader: ClassLoader?): ProcessAuditReport {
		val targets = DialerDexResolver.resolve(context, classLoader)

		val items = if (targets != null) {
			listOf(
				TargetAuditItem(
					name = "RawInjectableAudio(File) (Call Recording & Notes)",
					target = "${targets.rawAudioClass.name}(java.io.File)",
					status = AuditStatus.PRESENT,
					detail = "Implements ${targets.injectableAudioInterface.name}",
					utilized = true,
				),
				TargetAuditItem(
					name = "AudioCaptureDisclaimerController (Call Recording & Notes)",
					target = targets.controllerClass.name,
					status = AuditStatus.PRESENT,
					detail = "Resolved via Flogger anchor",
					utilized = true,
				),
				TargetAuditItem(
					name = "AudioCaptureDisclaimerController#playDisclaimer (Call Recording & Notes)",
					target = "${targets.controllerClass.name}#${targets.playMethod.name}",
					status = AuditStatus.PRESENT,
					detail = "Disclaimer=${targets.disclaimerInterface.name}#${targets.audioGetter.name}()",
					utilized = true,
				),
			)
		} else {
			listOf(
				TargetAuditItem(
					name = "RawInjectableAudio(File) (Call Recording & Notes)",
					target = "RawInjectableAudio(audioFile=",
					status = AuditStatus.ABSENT,
					detail = "Not resolved in Dialer DEX (legacy Resources/TTS fallback active)",
					utilized = false,
				),
				TargetAuditItem(
					name = "AudioCaptureDisclaimerController (Call Recording & Notes)",
					target = "com/android/dialer/incall/disclaimer/controller/internal/AudioCaptureDisclaimerController",
					status = AuditStatus.ABSENT,
					detail = "Not resolved in Dialer DEX (legacy Resources/TTS fallback active)",
					utilized = false,
				),
			)
		}

		return ProcessAuditReport(
			packageName = Constants.DIALER_PACKAGE,
			modules = listOf(
				ModuleAuditResult(
					moduleName = "Google Dialer",
					packageName = Constants.DIALER_PACKAGE,
					items = items,
				),
			),
		)
	}
}
