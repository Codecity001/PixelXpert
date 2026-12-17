package sh.siava.pixelxpert.ui.update

import android.app.PendingIntent
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Environment
import android.os.SystemClock
import android.provider.MediaStore
import android.text.format.Formatter
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.google.gson.JsonParser
import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import sh.siava.pixelxpert.BuildConfig
import sh.siava.pixelxpert.Constants
import sh.siava.pixelxpert.MainActivity
import sh.siava.pixelxpert.R
import sh.siava.pixelxpert.data.PrefStore
import sh.siava.pixelxpert.util.ModuleInstaller
import sh.siava.pixelxpert.util.ModuleVersion
import sh.siava.pixelxpert.util.Restarter
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Release channel manifests, one per channel. */
private const val STABLE_UPDATES_URL =
	"https://raw.githubusercontent.com/Codecity001/PixelXpert/stable/latestStable.json"
private const val CANARY_UPDATES_URL =
	"https://raw.githubusercontent.com/Codecity001/PixelXpert/canary/latestCanary.json"

/**
 * Taps on the installed-version line that open the hidden update-source box.
 *
 * The count is cumulative rather than time-boxed: the line carried no click
 * handler at all before this, so nothing but a deliberate run of taps can
 * reach it, and a window would only make the control harder to hit on a slow
 * device.
 */
private const val SOURCE_TAP_LIMIT: Int = 15

private const val TAG = "UpdateScreen"

/**
 * What the channel manifest advertised.
 *
 * Internal rather than private so the scheduled AutoUpdate worker can run the
 * same check the Update button does, instead of growing a second copy of it.
 */
internal data class UpdateInfo(
	val version: String?,
	val versionCode: Int?,
	val zipUrl: String?,
	val changelog: String?,
)

internal sealed class UpdateDownloadState {
	data object Idle : UpdateDownloadState()

	data class Downloading(
		val versionCode: Int,
		val bytesRead: Long,
		val totalBytes: Long,
	) : UpdateDownloadState() {
		val progress: Float?
			get() = if (totalBytes > 0L) (bytesRead.toFloat() / totalBytes).coerceIn(0f, 1f) else null
	}

	data class Downloaded(val versionCode: Int, val filePath: String) : UpdateDownloadState()

	data class Installing(val versionCode: Int?) : UpdateDownloadState()

	data object Installed : UpdateDownloadState()

	data class Failed(val versionCode: Int?, val message: String) : UpdateDownloadState()
}

/**
 * App-scoped update downloader & installer.
 *
 * Keeps downloads alive across Compose tab/screen switches, streams directly
 * with explicit HTTP timeouts and redirect handling instead of delegating to
 * Android `DownloadManager`, publishes completed archives to the public
 * `Downloads` folder via `MediaStore.Downloads`, and retains them after
 * installation.
 */
internal object UpdateDownloader {
	private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
	private val _state = MutableStateFlow<UpdateDownloadState>(UpdateDownloadState.Idle)
	val state: StateFlow<UpdateDownloadState> = _state.asStateFlow()

	@Volatile
	private var activeJob: Job? = null

