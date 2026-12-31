package com.cameleonnbss.multiandroid.hub

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.system.Os
import androidx.core.app.NotificationCompat
import com.cameleonnbss.multiandroid.R
import com.github.luben.zstd.ZstdInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.FilterInputStream
import java.io.InputStream
import java.util.Locale
import java.util.UUID
import java.util.zip.GZIPInputStream

/**
 * Windows module: Wine 10.10 (x86_64) and Box64 0.4.4 (aarch64) come from the
 * Winlator 11.3 runtime (LGPL-2.1 / MIT, see THIRD_PARTY.md), fetched at build
 * time with a pinned SHA-256 by tools/windows_runtime.py.
 *
 * On Android stock the phone kernel is Linux and has no Windows kernel, so
 * Windows programs are not run by a Windows kernel: Box64 translates their
 * x86_64 code to arm64, and Wine (a user-mode implementation of the Windows
 * APIs) runs them on the Linux kernel of Android, as ordinary app processes.
 * No root and no custom kernel are needed. Each container owns a real Wine
 * prefix (WINEPREFIX) in the app's private storage.
 *
 * Wine draws its windows on an X11 server. A real X server, Xvfb (X.Org, MIT),
 * runs in the Winlator glibc rootfs through proot, which Multi-Android already
 * bundles. Xvfb writes its framebuffer to a file that the app displays, and
 * xdotool sends clicks, drags, scrolls and keys to it.
 *
 * Paths of the Winlator rootfs, as verified against assets/rootfs.tzst:
 *   loader  usr/lib/ld-linux-aarch64.so.1   (lib -> usr/lib)
 *   box64   usr/local/bin/box64
 *   wine    opt/wine/bin/wine, opt/wine/bin/wineserver
 *   Xvfb    usr/bin/Xvfb, usr/bin/xdotool (from the Debian overlay)
 */
object WindowsEngine {
    private const val ROOTFS = "windows/rootfs.tar.zst"
    private const val BOX64 = "windows/box64.tzst"
    private const val BOX64RC = "windows/box64rc"
    private const val XSERVER = "windows/xserver.tar.gz"
    private const val CONTAINERS_FILE = "containers.json"
    private const val PREFS = "windows_ui"
    private const val KEY_ACTIVE = "active_container"

    private val EXTENSIONS = listOf(".exe", ".msi", ".bat", ".cmd", ".com", ".lnk", ".url")
    val PRESETS = listOf("default", "stable", "fast")

    data class Resolution(val width: Int, val height: Int) {
        val text: String get() = "${width}x$height"
    }

    val RESOLUTIONS = listOf(
        Resolution(800, 600),
        Resolution(1024, 768),
        Resolution(1280, 720),
        Resolution(1280, 800),
        Resolution(1366, 768),
        Resolution(1600, 900),
    )

    data class WineContainer(
        val id: String,
        val name: String,
        val width: Int = 1024,
        val height: Int = 768,
        val preset: String = "default",
        val virtualDesktop: Boolean = true,
        val created: Long = System.currentTimeMillis(),
    ) {
        val resolution: String get() = "${width}x$height"
    }

    data class InstalledApp(val name: String, val file: File, val shortcut: Boolean, val folder: String)

    fun dir(c: Context): File = File(c.filesDir, "windows").apply { mkdirs() }
    fun rootfs(c: Context): File = File(dir(c), "rootfs")
    fun home(c: Context): File = File(rootfs(c), "home/xuser")
    fun tmp(c: Context): File = File(rootfs(c), "tmp")
    fun box64(c: Context): File = File(rootfs(c), "usr/local/bin/box64")
    fun wine(c: Context): File = File(rootfs(c), "opt/wine/bin/wine")
    fun wineserver(c: Context): File = File(rootfs(c), "opt/wine/bin/wineserver")
    fun wineboot(c: Context): File = File(rootfs(c), "opt/wine/bin/wineboot")
    fun xvfb(c: Context): File = File(rootfs(c), "usr/bin/Xvfb")
    fun xdotool(c: Context): File = File(rootfs(c), "usr/bin/xdotool")

