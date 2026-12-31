package com.cameleonnbss.multiandroid.hub

import android.content.Context
import android.net.Uri
import android.os.StatFs
import android.os.SystemClock
import android.provider.OpenableColumns
import com.cameleonnbss.multiandroid.emulator.formatBytes
import com.cameleonnbss.multiandroid.idroid.IdroidBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.zip.ZipFile

/** The Apple devices iDroid knows: model, display name, system, version, build and home subfolder. */
data class IosAppleDevice(
    val model: String,
    val name: String,
    val kind: String,
    val system: String,
    val version: String,
    val build: String,
    val subdir: String?,
)

object IosDevices {
    /** Same order as iDroid's guide and settings. The phone is the default target. */
    val listed = listOf(
        IosAppleDevice("iPhone14,7", "iPhone 14", "iPhone", "iOS", "27.2.1", "24B156", null),
        IosAppleDevice("iPad14,1", "iPad mini (6th generation)", "iPad", "iPadOS", "27.2.1", "24B156", "pad"),
        IosAppleDevice("MacBookAir10,1", "MacBook Air (M1)", "Mac", "macOS", "27.2.1", "26B131", "mac"),
        IosAppleDevice("Watch7,1", "Apple Watch Series 9", "Apple Watch", "watchOS", "27.2", "24S118", "watch"),
        IosAppleDevice("AppleTV14,1", "Apple TV 4K", "Apple TV", "tvOS", "27.3", "24K312", "tv"),
        IosAppleDevice("HomeAccessory17,1", "Apple HomeView", "HomeView", "HomeView Software", "27.3", "24V669", "homeview"),
        IosAppleDevice("RealityDevice14,1", "Apple Vision Pro", "Apple Vision Pro", "visionOS", "27.2.1", "24N124", "vision"),
    )

    val phone get() = listed.first()

    fun of(model: String?): IosAppleDevice? = listed.firstOrNull { it.model.equals(model, true) }
}

/** Live state of the iDroid runtime, read through the module bridge. */
data class IosStatus(
    val deviceModel: String = "iPhone14,7",
    val deviceName: String = "iPhone 14",
    val system: String = "iOS",
    val installed: Boolean = false,
    val running: Boolean = false,
    val downloading: Boolean = false,
    val installing: Boolean = false,
    val local: Boolean = false,
    val installPhase: String = "IDLE",
    val installDone: Long = 0,
    val installTotal: Long = 0,
    val installError: String = "",
    val downloadPhase: String = "IDLE",
    val downloadDone: Long = 0,
    val downloadTotal: Long = 0,
    val downloadError: String = "",
    val downloadNoSpace: Boolean = false,
) {
    val busy get() = downloading || installing || local || installPhase == "RUNNING"
    val installFailed get() = !installed && !busy && installPhase == "FAILED"
    val downloadFailed get() = !downloading && downloadPhase == "FAILED"
    val device get() = IosDevices.of(deviceModel)
}

object IosRuntime {
    fun status(c: Context): IosStatus {
        val raw = runCatching { IdroidBridge.status(c) }.getOrNull()
        if (raw != null) {
            val map = raw.lineSequence().mapNotNull { line ->
                val cut = line.indexOf('=')
                if (cut <= 0) null else line.substring(0, cut) to line.substring(cut + 1)
            }.toMap()
            val fallback = IosStatus()
            return IosStatus(
                deviceModel = map["device"].orEmpty().ifBlank { fallback.deviceModel },
                deviceName = map["deviceName"].orEmpty().ifBlank { IosDevices.of(map["device"])?.name ?: fallback.deviceName },
                system = map["system"].orEmpty().ifBlank { fallback.system },
                installed = map["installed"] == "true",
                running = map["running"] == "true",
                downloading = map["downloading"] == "true",
                installing = map["installing"] == "true",
                local = map["local"] == "true",
                installPhase = map["installPhase"].orEmpty().ifBlank { "IDLE" },
                installDone = map["installDone"]?.toLongOrNull() ?: 0L,
                installTotal = map["installTotal"]?.toLongOrNull() ?: 0L,
                installError = map["installError"].orEmpty(),
                downloadPhase = map["downloadPhase"].orEmpty().ifBlank { "IDLE" },
                downloadDone = map["downloadDone"]?.toLongOrNull() ?: 0L,
                downloadTotal = map["downloadTotal"]?.toLongOrNull() ?: 0L,
                downloadError = map["downloadError"].orEmpty(),
                downloadNoSpace = map["downloadNoSpace"] == "true",
            )
        }
        return fallbackStatus(c)
    }

    /** Stops download, installation and the guest. Returns an error message, or null on success. */
    fun stop(c: Context): String? = runCatching { IdroidBridge.stop(c) }.exceptionOrNull()?.let { it.message ?: it.javaClass.simpleName }