	fun startDownload(context: Context, zipUrl: String, versionCode: Int) {
		val appContext = context.applicationContext
		activeJob?.cancel()
		_state.value = UpdateDownloadState.Downloading(versionCode, 0L, -1L)

		lateinit var job: Job
		job = scope.launch {
			val updatesDir = File(appContext.cacheDir, "updates").apply { mkdirs() }
			val partFile = File(updatesDir, "PixelXpert-$versionCode.zip.part")
			val targetFile = File(updatesDir, "PixelXpert-$versionCode.zip")
			try {
				updatesDir.listFiles()?.forEach { it.delete() }
				val conn = openHttpConnection(zipUrl, connectTimeoutMs = 15_000, readTimeoutMs = 30_000)
				var bytesRead = 0L
				val totalBytes = conn.contentLengthLong
				try {
					conn.inputStream.use { input ->
						FileOutputStream(partFile).use { output ->
							val buffer = ByteArray(32 * 1024)
							var lastEmitMs = 0L
							var lastEmitBytes = 0L
							while (true) {
								currentCoroutineContext().ensureActive()
								val read = input.read(buffer)
								if (read == -1) break
								output.write(buffer, 0, read)
								bytesRead += read
								val now = SystemClock.elapsedRealtime()
								if (now - lastEmitMs >= 100L || bytesRead - lastEmitBytes >= 64 * 1024L) {
									_state.value = UpdateDownloadState.Downloading(versionCode, bytesRead, totalBytes)
									lastEmitMs = now
									lastEmitBytes = bytesRead
								}
							}
							output.flush()
						}
					}
				} finally {
					conn.disconnect()
				}

				if (bytesRead <= 0L || (totalBytes > 0L && bytesRead != totalBytes)) {
					throw IOException("Incomplete download ($bytesRead/$totalBytes bytes)")
				}
				currentCoroutineContext().ensureActive()
				val fileName = "PixelXpert-$versionCode.zip"
				val publicPath = saveToDownloads(appContext, partFile, fileName)
				val finalPath = if (publicPath != null) {
					partFile.delete()
					publicPath
				} else {
					if (targetFile.exists() && !targetFile.delete()) {
						throw IOException("Could not replace previous update archive")
					}
					if (!partFile.renameTo(targetFile)) {
						throw IOException("Could not finalize downloaded archive")
					}
					targetFile.absolutePath
				}

				_state.value = UpdateDownloadState.Downloaded(versionCode, finalPath)
				notifyInstall(appContext, finalPath)
			} catch (ce: CancellationException) {
				partFile.delete()
				if (activeJob === job) {
					_state.value = UpdateDownloadState.Idle
				}
				throw ce
			} catch (t: Throwable) {
				Log.e(TAG, "update download failed", t)
				partFile.delete()
				_state.value = UpdateDownloadState.Failed(
					versionCode = versionCode,
					message = t.message ?: t.javaClass.simpleName,
				)
				notifyDownloadFailed(appContext)
			}
		}
		activeJob = job
	}

	fun cancel() {
		activeJob?.cancel()
		activeJob = null
		_state.value = UpdateDownloadState.Idle
	}

	fun install(context: Context, filePath: String, versionCode: Int? = null) {
		if (_state.value is UpdateDownloadState.Installing) return
		val appContext = context.applicationContext
		runCatching { NotificationManagerCompat.from(appContext).cancel(Constants.UPDATE_DOWNLOADED_ID) }
		scope.launch {
			_state.value = UpdateDownloadState.Installing(versionCode)
			val ok = ModuleInstaller.installDoubleZip(filePath)
			if (ok) {
				val file = File(filePath)
				val cacheUpdatesDir = File(appContext.cacheDir, "updates")
				if (file.parentFile?.absolutePath == cacheUpdatesDir.absolutePath) {
					file.delete()
				}
				_state.value = UpdateDownloadState.Installed
			} else {
				_state.value = UpdateDownloadState.Failed(versionCode, "Installation failed")
			}
		}
	}

	fun reset() {
		val current = _state.value
		if (current !is UpdateDownloadState.Downloading && current !is UpdateDownloadState.Installing) {
			_state.value = UpdateDownloadState.Idle
		}
	}