    /** The rootfs stores the dynamic loader under usr/lib; lib is a symlink to usr/lib. */
    fun loader(c: Context): File {
        val direct = File(rootfs(c), "usr/lib/ld-linux-aarch64.so.1")
        return if (direct.exists()) direct else File(rootfs(c), "lib/ld-linux-aarch64.so.1")
    }

    fun box64rc(c: Context): File = File(rootfs(c), "etc/box64.box64rc")
    fun framebuffer(c: Context): File = File(tmp(c), "Xvfb_screen0")
    fun appsDir(c: Context): File = File(dir(c), "apps").apply { mkdirs() }
    fun containersDir(c: Context): File = File(dir(c), "containers").apply { mkdirs() }
    fun containerDir(c: Context, id: String): File = File(containersDir(c), id)
    fun prefix(c: Context, container: WineContainer): File = File(containerDir(c, container.id), "prefix")
    fun prefix(c: Context, id: String): File = File(containerDir(c, id), "prefix")
    fun proot(c: Context): String = LinuxEngine.proot(c)

    fun hasBinaries(c: Context): Boolean =
        File(LinuxEngine.nativeDir(c), "libproot.so").exists() &&
            File(LinuxEngine.nativeDir(c), "libtalloc.so").exists() &&
            File(LinuxEngine.nativeDir(c), "libandroid-shmem.so").exists()

    /**
     * Relative paths that the Wine/Box64/Xvfb runtime must have before a program can start.
     * Checked after installation and before every launch, so a broken or old rootfs gives a
     * clear message instead of a Wine failure.
     */
    fun missingPaths(c: Context): List<String> {
        val r = rootfs(c)
        val out = ArrayList<String>()
        for (rel in listOf(
            "usr/local/bin/box64",
            "opt/wine/bin/wine",
            "opt/wine/bin/wineserver",
            "opt/wine/bin/wineboot",
            "opt/wine/lib/wine/x86_64-unix/ntdll.so",
            "opt/wine/lib/wine/x86_64-windows/ntdll.dll",
            "usr/bin/Xvfb",
            "usr/bin/xdotool",
            "usr/lib/libc.so.6",
            "usr/lib/libselinux.so.1",
            "usr/lib/libaudit.so.1",
            "usr/lib/x86_64-linux-gnu/libgcc_s.so.1",
            "home/xuser",
            "tmp",
        )) {
            if (!File(r, rel).exists()) out.add(rel)
        }
        val ld = File(r, "usr/lib/ld-linux-aarch64.so.1")
        if (!ld.exists() && !loader(c).exists()) out.add("usr/lib/ld-linux-aarch64.so.1")
        return out
    }

    fun hasRuntime(c: Context): Boolean = hasBinaries(c) && missingPaths(c).isEmpty()
    fun ready(c: Context): Boolean = hasRuntime(c)

    fun bottleReady(c: Context, container: WineContainer): Boolean =
        File(prefix(c, container), "system.reg").exists()

    fun usedBytes(c: Context): Long = rootfs(c).walkTopDown().filter { it.isFile }.sumOf { it.length() }

    fun containersBytes(c: Context): Long = containersDir(c).walkTopDown().filter { it.isFile }.sumOf { it.length() }

    // ---------- containers ----------

    private fun containerFrom(o: JSONObject): WineContainer? {
        val id = o.optString("id", "").takeIf { it.isNotBlank() } ?: return null
        val preset = o.optString("preset", "default").let { if (it in PRESETS) it else "default" }
        return WineContainer(
            id = id,
            name = o.optString("name", "Conteneur").take(48).ifBlank { "Conteneur" },
            width = o.optInt("width", 1024).coerceIn(320, 2560),
            height = o.optInt("height", 768).coerceIn(240, 1600),
            preset = preset,
            virtualDesktop = o.optBoolean("virtualDesktop", true),
            created = o.optLong("created", 0L),
        )
    }

    private fun readContainers(c: Context): List<WineContainer> {
        val f = File(dir(c), CONTAINERS_FILE)
        if (!f.isFile) return emptyList()
        return runCatching {
            val arr = JSONArray(f.readText())
            (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let { containerFrom(it) } }
        }.getOrDefault(emptyList())
    }

