package sh.siava.pixelxpert.xposed.modpacks.dialer

import android.content.Context
import android.content.pm.PackageInfo
import sh.siava.pixelxpert.xposed.utils.toolkit.Logger
import java.io.File
import java.lang.reflect.Constructor
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipFile

/**
 * Resolves R8-obfuscated Google Dialer classes for call-recording & Call Notes
 * (Fermat) disclaimer interception using stable DEX string anchors and
 * structural reflection verification, cached per Dialer APK version/update.
 */
object DialerDexResolver {

	private const val TAG = "DialerDexResolver"
	private const val CACHE_FILE_NAME = "px_dialer_hooks_v1.cache"
	private const val ANCHOR_RAW_AUDIO = "RawInjectableAudio(audioFile="
	private const val ANCHOR_DISCLAIMER_CTRL =
		"com/android/dialer/incall/disclaimer/controller/internal/AudioCaptureDisclaimerController"

	data class ResolvedTargets(
		val rawAudioClass: Class<*>,
		val rawAudioCtor: Constructor<*>,
		val injectableAudioInterface: Class<*>,
		val controllerClass: Class<*>,
		val playMethod: Method,
		val disclaimerInterface: Class<*>,
		val audioGetter: Method,
	)

	@Volatile
	private var cached: ResolvedTargets? = null

	@Volatile
	private var attempted = false

	fun clearCache() {
		cached = null
		attempted = false
	}

	@Synchronized
	fun resolve(context: Context, classLoader: ClassLoader?): ResolvedTargets? {
		if (attempted) return cached
		attempted = true

		val cl = classLoader ?: context.classLoader ?: return null
		val apkVersionKey = getApkVersionKey(context)
		val cacheFile = File(context.codeCacheDir, CACHE_FILE_NAME)

		// Fast path: load & verify cached class names for this exact Dialer build.
		loadCachedNames(cacheFile, apkVersionKey)?.let { (rawName, ctrlName) ->
			verifyTargets(cl, rawName, ctrlName)?.let {
				cached = it
				return it
			}
		}

		// Cold path: scan Dialer APK (and any splits) DEX string tables once per Play Store update.
		val apkPaths = buildList {
			context.applicationInfo?.sourceDir?.let(::add)
			context.applicationInfo?.splitSourceDirs?.let(::addAll)
		}
		if (apkPaths.isEmpty()) return null
		val (rawCandidates, ctrlCandidates) = runCatching {
			scanApksForAnchors(apkPaths, ANCHOR_RAW_AUDIO, ANCHOR_DISCLAIMER_CTRL)
		}.onFailure {
			Logger.log("$TAG: DEX scan failed: ${it.message}")
		}.getOrNull() ?: return null

		for (rawName in rawCandidates) {
			for (ctrlName in ctrlCandidates) {
				val verified = verifyTargets(cl, rawName, ctrlName)
				if (verified != null) {
					cached = verified
					saveCachedNames(cacheFile, apkVersionKey, rawName, ctrlName)
					return verified
				}
			}
		}

		Logger.log(
			"$TAG: targets not matched (raw=${rawCandidates.size}, ctrl=${ctrlCandidates.size})",
		)
		return null
	}

	private fun verifyTargets(
		cl: ClassLoader,
		rawClassName: String,
		ctrlClassName: String,
	): ResolvedTargets? {
		val rawClass = runCatching { Class.forName(rawClassName, false, cl) }.getOrNull() ?: return null
		if (rawClass.isInterface || rawClass.interfaces.size != 1) return null
		val rawCtor = runCatching { rawClass.getDeclaredConstructor(File::class.java) }.getOrNull()
			?: return null
		if (rawClass.declaredFields.none { it.type == File::class.java }) return null
		val injectableAudioIface = rawClass.interfaces[0]

		val ctrlClass = runCatching { Class.forName(ctrlClassName, false, cl) }.getOrNull() ?: return null
		if (ctrlClass.isInterface) return null

		for (method in ctrlClass.declaredMethods) {
			if (Modifier.isStatic(method.modifiers)) continue
			if (method.parameterCount != 2 || method.returnType != Any::class.java) continue
			val disclaimerIface = method.parameterTypes[0]
			if (!disclaimerIface.isInterface) continue
			val audioGetter = disclaimerIface.declaredMethods.firstOrNull {
				it.parameterCount == 0 && it.returnType == injectableAudioIface
			} ?: continue

			rawCtor.isAccessible = true
			method.isAccessible = true
			audioGetter.isAccessible = true
			return ResolvedTargets(
				rawAudioClass = rawClass,
				rawAudioCtor = rawCtor,
				injectableAudioInterface = injectableAudioIface,
				controllerClass = ctrlClass,
				playMethod = method,
				disclaimerInterface = disclaimerIface,
				audioGetter = audioGetter,
			)
		}
		return null
	}