	@Suppress("DEPRECATION")
	private fun saveToDownloads(context: Context, sourceFile: File, fileName: String): String? {
		val resolver = context.contentResolver
		val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
		runCatching {
			resolver.delete(collection, "${MediaStore.Downloads.DISPLAY_NAME} = ?", arrayOf(fileName))
		}
		val values = ContentValues().apply {
			put(MediaStore.Downloads.DISPLAY_NAME, fileName)
			put(MediaStore.Downloads.MIME_TYPE, "application/zip")
			put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
			put(MediaStore.Downloads.IS_PENDING, 1)
		}
		val uri = resolver.insert(collection, values) ?: return null
		return try {
			resolver.openOutputStream(uri, "w")?.use { output ->
				FileInputStream(sourceFile).use { input ->
					input.copyTo(output, bufferSize = 32 * 1024)
				}
				output.flush()
			} ?: throw IOException("Could not open MediaStore output stream")

			val readyValues = ContentValues().apply {
				put(MediaStore.Downloads.IS_PENDING, 0)
			}
			resolver.update(uri, readyValues, null, null)

			var resolvedPath: String? = null
			var actualName: String? = null
			resolver.query(
				uri,
				arrayOf(MediaStore.MediaColumns.DATA, MediaStore.MediaColumns.DISPLAY_NAME),
				null,
				null,
				null,
			)?.use { cursor ->
				if (cursor.moveToFirst()) {
					val dataIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
					if (dataIdx >= 0) {
						resolvedPath = cursor.getString(dataIdx)
					}
					val nameIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
					if (nameIdx >= 0) {
						actualName = cursor.getString(nameIdx)
					}
				}
			}
			resolvedPath?.takeIf { it.isNotBlank() } ?: File(
				Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
				actualName ?: fileName,
			).absolutePath
		} catch (t: Throwable) {
			Log.w(TAG, "failed to publish update zip to Downloads", t)
			runCatching { resolver.delete(uri, null, null) }
			null
		}
	}
}

/**
 * The updates page.
 *
 * It answers three questions in one place: what is installed, what is
 * available, and whether the button between them should install it, reinstall
 * it, switch channel, or simply reboot - the whole of the button state
 * machine, in one screen.
 */