    private fun writeContainers(c: Context, list: List<WineContainer>) {
        val arr = JSONArray()
        for (k in list) {
            arr.put(
                JSONObject()
                    .put("id", k.id)
                    .put("name", k.name)
                    .put("width", k.width)
                    .put("height", k.height)
                    .put("preset", k.preset)
                    .put("virtualDesktop", k.virtualDesktop)
                    .put("created", k.created),
            )
        }
        runCatching { File(dir(c), CONTAINERS_FILE).writeText(arr.toString(2)) }
    }

    fun containers(c: Context): List<WineContainer> = synchronized(this) { readContainers(c) }

    fun activeContainer(c: Context): WineContainer? {
        val list = containers(c)
        if (list.isEmpty()) return null
        val id = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_ACTIVE, null)
        return list.firstOrNull { it.id == id } ?: list.first()
    }

    fun selectContainer(c: Context, id: String) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_ACTIVE, id).apply()
    }

    private fun newId(): String = UUID.randomUUID().toString().replace("-", "").take(10)

    /** Creates the first container on demand and adopts a bottle made by an older version. */
    fun ensureContainers(c: Context): List<WineContainer> = synchronized(this) {
        var list = readContainers(c)
        if (list.isEmpty()) {
            val cont = WineContainer(id = newId(), name = "Conteneur 1")
            val legacy = File(home(c), ".wine")
            val dest = prefix(c, cont.id)
            if (legacy.isDirectory && !dest.exists()) {
                dest.parentFile?.mkdirs()
                if (!legacy.renameTo(dest)) {
                    runCatching {
                        legacy.copyRecursively(dest, overwrite = true)
                        legacy.deleteRecursively()
                    }
                }
            }
            list = listOf(cont)
            writeContainers(c, list)
            selectContainer(c, cont.id)
        }
        list
    }

    fun createContainer(
        c: Context,
        name: String,
        width: Int,
        height: Int,
        preset: String,
        virtualDesktop: Boolean,
    ): WineContainer = synchronized(this) {
        val list = readContainers(c).toMutableList()
        val label = name.trim().take(48).ifBlank { "Conteneur ${list.size + 1}" }
        val cont = WineContainer(
            id = newId(),
            name = label,
            width = width.coerceIn(320, 2560),
            height = height.coerceIn(240, 1600),
            preset = if (preset in PRESETS) preset else "default",
            virtualDesktop = virtualDesktop,
        )
        list.add(cont)
        writeContainers(c, list)
        selectContainer(c, cont.id)
        cont
    }

    fun updateContainer(c: Context, cont: WineContainer): WineContainer = synchronized(this) {
        val list = readContainers(c).toMutableList()
        val i = list.indexOfFirst { it.id == cont.id }
        val clean = cont.copy(
            name = cont.name.trim().take(48).ifBlank { "Conteneur" },
            width = cont.width.coerceIn(320, 2560),
            height = cont.height.coerceIn(240, 1600),
            preset = if (cont.preset in PRESETS) cont.preset else "default",
        )
        if (i >= 0) list[i] = clean else list.add(clean)
        writeContainers(c, list)
        clean
    }

    fun deleteContainer(c: Context, id: String): List<WineContainer> = synchronized(this) {
        stopProcesses(c, prefix(c, id).path)
        val list = readContainers(c).filterNot { it.id == id }
        writeContainers(c, list)
        runCatching { containerDir(c, id).deleteRecursively() }
        val current = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_ACTIVE, null)
        if (current == id) {
            val next = list.firstOrNull()?.id
            if (next != null) selectContainer(c, next)
            else c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_ACTIVE).apply()
        }
        list
    }

    // ---------- imported programs and installed applications ----------

    fun isSupported(name: String): Boolean {
        val n = name.lowercase(Locale.ROOT)
        return EXTENSIONS.any { n.endsWith(it) }
    }

    fun apps(c: Context): List<File> =
        appsDir(c).listFiles()?.filter { it.isFile && !it.name.startsWith(".") }?.sortedByDescending { it.lastModified() } ?: emptyList()

    private fun safeName(name: String): String {
        val base = name.substringAfterLast('/').substringAfterLast('\\')
            .replace(Regex("[\\x00-\\x1F\\\\/:*?\"<>|]"), "_")
            .replace("..", "_")
            .trim()
            .take(120)
        return base.ifBlank { "app.exe" }
    }

    suspend fun importApp(c: Context, uri: Uri, name: String? = null): File = withContext(Dispatchers.IO) {
        val display = name?.takeIf { it.isNotBlank() } ?: EngineStore.displayName(c, uri) ?: ("app-" + System.currentTimeMillis() + ".exe")
        val safe = safeName(display)
        if (!isSupported(safe)) {
            throw IllegalStateException("Format non pris en charge / unsupported format : .exe, .msi, .bat, .cmd, .com, .lnk, .url")
        }
        val dir = appsDir(c)
        val out = File(dir, safe)
        val temp = File(dir, ".import-" + System.currentTimeMillis() + ".tmp")
        val input = c.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Impossible d'ouvrir le fichier / cannot open the file")
        try {
            input.use { src -> temp.outputStream().use { dst -> src.copyTo(dst, 256 * 1024) } }
            if (out.exists()) out.delete()
            if (!temp.renameTo(out)) {
                temp.copyTo(out, overwrite = true)
                temp.delete()
            }
        } catch (e: Throwable) {
            runCatching { temp.delete() }
            throw e
        }
        out
    }

    fun removeApp(file: File): Boolean = file.delete()

    /** Start menu shortcuts and programs installed inside the container's Wine prefix. */
    fun installedApps(c: Context, container: WineContainer): List<InstalledApp> {
        val drive = File(prefix(c, container), "drive_c")
        if (!drive.isDirectory) return emptyList()
        val found = LinkedHashMap<String, InstalledApp>()
        fun key(f: File) = runCatching { f.canonicalPath }.getOrDefault(f.absolutePath)
        fun add(f: File, shortcut: Boolean, folder: String) {
            if (!f.isFile) return
            val k = key(f)
            if (k in found || found.size >= 300) return
            found[k] = InstalledApp(f.nameWithoutExtension.ifBlank { f.name }, f, shortcut, folder)
        }

        val startRoots = ArrayList<File>()
        File(drive, "users").listFiles()?.forEach { u ->
            startRoots.add(File(u, "AppData/Roaming/Microsoft/Windows/Start Menu/Programs"))
            startRoots.add(File(u, "Start Menu/Programs"))
            startRoots.add(File(u, "Desktop"))
        }
        startRoots.add(File(drive, "ProgramData/Microsoft/Windows/Start Menu/Programs"))
        for (root in startRoots) {
            if (!root.isDirectory) continue
            runCatching {
                root.walkTopDown().maxDepth(6).forEach { f ->
                    if (f.isFile && f.name.lowercase(Locale.ROOT).endsWith(".lnk")) add(f, true, "")
                }
            }
        }

        val skip = listOf("unins", "setup", "install", "vcredist", "dxsetup", "dotnet", "crash", "redist", "update", "helper")
        for (root in listOf(File(drive, "Program Files"), File(drive, "Program Files (x86)"))) {
            if (!root.isDirectory) continue
            runCatching {
                root.walkTopDown().maxDepth(4).forEach { f ->
                    if (!f.isFile) return@forEach
                    val n = f.name.lowercase(Locale.ROOT)
                    if (!n.endsWith(".exe")) return@forEach
                    if (skip.any { n.contains(it) }) return@forEach
                    add(f, false, root.name)
                }
            }
        }
        return found.values.sortedBy { it.name.lowercase(Locale.ROOT) }.take(300)
    }

    // ---------- installation ----------

    fun reset(c: Context) {
        XvfbRunner.stop()
        rootfs(c).deleteRecursively()
    }

    /** Extracts the Wine/Box64 rootfs and the Xvfb overlay into private storage. */
    suspend fun install(c: Context, onStep: (Float, String) -> Unit): Unit = withContext(Dispatchers.IO) {
        val r = rootfs(c)
        XvfbRunner.stop()
        r.deleteRecursively()
        r.mkdirs()
        onStep(0.01f, "box64")
        c.assets.open(BOX64).use { raw ->
            ZstdInputStream(BufferedInputStream(raw, 1 shl 16)).use { z -> LinuxEngine.extractTar(z, r) }
        }
        val box = box64(c)
        if (!box.exists()) throw IllegalStateException("box64 absent de l'archive / box64 missing from the archive")
        runCatching { Os.chmod(box.path, 0b111101101) }

        val total = runCatching { c.assets.openFd(ROOTFS).length }.getOrDefault(1L).coerceAtLeast(1L)
        onStep(0.03f, "wine")
        c.assets.open(ROOTFS).use { raw ->
            val counted = Counting(BufferedInputStream(raw, 1 shl 16))
            val extracting = java.util.concurrent.atomic.AtomicBoolean(true)
            val watcher = Thread {
                while (extracting.get()) {
                    onStep((0.03f + 0.82f * counted.count / total).coerceIn(0.03f, 0.85f), "wine")
                    runCatching { Thread.sleep(250) }
                }
            }
            watcher.isDaemon = true
            watcher.start()
            try {
                ZstdInputStream(counted).use { z -> LinuxEngine.extractTar(z, r) }
            } finally {
                extracting.set(false)
            }
        }
        onStep(0.88f, "xserver")
        c.assets.open(XSERVER).use { raw ->
            GZIPInputStream(BufferedInputStream(raw, 1 shl 16)).use { gz -> LinuxEngine.extractTar(gz, r) }
        }
        onStep(0.95f, "check")
        finish(c)
        val missing = missingPaths(c)
        if (missing.isNotEmpty()) {
            throw IllegalStateException(
                "Runtime incomplet — chemins manquants / incomplete runtime — missing paths: " + missing.joinToString(", "),
            )
        }
        ensureContainers(c)
        onStep(0.98f, "finish")
        onStep(1f, "done")
    }

    private fun finish(c: Context) {
        val r = rootfs(c)
        for (d in listOf("home/xuser", "tmp", "tmp/.X11-unix", "var/lib/xkb", "etc")) File(r, d).mkdirs()
        val resolv = File(r, "etc/resolv.conf")
        if (!resolv.exists()) resolv.writeText("nameserver 1.1.1.1\nnameserver 8.8.8.8\n")
        val rc = box64rc(c)
        runCatching {
            c.assets.open(BOX64RC).use { input -> rc.outputStream().use { out -> input.copyTo(out) } }
        }
        for (f in listOf(box64(c), loader(c), wine(c), wineserver(c), wineboot(c), xvfb(c), xdotool(c))) {
            if (f.exists()) runCatching { Os.chmod(f.path, 0b111101101) }
        }
    }

    // ---------- commands and environment ----------

    /** Environment of Box64 and Wine, as the Winlator runtime prepares it, adapted to this app's paths. */
    fun wineEnv(c: Context, container: WineContainer): Map<String, String> {
        val r = rootfs(c).path
        val p = prefix(c, container).path
        val m = mutableMapOf(
            "HOME" to "$r/home/xuser",
            "USER" to "xuser",
            "TMPDIR" to "$r/tmp",
            "DISPLAY" to "127.0.0.1:0",
            "PATH" to "$r/opt/wine/bin:$r/usr/local/bin:$r/usr/bin:/system/bin",
            "LD_LIBRARY_PATH" to "$r/usr/lib:$r/lib",
            "BOX64_LD_LIBRARY_PATH" to "$r/lib/x86_64-linux-gnu:$r/usr/lib/x86_64-linux-gnu:$r/opt/wine/lib/wine/x86_64-unix:$r/opt/wine/lib/wine/i386-unix",
            "BOX64_PATH" to "$r/opt/wine/bin:$r/usr/bin",
            "BOX64_NOBANNER" to "1",
            "BOX64_DYNAREC" to "1",
            "BOX64_DYNACACHE" to "0",
            "WINEPREFIX" to p,
            "WINEARCH" to "win64",
            "WINEDLLOVERRIDES" to "mscoree,mshtml=d",
            "WINEDEBUG" to "fixme-all",
            "WINEESYNC" to "1",
            "MESA_DEBUG" to "silent",
            "MESA_NO_ERROR" to "1",
        )
        val rc = box64rc(c)
        if (rc.exists()) m["BOX64_RCFILE"] = rc.path
        when (container.preset) {
            "stable" -> {
                m["BOX64_DYNAREC_STRONGMEM"] = "1"
                m["BOX64_DYNAREC_SAFEFLAGS"] = "2"
                m["BOX64_DYNAREC_FASTNAN"] = "0"
                m["BOX64_DYNAREC_FASTROUND"] = "0"
                m["BOX64_DYNAREC_BIGBLOCK"] = "0"
            }
            "fast" -> {
                m["BOX64_DYNAREC_BIGBLOCK"] = "3"
                m["BOX64_DYNAREC_STRONGMEM"] = "0"
                m["BOX64_DYNAREC_FASTNAN"] = "1"
                m["BOX64_DYNAREC_FASTROUND"] = "2"
                m["BOX64_DYNAREC_CALLRET"] = "3"
            }
        }
        return m
    }

    /**
     * Box64 is an arm64 glibc program whose ELF interpreter names Winlator's own data path.
     * The app starts it with the rootfs loader explicitly; the loader and box64 find the
     * arm64 libraries in usr/lib and the x86_64 ones through BOX64_LD_LIBRARY_PATH.
     */
    fun wineCommand(c: Context, program: String, args: List<String>): List<String> {
        val r = rootfs(c).path
        return listOf(
            loader(c).path,
            "--library-path", "$r/usr/lib:$r/lib",
            box64(c).path,
            program,
        ) + args
    }

    fun wine(c: Context, args: List<String>): List<String> =
        wineCommand(c, wine(c).path, args)

    fun wineBuiltin(c: Context, name: String, args: List<String>): List<String> =
        wineCommand(c, File(rootfs(c), "opt/wine/bin/$name").path, args)

    fun winebootCommand(c: Context): List<String> = wineBuiltin(c, "wineboot", listOf("-u"))
    fun wineserverKillCommand(c: Context): List<String> = wineBuiltin(c, "wineserver", listOf("-k"))

    /** Launches an imported file or an installed application. */
    fun launchCommand(c: Context, file: File): List<String> {
        val n = file.name.lowercase(Locale.ROOT)
        return when {
            n.endsWith(".exe") -> wine(c, listOf(file.absolutePath))
            n.endsWith(".msi") -> wineBuiltin(c, "msiexec", listOf("/i", file.absolutePath))
            else -> wine(c, listOf("start", "/unix", file.absolutePath))
        }
    }

    /** Applies the virtual desktop setting; [configureResolutionCommand] sets its size. */
    fun configureCommand(c: Context, container: WineContainer): List<String> {
        return if (container.virtualDesktop) {
            wine(c, listOf(
                "reg", "add", "HKCU\\Software\\Wine\\Explorer", "/v", "Desktop", "/d", "Default", "/f",
            ))
        } else {
            wine(c, listOf(
                "reg", "delete", "HKCU\\Software\\Wine\\Explorer", "/v", "Desktop", "/f",
            ))
        }
    }

    fun configureResolutionCommand(c: Context, container: WineContainer): List<String> =
        wine(c, listOf(
            "reg", "add", "HKCU\\Software\\Wine\\Explorer\\Desktops", "/v", "Default",
            "/d", container.resolution, "/f",
        ))

    // ---------- proot / X11 ----------

    /** proot itself is a bionic program: its own libraries sit in the app's native library folder. */
    fun prootEnv(c: Context): Map<String, String> = mapOf(
        "PROOT_TMP_DIR" to tmp(c).path,
        "PROOT_NO_SECCOMP" to "1",
        "LD_LIBRARY_PATH" to LinuxEngine.nativeDir(c),
    )

    fun prootArgv(c: Context, guest: List<String>): List<String> {
        val r = rootfs(c).path
        return listOf(
            proot(c), "--link2symlink", "-0", "-r", r,
            "-b", "/dev", "-b", "/proc", "-b", "/sys", "-b", "/dev/urandom:/dev/random",
            "-w", "/",
        ) + guest
    }

    fun xvfbCommand(c: Context, width: Int, height: Int): List<String> =
        prootArgv(c, listOf(
            "/usr/bin/env", "-i",
            "HOME=/home/xuser", "DISPLAY=:0", "TMPDIR=/tmp", "PATH=/usr/local/bin:/usr/bin:/bin",
            "/usr/bin/Xvfb", ":0",
            "-screen", "0", "${width}x${height}x24",
            "-fbdir", "/tmp",
            "-dpi", "96",
            "-listen", "tcp", "-nolisten", "local", "-ac", "-noreset",
        ))

    fun xdotoolArgv(c: Context, args: List<String>): List<String> =
        prootArgv(c, listOf(
            "/usr/bin/env", "-i",
            "HOME=/home/xuser", "DISPLAY=:0", "PATH=/usr/bin:/bin",
            "/usr/bin/xdotool",
        ) + args)

    // ---------- process cleanup ----------

    /** Kills the Wine processes of one prefix (all of them carry WINEPREFIX in their environment). */
    fun stopProcesses(c: Context, prefixPath: String, timeoutMs: Long = 0L) {
        runCatching {
            val pb = ProcessBuilder(wineserverKillCommand(c)).directory(rootfs(c))
            pb.environment().putAll(wineEnv(c, WineContainer("stop", "stop")))
            pb.environment()["WINEPREFIX"] = prefixPath
            pb.redirectErrorStream(true)
            val p = pb.start()
            if (timeoutMs > 0) p.waitFor(timeoutMs, java.util.concurrent.TimeUnit.MILLISECONDS) else p.waitFor()
            if (p.isAlive) p.destroyForcibly()
        }
        val needle = "WINEPREFIX=$prefixPath"
        runCatching {
            File("/proc").listFiles()?.forEach { p ->
                val pid = p.name.toIntOrNull() ?: return@forEach
                if (pid == android.os.Process.myPid()) return@forEach
                val env = runCatching { File(p, "environ").readBytes() }.getOrNull() ?: return@forEach
                val has = String(env, Charsets.UTF_8).split('\u0000').any { it == needle }
                if (has) runCatching { android.os.Process.sendSignal(pid, 9) }
            }
        }
    }

    private class Counting(src: InputStream) : FilterInputStream(src) {
        @Volatile var count: Long = 0L
        override fun read(): Int {
            val r = super.read()
            if (r >= 0) count++
            return r
        }
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            val r = super.read(b, off, len)
            if (r > 0) count += r
            return r
        }
    }
}