    /** Used only if the bridge is not available: reads iDroid's files and processes directly. */
    private fun fallbackStatus(c: Context): IosStatus {
        val home = File(c.filesDir, "idroid")
        val model = runCatching { File(home, "device").readText().trim() }.getOrNull()?.takeIf { it.isNotBlank() } ?: "iPhone14,7"
        val device = IosDevices.of(model)
        val deviceHome = device?.subdir?.let { File(home, it) } ?: home
        val installed = File(deviceHome, "root/sbin/launchd").exists()
        val running = runCatching {
            val uid = android.os.Process.myUid()
            val self = android.os.Process.myPid()
            (File("/proc").list() ?: emptyArray()).any { p ->
                if (!p[0].isDigit()) return@any false
                val pid = p.toIntOrNull() ?: return@any false
                if (pid == self) return@any false
                val stat = runCatching { android.system.Os.stat("/proc/$p") }.getOrNull() ?: return@any false
                if (stat.st_uid != uid) return@any false
                val exe = runCatching { android.system.Os.readlink("/proc/$p/exe") }.getOrNull() ?: return@any false
                exe.endsWith("/libikernel.so")
            }
        }.getOrDefault(false)
        return IosStatus(
            deviceModel = model,
            deviceName = device?.name ?: model,
            system = device?.system ?: "iOS",
            installed = installed,
            running = running,
        )
    }
}

/** What an imported file contains, as found by verification. */
data class IosIpswInfo(
    val formatOk: Boolean,
    val model: String? = null,
    val modelKnown: Boolean = false,
    val version: String? = null,
    val build: String? = null,
    val entries: Int = 0,
    val error: String? = null,
) {
    val device: IosAppleDevice? get() = IosDevices.of(model)
    val deviceLabel: String get() = device?.name ?: model ?: "?"
}

class IosImportException(message: String) : Exception(message)

object IosStore {
    private const val MIN_COPY_MARGIN = 32L * 1024 * 1024
    private const val MAX_MANIFEST_BYTES = 16L * 1024 * 1024

    private fun root(c: Context) = EngineStore.dir(c, "ios")
    private fun tmpDir(c: Context) = File(root(c), "tmp").apply { mkdirs() }

    fun firmwares(c: Context): List<File> = EngineStore.firmwares(c, "ios")

    fun freeBytes(c: Context): Long = runCatching { StatFs(c.filesDir.path).availableBytes }.getOrDefault(0L)

    fun usedBytes(files: List<File>): Long = files.sumOf { it.length() }

    /** Removes temporary files left by an import that was stopped or interrupted. */
    fun cleanTmp(c: Context) {
        runCatching {
            File(root(c), "tmp").listFiles()?.forEach { it.deleteRecursively() }
        }
    }

    fun displayName(c: Context, uri: Uri): String? {
        if (uri.scheme == "file") return File(uri.path ?: "").name.takeIf { it.isNotBlank() }
        return EngineStore.displayName(c, uri)
    }