@Composable
fun UpdateScreen(store: PrefStore) {
	val context = LocalContext.current
	val configuration = LocalConfiguration.current
	val scope = rememberCoroutineScope()

	// The layout is picked per orientation, but only for phones: a tablet
	// keeps the stacked layout whatever its orientation, which is what
	// smallestScreenWidthDp >= 600 gates.
	val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
	val twoColumn = isLandscape && configuration.smallestScreenWidthDp < 600

	// Seeded with the app's own version so the header is never blank while
	// the root read is in flight; the seeded value is replaced the moment
	// that read lands.
	var current by remember {
		mutableStateOf(ModuleVersion(BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE, false))
	}
	var versionLoaded by remember { mutableStateOf(false) }

	// The channel starts from the build type and is re-derived from the
	// module version once that read has landed.
	var canary by remember {
		mutableStateOf(BuildConfig.VERSION_NAME.lowercase().contains("canary"))
	}

	var latest by remember { mutableStateOf<UpdateInfo?>(null) }
	var latestText by remember { mutableStateOf("") }
	var buttonText by remember { mutableStateOf(R.string.update_word) }
	var buttonEnabled by remember { mutableStateOf(false) }
	var changelog by remember { mutableStateOf("") }
	var changelogLoading by remember { mutableStateOf(true) }
	var checkJob by remember { mutableStateOf<Job?>(null) }
	val downloadState by UpdateDownloader.state.collectAsState()

	/**
	 * One channel check: ask the manifest, then ask for the changelog it
	 * names.
	 *
	 * The button is decided from the pair: a stable release is always
	 * flashable (so it can repair or downgrade an install), a canary only
	 * when it is genuinely newer, and a staged update overrides both with
	 * "Reboot".
	 */
	fun runCheck() {
		checkJob?.cancel()
		latestText = context.getString(R.string.update_checking)
		buttonEnabled = current.pending
		changelogLoading = true

		checkJob = scope.launch {
			val info = withContext(Dispatchers.IO) {
				fetchUpdateInfo(canary, store.getString(Constants.KEY_UPDATE_JSON_URL))
			}
			latest = info

			latestText = "${info.version} (${info.versionCode})"
			buttonText = R.string.update_word
			buttonEnabled = false
			try {
				val latestCode = info.versionCode ?: error("manifest has no versionCode")
				when {
					current.pending -> {
						buttonText = R.string.reboot_word
						buttonEnabled = true
					}

					!canary -> {
						// A canary install is identified by a dash in its name
						// ("v1.0-123"); switching back is why a stable release
						// is flashable unconditionally.
						if (current.name.contains("-")) {
							buttonText = R.string.switch_branches
						} else if (latestCode == current.code) {
							buttonText = R.string.reinstall_word
						}
						buttonEnabled = true
					}

					latestCode > current.code -> {
						buttonEnabled = true
						// Writing this key is what makes the Update tab badge
						// itself; the nav bar re-reads it through
						// PrefStore.revision, so no broadcast is needed.
						store.putInt("latestVersionCode", latestCode)
					}
				}
			} catch (ignored: Throwable) {
				Log.e(TAG, "update check failed", ignored)
			}

			changelog = withContext(Dispatchers.IO) { fetchChangelog(info.changelog) }
			changelogLoading = false
		}
	}

	// Read the installed module version through root first, then let the
	// first check run: nothing is fetched until that read has landed, so no
	// request ever went out against an unknown version.
	LaunchedEffect(Unit) {
		// Android 13 needs this or the completion notification is dropped.
		// The grant is asked for through root rather than as a dialog, which
		// also doubles as the app's root request on a fresh install.
		val read = withContext(Dispatchers.IO) {
			runCatching {
				Shell
					.cmd("pm grant ${BuildConfig.APPLICATION_ID} android.permission.POST_NOTIFICATIONS")
					.exec()
			}
			if (ModuleInstaller.hasRoot()) {
				ModuleInstaller.currentVersion()
			} else {
				ModuleVersion(context.getString(R.string.root_not_here), 9999, false)
			}
		}
		current = read
		canary = read.name.lowercase().contains("canary")
		versionLoaded = true
	}

	LaunchedEffect(canary, versionLoaded) {
		if (versionLoaded) runCheck()
	}

	LaunchedEffect(downloadState) {
		if (downloadState is UpdateDownloadState.Installed) {
			val read = withContext(Dispatchers.IO) {
				if (ModuleInstaller.hasRoot()) {
					ModuleInstaller.currentVersion()
				} else {
					current
				}
			}
			current = read
			if (read.pending) {
				buttonText = R.string.reboot_word
				buttonEnabled = true
			}
		}
	}

	// The single action. It reads the same result the label came from, so a
	// check that has completed since the label changed cannot start a
	// download of something no longer current.
	val onAction: () -> Unit = {
		when {
			current.pending || downloadState is UpdateDownloadState.Installed -> {
				Restarter.restartSystem()
			}

			downloadState is UpdateDownloadState.Downloaded -> {
				val downloaded = downloadState as UpdateDownloadState.Downloaded
				UpdateDownloader.install(context, downloaded.filePath, downloaded.versionCode)
			}

			downloadState is UpdateDownloadState.Downloading -> {
				UpdateDownloader.cancel()
			}

			else -> {
				latest?.let { info ->
					val zipUrl = info.zipUrl
					val versionCode = info.versionCode
					if (zipUrl != null && versionCode != null) {
						UpdateDownloader.startDownload(context, zipUrl, versionCode)
					}
				}
			}
		}
	}

	// ---- page -------------------------------------------------------------

	val onSurface = MaterialTheme.colorScheme.onSurface
	val versionLine =
		"${current.name} (${current.code})" +
			if (current.pending) " - ${stringResource(R.string.reboot_pending)}" else ""

	Column(
		modifier = Modifier
			.fillMaxSize()
			.then(
				if (twoColumn) {
					Modifier.padding(24.dp)
				} else {
					Modifier.padding(24.dp).verticalScroll(rememberScrollState())
				},
			),
	) {
		if (twoColumn) {
			Row(Modifier.fillMaxWidth().weight(1f)) {
				Column(
					modifier = Modifier
						.weight(1f)
						.fillMaxHeight()
						.padding(end = 24.dp)
						.verticalScroll(rememberScrollState()),
				) {
					VersionAndControls(
						store = store,
						versionLine = versionLine,
						onSurface = onSurface,
						canary = canary,
						onChannelChange = {
							UpdateDownloader.reset()
							canary = it
						},
						latestText = latestText,
						buttonText = buttonText,
						buttonEnabled = buttonEnabled,
						downloadState = downloadState,
						pendingReboot = current.pending,
						onAction = onAction,
						onSourceSaved = {
							UpdateDownloader.reset()
							runCheck()
						},
					)
				}
				ChangelogCard(
					modifier = Modifier.weight(1f).fillMaxHeight(),
					fillHeight = true,
					loading = changelogLoading,
					markdown = changelog,
				)
			}
		} else {
			VersionAndControls(
				store = store,
				versionLine = versionLine,
				onSurface = onSurface,
				canary = canary,
				onChannelChange = {
					UpdateDownloader.reset()
					canary = it
				},
				latestText = latestText,
				buttonText = buttonText,
				buttonEnabled = buttonEnabled,
				downloadState = downloadState,
				pendingReboot = current.pending,
				onAction = onAction,
				onSourceSaved = {
					UpdateDownloader.reset()
					runCheck()
				},
			)
			ChangelogCard(
				modifier = Modifier.fillMaxWidth(),
				fillHeight = false,
				loading = changelogLoading,
				markdown = changelog,
			)
		}
	}
}