/** Runs the real X server (Xvfb) of the Windows module in the app's process. */
object XvfbRunner {
    @Volatile private var process: Process? = null
    @Volatile private var output: (String) -> Unit = { }

    fun running(): Boolean = process?.isAlive == true

    fun start(c: Context, width: Int, height: Int, onLine: (String) -> Unit = {}) {
        if (running()) return
        output = onLine
        val r = WindowsEngine.rootfs(c)
        val tmp = WindowsEngine.tmp(c)
        File(tmp, ".X11-unix").mkdirs()
        WindowsEngine.framebuffer(c).delete()
        runCatching { File(tmp, ".X0-lock").delete() }
        runCatching { File(tmp, ".X11-unix/X0").delete() }
        val pb = ProcessBuilder(WindowsEngine.xvfbCommand(c, width, height)).directory(r)
        pb.environment().putAll(WindowsEngine.prootEnv(c))
        pb.redirectErrorStream(true)
        val p = pb.start()
        process = p
        Thread {
            runCatching {
                p.inputStream.bufferedReader().use { br ->
                    while (true) {
                        val line = br.readLine() ?: break
                        output(line)
                    }
                }
            }
        }.apply { isDaemon = true; start() }
    }

    fun stop() {
        process?.let { p ->
            runCatching { p.destroy() }
            runCatching { p.destroyForcibly() }
        }
        process = null
    }
}

