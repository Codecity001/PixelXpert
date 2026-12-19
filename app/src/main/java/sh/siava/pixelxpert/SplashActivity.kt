package sh.siava.pixelxpert

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.koin.android.ext.android.inject
import sh.siava.pixelxpert.BuildConfig
import sh.siava.pixelxpert.data.PrefStore
import sh.siava.pixelxpert.theme.PxnTheme
import sh.siava.pixelxpert.ui.components.AnimatedPixelXpertIcon
import sh.siava.pixelxpert.ui.components.SplashCheckState
import sh.siava.pixelxpert.util.ModuleInstaller
import sh.siava.pixelxpert.util.PixelGate
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * Launcher entry point: verify root, connect the root service, then admit.
 *
 * The first two checks are gated in sequence:
 *
 *  1. **Root permission** - [ModuleInstaller.hasRoot] off the main thread. A
 *     denial raises a dialog that can only be dismissed by exiting the process.
 *     The latch never counts down in that case, so the second check never starts.
 *
 *  2. **Root service** - waits for check 1, then binds libsu's root service
 *     through [PxnApp]. Only once it has settled do we proceed, after holding
 *     the screen for a second so it does not flash past.
 *
 *  3. **Pixel device** - [PixelGate], gated behind check 1 as well, and
 *     awaited by the handover so a refused device never reaches
 *     `MainActivity`. Asking here, not only at module install time, is what
 *     lets the app refuse on its own rather than depending on the installer
 *     having done so.
 *
 * Each row shows a spinner while running and swap to a tick or cross on
 * completion.
 *
 * The wait in step 2 is deliberately unbounded: a timeout would turn
 * "still connecting" into "failed".
 */
class SplashActivity : ComponentActivity() {

	private val store: PrefStore by inject()

	/** Counts down only when root is granted; stays at 1 on denial. */
	private val rootCheckPassed = CountDownLatch(1)

	private var rootState by mutableStateOf(SplashCheckState.RUNNING)
	private var serviceState by mutableStateOf(SplashCheckState.RUNNING)
	private var pixelState by mutableStateOf(SplashCheckState.RUNNING)

	/**
	 * Counts down once check 3 has settled, pass or fail.
	 *
	 * Check 3 cannot start before check 1 has granted root, because its one
	 * escape hatch is only readable through a root shell, and it must settle
	 * before the screen hands over - refusing the device is the whole point -
	 * so the handover awaits this alongside the root service.
	 */
	private val pixelCheckDone = CountDownLatch(1)

	/** Check 3's verdict; a non-null token means the device was refused. */
	@Volatile private var pixelReason: String? = null

	/** Counts down when the splash icon animation finishes its completion beat. */
	private val animationFinished = CountDownLatch(1)

	/** Tracked so [onDestroy] can interrupt a waiting handoff immediately. */
	@Volatile private var gateThread: Thread? = null

	/** Non-null once a check has failed; drives the blocking exit dialog. */
	private var failure by mutableStateOf<CharSequence?>(null)

	override fun onCreate(savedInstanceState: Bundle?) {
		super.onCreate(savedInstanceState)
		enableEdgeToEdge()

		// Captured before the background threads read it, and forwarded to
		// MainActivity so the updater handoffs still arrive.
		val received = intent

		thread(name = "pxn-splash-root") {
			val granted = ModuleInstaller.hasRoot()

			if (granted) {
				rootCheckPassed.countDown()
			} else {
				failure = getString(R.string.root_access_denied)
			}

			rootState = if (granted) SplashCheckState.DONE else SplashCheckState.FAILED
		}

		gateThread = thread(name = "pxn-splash-gate") {
			try {
				// Never satisfied when check 1 failed, so nothing beyond the
				// dialog happens - waiting here forever is deliberate.
				rootCheckPassed.await()

				val app = PxnApp.get()
				if (!app.rootServiceBound) {
					app.tryConnectRootService()
				}

				// Unbounded on purpose; see the class doc.
				app.rootServiceConnected.await()

				val connected = app.rootServiceConnected.count == 0L
				serviceState = if (connected) SplashCheckState.DONE else SplashCheckState.FAILED

				// Check 3 runs alongside this one, but the screen must not
				// hand over until it has answered: refusing the device is
				// the whole point of asking.
				pixelCheckDone.await()

				val reason = pixelReason
				if (connected && reason == null) {
					// Wait for the splash icon animation + brief resting beat, with a
					// bounded safety timeout so the activity can never hang.
					animationFinished.await(2200, TimeUnit.MILLISECONDS)
				} else {
					// Let the horizontal error shake play out before the exit dialog appears.
					Thread.sleep(450)
				}

				if (isFinishing || isDestroyed) return@thread

				when {
					!connected -> failure = getString(R.string.root_service_failed)

					reason == null -> {
						startActivity(
							Intent(this@SplashActivity, MainActivity::class.java).apply {
								received.extras?.let(::putExtras)
							},
						)
						finish()
					}

					else -> failure = if (BuildConfig.DEBUG) {
						getString(R.string.pixel_not_supported_debug, reason)
					} else {
						getString(R.string.pixel_not_supported)
					}
				}
			} catch (ignored: InterruptedException) {
			}
		}

		thread(name = "pxn-splash-pixel") {
			// The escape hatch sits somewhere only a root shell reaches, so
			// nothing here can be attempted until root has been granted.
			rootCheckPassed.await()

			val reason = PixelGate.evaluate()
			pixelReason = reason
			pixelState = if (reason == null) SplashCheckState.DONE else SplashCheckState.FAILED
			pixelCheckDone.countDown()
		}

		setContent {
			PxnTheme {
				val themedIcon = remember {
					runCatching { store.getBoolean("AlternativeThemedAppIcon", false) }
						.getOrDefault(false)
				}
				SplashContent(
					rootState = rootState,
					serviceState = serviceState,
					pixelState = pixelState,
					themed = themedIcon,
					failure = failure,
					onAnimationFinished = { animationFinished.countDown() },
					onExit = { System.exit(0) },
				)
			}
		}
	}