/**
 * Installed version, channel picker, latest version and the one action
 * button whose label changes.
 */
@Composable
private fun VersionAndControls(
	store: PrefStore,
	versionLine: String,
	onSurface: Color,
	canary: Boolean,
	onChannelChange: (Boolean) -> Unit,
	latestText: String,
	buttonText: Int,
	buttonEnabled: Boolean,
	downloadState: UpdateDownloadState,
	pendingReboot: Boolean,
	onAction: () -> Unit,
	onSourceSaved: () -> Unit,
) {
	// Taps are counted in composition-local state, so the tally is discarded
	// whenever the screen leaves composition and never survives a tab switch.
	var taps by remember { mutableStateOf(0) }
	var sourceOpen by remember { mutableStateOf(false) }

	Row(verticalAlignment = Alignment.Top) {
		Text(
			text = stringResource(R.string.currentVersionTitle),
			color = onSurface,
			fontWeight = FontWeight.Bold,
		)
		Text(
			text = versionLine,
			color = onSurface,
			fontWeight = FontWeight.Bold,
			modifier = Modifier
				.padding(start = 8.dp)
				.clickable(
					// Neither a ripple nor a countdown: the control is meant
					// to read as plain text right up until it opens.
					interactionSource = remember { MutableInteractionSource() },
					indication = null,
				) {
					taps += 1
					if (taps >= SOURCE_TAP_LIMIT) {
						taps = 0
						sourceOpen = true
					}
				},
		)
	}

	Text(
		text = stringResource(R.string.update_flavor_title),
		color = onSurface,
		fontWeight = FontWeight.Bold,
		modifier = Modifier.padding(top = 16.dp),
	)

	Row(
		modifier = Modifier.fillMaxWidth(),
		verticalAlignment = Alignment.CenterVertically,
	) {
		ChannelOption(
			label = stringResource(R.string.stable_flavor),
			selected = !canary,
			modifier = Modifier.weight(1f),
		) { onChannelChange(false) }
		ChannelOption(
			label = stringResource(R.string.canary_flavor),
			selected = canary,
			modifier = Modifier.weight(1f),
		) { onChannelChange(true) }
	}

	Row(
		modifier = Modifier.padding(top = 8.dp),
		verticalAlignment = Alignment.Top,
	) {
		Text(
			text = stringResource(R.string.lastestVersionTitle),
			color = onSurface,
			fontWeight = FontWeight.Bold,
		)
		Text(
			text = latestText,
			color = onSurface,
			fontWeight = FontWeight.Bold,
			modifier = Modifier.padding(start = 8.dp),
		)
	}

	val context = LocalContext.current
	Column(
		modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
		horizontalAlignment = Alignment.CenterHorizontally,
	) {
		val (labelRes, enabled) = when {
			pendingReboot || downloadState is UpdateDownloadState.Installed -> R.string.reboot_word to true
			downloadState is UpdateDownloadState.Downloading -> R.string.cancel to true
			downloadState is UpdateDownloadState.Installing -> R.string.update_word to false
			downloadState is UpdateDownloadState.Downloaded -> R.string.update_notification_text to true
			else -> buttonText to buttonEnabled
		}
		Button(onClick = onAction, enabled = enabled) {
			Text(stringResource(labelRes))
		}

		when (downloadState) {
			is UpdateDownloadState.Downloading -> {
				Spacer(modifier = Modifier.height(8.dp))
				val progress = downloadState.progress
				if (progress != null) {
					LinearProgressIndicator(
						progress = { progress },
						modifier = Modifier.fillMaxWidth(),
					)
				} else {
					LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
				}
				val readText = Formatter.formatShortFileSize(context, downloadState.bytesRead)
				val statusText = if (downloadState.totalBytes > 0L) {
					val totalText = Formatter.formatShortFileSize(context, downloadState.totalBytes)
					val pct = (downloadState.progress?.times(100)?.toInt() ?: 0)
					"$readText / $totalText ($pct%)"
				} else {
					readText
				}
				Text(
					text = stringResource(R.string.assets_download_size_body, statusText),
					color = onSurface,
					style = MaterialTheme.typography.bodySmall,
					modifier = Modifier.padding(top = 4.dp),
				)
			}

			is UpdateDownloadState.Installing -> {
				Spacer(modifier = Modifier.height(8.dp))
				LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
			}

			is UpdateDownloadState.Failed -> {
				Text(
					text = "${stringResource(R.string.download_failed)}: ${downloadState.message}",
					color = MaterialTheme.colorScheme.error,
					style = MaterialTheme.typography.bodySmall,
					textAlign = TextAlign.Center,
					modifier = Modifier.padding(top = 6.dp),
				)
			}

			else -> Unit
		}
	}

	if (sourceOpen) {
		UpdateSourceDialog(
			store = store,
			onDismiss = { sourceOpen = false },
			onSaved = onSourceSaved,
		)
	}
}