/** Sends pointer and keyboard events to Xvfb with xdotool, one at a time, merging queued moves. */
object WindowsInput {
    private data class Job(val c: Context, val args: List<String>, val move: Boolean)

    private val lock = Object()
    private val queue = ArrayDeque<Job>()
    private var worker: Thread? = null
    private val recentErrors = ArrayDeque<String>()

    private fun enqueue(c: Context, args: List<String>, move: Boolean = false) {
        val app = c.applicationContext
        synchronized(lock) {
            if (move) {
                if (queue.isNotEmpty() && queue.last().move) queue.removeLast()
            }
            if (queue.size > 64) queue.removeFirst()
            queue.addLast(Job(app, args, move))
            if (worker?.isAlive != true) {
                worker = Thread {
                    while (true) {
                        val job = synchronized(lock) {
                            while (queue.isEmpty()) lock.wait()
                            queue.removeFirst()
                        }
                        runJob(job)
                    }
                }.apply { isDaemon = true; name = "win-input"; start() }
            }
            lock.notifyAll()
        }
    }

    private fun runJob(job: Job) {
        val c = job.c
        runCatching {
            val pb = ProcessBuilder(WindowsEngine.xdotoolArgv(c, job.args)).directory(WindowsEngine.rootfs(c))
            pb.environment().putAll(WindowsEngine.prootEnv(c))
            pb.redirectErrorStream(true)
            val p = pb.start()
            if (!p.waitFor(10, java.util.concurrent.TimeUnit.SECONDS)) p.destroyForcibly()
            val text = p.inputStream.bufferedReader().use { it.readText() }.trim()
            if (text.isNotEmpty()) synchronized(recentErrors) {
                if (recentErrors.size > 4) recentErrors.removeFirst()
                recentErrors.addLast(text.take(200))
            }
        }
    }