	private fun getApkVersionKey(context: Context): String {
		val pi: PackageInfo? = runCatching {
			context.packageManager.getPackageInfo(context.packageName, 0)
		}.getOrNull()
		return if (pi != null) "${pi.longVersionCode}:${pi.lastUpdateTime}" else "unknown"
	}

	private fun loadCachedNames(file: File, expectedKey: String): Pair<String, String>? {
		if (!file.isFile) return null
		val lines = runCatching { file.readLines() }.getOrNull() ?: return null
		if (lines.size < 3 || lines[0] != expectedKey) return null
		return lines[1].trim() to lines[2].trim()
	}

	private fun saveCachedNames(file: File, key: String, rawName: String, ctrlName: String) {
		runCatching {
			val tmp = File(file.parentFile, "$CACHE_FILE_NAME.tmp")
			tmp.writeText("$key\n$rawName\n$ctrlName\n")
			if (!tmp.renameTo(file)) {
				file.writeText("$key\n$rawName\n$ctrlName\n")
				tmp.delete()
			}
		}
	}

	private fun scanApksForAnchors(
		apkPaths: List<String>,
		anchorA: String,
		anchorB: String,
	): Pair<List<String>, List<String>> {
		val foundA = LinkedHashSet<String>()
		val foundB = LinkedHashSet<String>()

		for (apkPath in apkPaths) {
			runCatching {
				ZipFile(apkPath).use { zip ->
					val entries = zip.entries()
					while (entries.hasMoreElements()) {
						val entry = entries.nextElement()
						val name = entry.name
						if (!name.startsWith("classes") || !name.endsWith(".dex")) continue
						val bytes = zip.getInputStream(entry).use { it.readBytes() }
						scanDex(bytes, anchorA, anchorB, foundA, foundB)
					}
				}
			}
		}
		return foundA.toList() to foundB.toList()
	}

	private fun scanDex(
		dex: ByteArray,
		anchorA: String,
		anchorB: String,
		outA: MutableSet<String>,
		outB: MutableSet<String>,
	) {
		if (dex.size < 112) return
		if (dex[0] != 'd'.code.toByte() || dex[1] != 'e'.code.toByte() || dex[2] != 'x'.code.toByte()) return

		val buf = ByteBuffer.wrap(dex).order(ByteOrder.LITTLE_ENDIAN)
		val stringIdsSize = buf.getInt(56)
		val stringIdsOff = buf.getInt(60)
		val typeIdsSize = buf.getInt(64)
		val typeIdsOff = buf.getInt(68)
		val classDefsSize = buf.getInt(96)
		val classDefsOff = buf.getInt(100)

		val idxA = binarySearchString(dex, buf, stringIdsSize, stringIdsOff, anchorA)
		val idxB = binarySearchString(dex, buf, stringIdsSize, stringIdsOff, anchorB)
		if (idxA < 0 && idxB < 0) return

		for (i in 0 until classDefsSize) {
			val defOff = classDefsOff + i * 32
			val classIdx = buf.getInt(defOff)
			val classDataOff = buf.getInt(defOff + 24)
			if (classDataOff <= 0 || classIdx < 0 || classIdx >= typeIdsSize) continue

			val hits = classMethodsReferenceStrings(dex, buf, classDataOff, idxA, idxB)
			if (hits == 0) continue

			val descIdx = buf.getInt(typeIdsOff + classIdx * 4)
			val desc = readStringAt(dex, buf, stringIdsOff, descIdx) ?: continue
			if (desc.length < 3 || desc[0] != 'L' || desc[desc.length - 1] != ';') continue
			val className = desc.substring(1, desc.length - 1).replace('/', '.')

			if ((hits and 1) != 0) outA.add(className)
			if ((hits and 2) != 0) outB.add(className)
		}
	}