/**
 * The text box behind the fifteen taps.
 *
 * OK stores the trimmed URL - or removes the key entirely when the field is
 * left empty, which is how the override is switched back off - and then
 * re-runs the check so the effect is visible immediately instead of waiting
 * for the next time the page loads. Cancel and a tap outside discard the
 * draft without touching what is stored.
 */
@Composable
private fun UpdateSourceDialog(store: PrefStore, onDismiss: () -> Unit, onSaved: () -> Unit) {
	var draft by remember {
		mutableStateOf(store.getString(Constants.KEY_UPDATE_JSON_URL).orEmpty())
	}

	AlertDialog(
		onDismissRequest = onDismiss,
		title = { Text(stringResource(R.string.update_source_title)) },
		text = {
			OutlinedTextField(
				value = draft,
				onValueChange = { draft = it },
				singleLine = true,
				label = { Text(stringResource(R.string.update_source_hint)) },
				modifier = Modifier.fillMaxWidth(),
			)
		},
		confirmButton = {
			TextButton(
				onClick = {
					// A null value is a removal in SharedPreferences, so an
					// emptied field restores the shipped endpoint rather than
					// storing an empty string that would never match a host.
					store.putString(
						Constants.KEY_UPDATE_JSON_URL,
						draft.trim().ifEmpty { null },
					)
					onDismiss()
					onSaved()
				},
			) {
				Text(stringResource(android.R.string.ok))
			}
		},
		dismissButton = {
			TextButton(onClick = onDismiss) {
				Text(stringResource(android.R.string.cancel))
			}
		},
	)
}

/** One half of the channel picker: a RadioButton with its label set beside it. */
@Composable
private fun ChannelOption(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
	// The label sits outside the RadioButton widget itself, so the row takes
	// the click as well: tapping the text must select the channel too, not
	// sit there as a dead label.
	Row(
		modifier = modifier.clickable(onClick = onClick),
		verticalAlignment = Alignment.CenterVertically,
	) {
		RadioButton(selected = selected, onClick = onClick)
		Text(label, color = MaterialTheme.colorScheme.onSurface)
	}
}