    fun lastErrors(): List<String> = synchronized(recentErrors) { recentErrors.toList() }

    fun click(c: Context, x: Int, y: Int, button: Int = 1, repeat: Int = 1) {
        val a = mutableListOf("mousemove", x.toString(), y.toString(), "click")
        if (repeat > 1) {
            a.add("--repeat"); a.add(repeat.toString()); a.add("--delay"); a.add("90")
        }
        a.add(button.toString())
        enqueue(c, a)
    }

    fun doubleClick(c: Context, x: Int, y: Int) = click(c, x, y, 1, 2)
    fun rightClick(c: Context, x: Int, y: Int) = click(c, x, y, 3, 1)
    fun scroll(c: Context, up: Boolean) = enqueue(c, listOf("click", if (up) "4" else "5"))
    fun mouseDown(c: Context, x: Int, y: Int, button: Int = 1) = enqueue(c, listOf("mousemove", x.toString(), y.toString(), "mousedown", button.toString()))
    fun mouseMove(c: Context, x: Int, y: Int) = enqueue(c, listOf("mousemove", x.toString(), y.toString()), move = true)
    fun mouseUp(c: Context, button: Int = 1) = enqueue(c, listOf("mouseup", button.toString()))

    fun key(c: Context, key: String) = enqueue(c, listOf("key", key))
    fun keyDown(c: Context, key: String) = enqueue(c, listOf("keydown", key))
    fun keyUp(c: Context, key: String) = enqueue(c, listOf("keyup", key))