	override fun onDestroy() {
		animationFinished.countDown()
		gateThread?.interrupt()
		super.onDestroy()
	}
}

@Composable
private fun SplashContent(
	rootState: SplashCheckState,
	serviceState: SplashCheckState,
	pixelState: SplashCheckState,
	themed: Boolean,
	failure: CharSequence?,
	onAnimationFinished: () -> Unit,
	onExit: () -> Unit,
) {
	Column(
		modifier = Modifier
			.fillMaxSize()
			.padding(16.dp),
		verticalArrangement = Arrangement.Center,
		horizontalAlignment = Alignment.CenterHorizontally,
	) {
		AnimatedPixelXpertIcon(
			rootState = rootState,
			serviceState = serviceState,
			pixelState = pixelState,
			themed = themed,
			modifier = Modifier.size(120.dp),
			onAnimationFinished = onAnimationFinished,
		)

		Text(
			text = stringResource(R.string.app_name),
			fontSize = 34.sp,
			color = MaterialTheme.colorScheme.onSurface,
			modifier = Modifier.padding(bottom = 32.dp),
		)

		// IntrinsicSize.Max hugs the widest row, so the block is centred as
		// a whole, the rows share one width, and their icons stay aligned.
		Column(modifier = Modifier.width(IntrinsicSize.Max)) {
			CheckRow(
				label = stringResource(R.string.checking_root_permissions),
				state = rootState,
			)
			CheckRow(
				label = stringResource(R.string.connecting_root_service),
				state = serviceState,
			)
			CheckRow(
				label = stringResource(R.string.checking_pixel_device),
				state = pixelState,
			)
		}
	}

	if (failure != null) {
		// Non-cancelable: an empty onDismissRequest is what makes the back
		// gesture and outside taps do nothing. The only way out is the Exit
		// button.
		AlertDialog(
			onDismissRequest = {},
			confirmButton = {
				TextButton(onClick = onExit) {
					Text(stringResource(R.string.exit))
				}
			},
			text = { Text(failure.toString()) },
		)
	}
}

@Composable
private fun CheckRow(label: String, state: SplashCheckState, modifier: Modifier = Modifier) {
	Row(
		modifier = modifier
			.fillMaxWidth()
			.padding(vertical = 8.dp),
		verticalAlignment = Alignment.CenterVertically,
	) {
		when (state) {
			SplashCheckState.RUNNING -> CircularProgressIndicator(
				modifier = Modifier.size(32.dp),
				color = colorResource(R.color.launcher_accent),
			)

			// ic_success fills with launcher_accent itself, so no tint.
			SplashCheckState.DONE -> Icon(
				painter = painterResource(R.drawable.ic_success),
				contentDescription = null,
				modifier = Modifier.size(32.dp),
				tint = Color.Unspecified,
			)

			// ic_fail is a white glyph the XML tinted red; painterResource
			// does not carry that tint over, so apply it here.
			SplashCheckState.FAILED -> Icon(
				painter = painterResource(R.drawable.ic_fail),
				contentDescription = null,
				modifier = Modifier.size(32.dp),
				tint = Color(0xFFF44336),
			)
		}

		Text(
			text = label,
			color = MaterialTheme.colorScheme.onSurface,
			modifier = Modifier.padding(start = 8.dp),
		)
	}
}