/**
 * The changelog card.
 *
 * In portrait the caller wraps this card in a scrolling column, so the body
 * simply flows and the page scrolls it. [fillHeight] marks the two-column
 * layout, where the page does not scroll: the card takes the height left over
 * and the body scrolls inside it. One of the two is a scroll container at any
 * time, never both, which is what keeps a drag from being split between them.
 */
@Composable
private fun ChangelogCard(modifier: Modifier, fillHeight: Boolean, loading: Boolean, markdown: String) {
	Card(
		modifier = modifier.heightIn(min = 400.dp).padding(top = 16.dp),
		shape = RoundedCornerShape(dimensionResource(R.dimen.ui_container_radius)),
		colors = CardDefaults.cardColors(
			containerColor = MaterialTheme.colorScheme.surfaceContainer,
		),
	) {
		Column(
			modifier = Modifier
				.fillMaxWidth()
				.then(if (fillHeight) Modifier.fillMaxHeight() else Modifier),
		) {
			Text(
				text = stringResource(R.string.changelog_title),
				color = MaterialTheme.colorScheme.onSurface,
				fontSize = 16.sp,
				fontWeight = FontWeight.Bold,
				textAlign = TextAlign.Center,
				modifier = Modifier
					.fillMaxWidth()
					.background(MaterialTheme.colorScheme.surfaceContainerHighest)
					.padding(12.dp),
			)

			if (loading) {
				LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
			}

			MarkdownText(
				markdown = markdown,
				modifier = Modifier
					.fillMaxWidth()
					.then(
						if (fillHeight) {
							Modifier.weight(1f).verticalScroll(rememberScrollState())
						} else {
							Modifier
						},
					)
					.padding(
						start = dimensionResource(R.dimen.ui_container_margin_side),
						end = dimensionResource(R.dimen.ui_container_margin_side),
						top = 8.dp,
						bottom = 12.dp,
					),
			)
		}
	}
}

// --------------------------------------------------------------- network

/**
 * Opens an HTTP(S) connection with explicit timeouts, disabled caching, and
 * manual redirect following (including cross-protocol redirects such as
 * GitHub Releases -> `objects.githubusercontent.com`).
 */
private fun openHttpConnection(
	urlString: String,
	connectTimeoutMs: Int = 10_000,
	readTimeoutMs: Int = 15_000,
): HttpURLConnection {
	var current = URL(urlString)
	repeat(8) {
		val conn = (current.openConnection() as HttpURLConnection).apply {
			connectTimeout = connectTimeoutMs
			readTimeout = readTimeoutMs
			useCaches = false
			instanceFollowRedirects = false
			setRequestProperty("Cache-Control", "no-cache")
			setRequestProperty("User-Agent", "PixelXpert/${BuildConfig.VERSION_NAME}")
		}
		val code = conn.responseCode
		if (code in 300..308 && code != 304) {
			val location = conn.getHeaderField("Location")
			conn.disconnect()
			if (location.isNullOrBlank()) throw IOException("Redirect without Location ($code)")
			current = URL(current, location)
		} else if (code in 200..299) {
			return conn
		} else {
			conn.disconnect()
			throw IOException("HTTP $code")
		}
	}
	throw IOException("Too many redirects")
}

private fun fetchText(urlString: String): String {
	val conn = openHttpConnection(urlString)
	return try {
		conn.inputStream.bufferedReader().use { it.readText() }
	} finally {
		conn.disconnect()
	}
}

/**
 * Reads the manifest for [canary], falling back to a canned error payload so
 * the caller parses both outcomes identically.
 *
 * [customUrl] is the endpoint entered through the hidden field on the
 * Updates page: anything non-blank in it replaces the channel's own URL for
 * this check, and blank (or null) means the shipped one is used.
 */