    fun sourceSize(c: Context, uri: Uri): Long? {
        if (uri.scheme == "file") return File(uri.path ?: "").length().takeIf { it > 0 }
        return runCatching {
            c.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cur ->
                if (cur.moveToFirst() && !cur.isNull(0)) cur.getLong(0).takeIf { it > 0 } else null
            }
        }.getOrNull()
    }

    private fun safeName(name: String): String =
        name.substringAfterLast('/').substringAfterLast('\\').replace("..", "_").ifBlank { "firmware.ipsw" }

    private fun acceptedName(name: String): Boolean =
        name.endsWith(".ipsw", true) || name.endsWith(".zip", true)

    /**
     * Copies the chosen document into Multi-Android's private storage with progress, verifies it
     * as an IPSW, and moves it to the firmware folder only when it is a valid archive.
     */
    suspend fun importUri(
        c: Context,
        uri: Uri,
        preferredName: String?,
        fr: Boolean,
        onProgress: suspend (done: Long, total: Long) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        val rawName = preferredName?.takeIf { it.isNotBlank() } ?: displayName(c, uri) ?: "firmware.ipsw"
        val name = safeName(rawName)
        if (!acceptedName(name)) {
            throw IosImportException(
                if (fr) "Fichier refusé : choisissez un firmware IPSW (.ipsw)."
                else "File rejected: choose an IPSW firmware (.ipsw)."
            )
        }
        val total = sourceSize(c, uri) ?: -1L
        if (total > 0) {
            val free = freeBytes(c)
            if (free < total + MIN_COPY_MARGIN) {
                throw IosImportException(
                    if (fr) "Espace libre insuffisant : ${formatBytes(total)} requis pour la copie, ${formatBytes(free)} libres."
                    else "Not enough free space: ${formatBytes(total)} needed for the copy, ${formatBytes(free)} free."
                )
            }
        }
        val tmp = File(tmpDir(c), "$name.part")
        tmp.delete()
        var moved = false
        try {
            val input = c.contentResolver.openInputStream(uri)
                ?: throw IosImportException(if (fr) "Impossible de lire le fichier sélectionné." else "Cannot read the selected file.")
            var done = 0L
            var last = 0L
            input.use { src ->
                tmp.outputStream().use { dst ->
                    val buf = ByteArray(256 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val n = src.read(buf)
                        if (n < 0) break
                        dst.write(buf, 0, n)
                        done += n
                        val now = SystemClock.elapsedRealtime()
                        if (now - last >= 80) {
                            last = now
                            withContext(Dispatchers.Main) { onProgress(done, if (total > 0) total else 0L) }
                        }
                    }
                    dst.flush()
                }
            }
            withContext(Dispatchers.Main) { onProgress(done, if (total > 0) total else 0L) }
            val info = verify(tmp, fr)
            if (!info.formatOk) {
                throw IosImportException(info.error ?: if (fr) "Fichier IPSW invalide." else "Invalid IPSW file.")
            }
            val dest = EngineStore.target(c, "ios", name)
            if (dest.exists()) dest.delete()
            if (!tmp.renameTo(dest)) {
                tmp.inputStream().use { inputStream -> dest.outputStream().use { out -> inputStream.copyTo(out, 256 * 1024) } }
                tmp.delete()
            }
            moved = true
            dest
        } finally {
            if (!moved) tmp.delete()
        }
    }

    /**
     * Checks an IPSW without unpacking it: valid ZIP archive, BuildManifest.plist, firmware
     * payload, and the Apple device model named inside the manifest.
     */
    fun verify(file: File, fr: Boolean): IosIpswInfo {
        if (!file.isFile || file.length() == 0L) {
            return IosIpswInfo(false, error = if (fr) "Fichier vide ou introuvable." else "Empty or missing file.")
        }
        return try {
            ZipFile(file).use { zip ->
                var count = 0
                var manifestName: String? = null
                var hasPayload = false
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val e = entries.nextElement()
                    count++
                    val name = e.name
                    if (name == "BuildManifest.plist" || name.endsWith("/BuildManifest.plist") && !name.startsWith("__MACOSX/")) {
                        manifestName = name
                    }
                    if (name.startsWith("Firmware/") || name.endsWith(".dmg") || name.endsWith(".dmg.aea")) hasPayload = true
                }
                val manifest = manifestName
                    ?: return IosIpswInfo(false, entries = count, error = if (fr) "Fichier IPSW invalide : BuildManifest.plist absent." else "Invalid IPSW: BuildManifest.plist is missing.")
                if (!hasPayload) {
                    return IosIpswInfo(false, entries = count, error = if (fr) "Fichier IPSW invalide : aucun firmware Apple (Firmware/ ou .dmg) dans l'archive." else "Invalid IPSW: no Apple firmware (Firmware/ or .dmg) in the archive.")
                }
                val bytes = ByteArrayOutputStream()
                zip.getInputStream(zip.getEntry(manifest)).use { input ->
                    val buf = ByteArray(64 * 1024)
                    var written = 0L
                    while (written < MAX_MANIFEST_BYTES) {
                        val n = input.read(buf)
                        if (n < 0) break
                        bytes.write(buf, 0, n)
                        written += n
                    }
                }
                val raw = String(bytes.toByteArray(), Charsets.ISO_8859_1)
                val xml = String(bytes.toByteArray(), Charsets.UTF_8)
                var models = parseModels(xml)
                if (models.isEmpty()) {
                    val re = Regex("""(iPhone\d+,\d+|iPad\d+,\d+|MacBookAir\d+,\d+|MacBookPro\d+,\d+|iMac\d+,\d+|Macmini\d+,\d+|Watch\d+,\d+|RealityDevice\d+,\d+|HomeAccessory\d+,?\d*|AppleTV\d+,\d+)""")
                    models = re.findAll(raw).map { it.value }.distinct().toList()
                }
                val model = models.firstOrNull { IosDevices.of(it) != null } ?: models.firstOrNull()
                val version = plistValue(xml, "ProductVersion")
                val build = plistValue(xml, "ProductBuildVersion")
                IosIpswInfo(
                    formatOk = true,
                    model = model,
                    modelKnown = model != null && IosDevices.of(model) != null,
                    version = version,
                    build = build,
                    entries = count,
                )
            }
        } catch (e: IOException) {
            IosIpswInfo(false, error = if (fr) "Fichier IPSW corrompu ou incomplet : archive ZIP illisible." else "Corrupt or incomplete IPSW: unreadable ZIP archive.")
        } catch (e: RuntimeException) {
            IosIpswInfo(false, error = if (fr) "Fichier IPSW illisible." else "Unreadable IPSW file.")
        }
    }

    private fun parseModels(xml: String): List<String> {
        val block = Regex("""<key>\s*SupportedProductTypes\s*</key>\s*<array>(.*?)</array>""", RegexOption.DOT_MATCHES_ALL)
            .find(xml)?.groupValues?.getOrNull(1) ?: return emptyList()
        return Regex("""<string>\s*([^<]+?)\s*</string>""").findAll(block)
            .map { it.groupValues[1].trim() }
            .filter { it.isNotEmpty() }
            .toList()
    }

    private fun plistValue(xml: String, key: String): String? =
        Regex("""<key>\s*${Regex.escape(key)}\s*</key>\s*<string>\s*([^<]*?)\s*</string>""")
            .find(xml)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }
}