    fun typeText(c: Context, text: String) {
        if (text.isEmpty()) return
        val part = text.take(1500)
        enqueue(c, listOf("type", "--delay", "12", "--clearmodifiers", "--", part))
    }

    fun reset() {
        synchronized(lock) {
            queue.clear()
            synchronized(recentErrors) { recentErrors.clear() }
        }
    }
}

/** Optional notification for the end of the runtime installation. */
object WindowsNotify {
    private const val CHANNEL = "windows_runtime"
    private const val ID = 4101

    fun granted(c: Context): Boolean =
        Build.VERSION.SDK_INT < 33 || c.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun channel(c: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = c.getSystemService(NotificationManager::class.java) ?: return
            if (nm.getNotificationChannel(CHANNEL) == null) {
                val ch = NotificationChannel(CHANNEL, "Windows", NotificationManager.IMPORTANCE_DEFAULT)
                nm.createNotificationChannel(ch)
            }
        }
    }

    fun done(c: Context, fr: Boolean, ok: Boolean) {
        if (!granted(c)) return
        runCatching {
            channel(c)
            val nm = c.getSystemService(NotificationManager::class.java) ?: return
            val intent = Intent(c, HubActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            val pi = PendingIntent.getActivity(c, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val n = NotificationCompat.Builder(c, CHANNEL)
                .setSmallIcon(R.drawable.ic_download)
                .setContentTitle(if (fr) "Module Windows" else "Windows module")
                .setContentText(
                    when {
                        ok && fr -> "Runtime Windows installé."
                        ok -> "Windows runtime installed."
                        fr -> "Installation du runtime Windows impossible."
                        else -> "Windows runtime installation failed."
                    },
                )
                .setAutoCancel(true)
                .setContentIntent(pi)
                .build()
            nm.notify(ID, n)
        }
    }
}