internal suspend fun fetchUpdateInfo(canary: Boolean, customUrl: String? = null): UpdateInfo =
	withContext(Dispatchers.IO) {
		delay(200)
		val endpoints = if (!customUrl.isNullOrBlank()) {
			listOf(customUrl.trim())
		} else if (canary) {
			listOf(CANARY_UPDATES_URL)
		} else {
			listOf(
				STABLE_UPDATES_URL,
				"https://raw.githubusercontent.com/Codecity001/PixelXpert/main/latestStable.json",
				"https://raw.githubusercontent.com/Codecity001/PixelXpert/master/latestStable.json",
			)
		}
		var lastError: Throwable? = null
		for (endpoint in endpoints) {
			try {
				val body = fetchText(endpoint)
				val json = JsonParser.parseString(body).asJsonObject
				fun text(key: String) = json.get(key)?.takeIf { !it.isJsonNull }?.asString

				return@withContext UpdateInfo(
					version = text("version"),
					versionCode = json.get("versionCode")?.takeIf { !it.isJsonNull }?.asInt,
					zipUrl = text("zipUrl"),
					changelog = text("changelog"),
				)
			} catch (t: Throwable) {
				lastError = t
			}
		}
		Log.e(TAG, "update check failed for all endpoints", lastError)
		UpdateInfo("Connection Error", -1, null, null)
	}

/** Downloads the changelog markdown, or the hardcoded failure notice. */
private suspend fun fetchChangelog(url: String?): String = withContext(Dispatchers.IO) {
	if (url.isNullOrBlank()) return@withContext "Error loading changelog."
	val candidates = listOfNotNull(
		url,
		if (url.contains("/main/")) url.replace("/main/", "/stable/") else null,
		if (url.contains("/stable/")) url.replace("/stable/", "/main/") else null,
	).distinct()
	for (target in candidates) {
		try {
			return@withContext fetchText(target)
		} catch (ignored: Throwable) {
		}
	}
	Log.e(TAG, "Error fetching changelog from $url")
	"Error loading changelog."
}

// ---------------------------------------------------------- notifications

/** "Tap here to install": reopens this app with the path to install. */
private fun notifyInstall(context: Context, filePath: String) {
	val notificationIntent = Intent(context, MainActivity::class.java).apply {
		action = Intent.ACTION_RUN
		addCategory(Intent.CATEGORY_DEFAULT)
		flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
		putExtra("updateTapped", true)
		putExtra("filePath", filePath)
	}
	val pendingIntent = PendingIntent.getActivity(
		context,
		0,
		notificationIntent,
		PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
	)
	try {
		val notification = NotificationCompat.Builder(context, Constants.UPDATES_CHANNEL_ID)
			.setSmallIcon(R.drawable.ic_notification_foreground)
			.setContentTitle(context.getString(R.string.update_notification_title))
			.setContentText(context.getString(R.string.update_notification_text))
			.setPriority(NotificationCompat.PRIORITY_DEFAULT)
			.setContentIntent(pendingIntent)
			.setAutoCancel(true)
			.build()
		NotificationManagerCompat.from(context)
			.notify(Constants.UPDATE_DOWNLOADED_ID, notification)
	} catch (ignored: SecurityException) {
		// POST_NOTIFICATIONS can still be denied; the download is unaffected,
		// the user simply has to reopen the app to install.
		Log.w(TAG, "could not post install notification", ignored)
	}
}

private fun notifyDownloadFailed(context: Context) {
	try {
		val notification = NotificationCompat.Builder(context, Constants.UPDATES_CHANNEL_ID)
			.setSmallIcon(R.drawable.ic_notification_foreground)
			.setContentTitle(context.getString(R.string.download_failed))
			.setContentText(context.getString(R.string.try_again_later))
			.setPriority(NotificationCompat.PRIORITY_DEFAULT)
			.build()
		NotificationManagerCompat.from(context)
			.notify(Constants.UPDATE_DOWNLOAD_FAILED_ID, notification)
	} catch (ignored: SecurityException) {
		Log.w(TAG, "could not post failure notification", ignored)
	}
}