	private fun binarySearchString(
		dex: ByteArray,
		buf: ByteBuffer,
		size: Int,
		stringIdsOff: Int,
		target: String,
	): Int {
		var lo = 0
		var hi = size - 1
		while (lo <= hi) {
			val mid = (lo + hi) ushr 1
			val s = readStringAt(dex, buf, stringIdsOff, mid) ?: return -1
			val cmp = s.compareTo(target)
			when {
				cmp == 0 -> return mid
				cmp < 0 -> lo = mid + 1
				else -> hi = mid - 1
			}
		}
		return -1
	}

	private fun readStringAt(dex: ByteArray, buf: ByteBuffer, stringIdsOff: Int, idx: Int): String? {
		val idPos = stringIdsOff + idx * 4
		if (idx < 0 || idPos < 0 || idPos + 4 > dex.size) return null
		val dataOff = buf.getInt(idPos)
		if (dataOff < 0 || dataOff >= dex.size) return null
		var pos = dataOff
		// Skip UTF-16 length (ULEB128)
		while (pos < dex.size && (dex[pos].toInt() and 0x80) != 0) pos++
		pos++
		val start = pos
		while (pos < dex.size && dex[pos].toInt() != 0) pos++
		return String(dex, start, pos - start, Charsets.UTF_8)
	}

	private fun readUleb128(dex: ByteArray, posRef: IntArray): Int {
		var result = 0
		var shift = 0
		var pos = posRef[0]
		while (pos < dex.size) {
			val b = dex[pos++].toInt() and 0xFF
			result = result or ((b and 0x7F) shl shift)
			if ((b and 0x80) == 0) break
			shift += 7
		}
		posRef[0] = pos
		return result
	}

	private fun classMethodsReferenceStrings(
		dex: ByteArray,
		buf: ByteBuffer,
		classDataOff: Int,
		idxA: Int,
		idxB: Int,
	): Int {
		val pos = intArrayOf(classDataOff)
		val staticFields = readUleb128(dex, pos)
		val instanceFields = readUleb128(dex, pos)
		val directMethods = readUleb128(dex, pos)
		val virtualMethods = readUleb128(dex, pos)

		repeat(staticFields + instanceFields) {
			readUleb128(dex, pos) // field_idx_diff
			readUleb128(dex, pos) // access_flags
		}

		var mask = 0
		repeat(directMethods + virtualMethods) {
			readUleb128(dex, pos) // method_idx_diff
			readUleb128(dex, pos) // access_flags
			val codeOff = readUleb128(dex, pos)
			if (codeOff > 0 && codeOff + 16 <= dex.size) {
				val insnsSize = buf.getInt(codeOff + 12)
				val insnsStart = codeOff + 16
				if (insnsSize > 0 && insnsStart + insnsSize * 2 <= dex.size) {
					var i = 0
					while (i < insnsSize) {
						val unit = buf.getShort(insnsStart + i * 2).toInt() and 0xFFFF
						val op = unit and 0xFF
						if (op == 0x1A && i + 1 < insnsSize) {
							// const-string vAA, string@BBBB
							val sIdx = buf.getShort(insnsStart + (i + 1) * 2).toInt() and 0xFFFF
							if (sIdx == idxA) mask = mask or 1
							if (sIdx == idxB) mask = mask or 2
						} else if (op == 0x1B && i + 2 < insnsSize) {
							// const-string/jumbo vAA, string@BBBBBBBB
							val sIdx = buf.getInt(insnsStart + (i + 1) * 2)
							if (sIdx == idxA) mask = mask or 1
							if (sIdx == idxB) mask = mask or 2
						}
						if (mask == 3) return 3
						i++
					}
				}
			}
		}
		return mask
	}
}
