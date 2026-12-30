package com.cameleonnbss.multiandroid.hub

import android.content.Context
import android.net.Uri
import android.system.Os
import com.github.luben.zstd.ZstdInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.FilterInputStream
import java.io.InputStream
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
 * No root and no custom kernel are needed. The bottle (WINEPREFIX) is a real
 * Wine prefix in the app's private storage.
 *
 * Wine draws its windows on an X11 server. A real X server, Xvfb (X.Org, MIT),
 * runs in the Winlator glibc rootfs through proot, which Multi-Android already
 * bundles. Xvfb writes its framebuffer to a file that the app displays, and
 * xdotool sends the taps to it. Without X11, Wine's GUI driver stops with
 * "cannot open display"; the app shows the real error text of Wine.
 */
object WindowsEngine {
    private const val ROOTFS = "windows/rootfs.tar.zst"
    private const val BOX64 = "windows/box64.tzst"
    private const val BOX64RC = "windows/box64rc"
    private const val XSERVER = "windows/xserver.tar.gz"

    fun dir(c: Context): File = File(c.filesDir, "windows").apply { mkdirs() }
    fun rootfs(c: Context): File = File(dir(c), "rootfs")
    fun home(c: Context): File = File(rootfs(c), "home/xuser")
    fun tmp(c: Context): File = File(rootfs(c), "tmp")
    fun bottle(c: Context): File = File(home(c), ".wine")
    fun box64(c: Context): File = File(rootfs(c), "usr/local/bin/box64")
    fun loader(c: Context): File = File(rootfs(c), "lib/ld-linux-aarch64.so.1")
    fun xvfb(c: Context): File = File(rootfs(c), "usr/bin/Xvfb")
    fun framebuffer(c: Context): File = File(tmp(c), "Xvfb_screen0")
    fun appsDir(c: Context): File = File(dir(c), "apps").apply { mkdirs() }
    fun proot(c: Context): String = LinuxEngine.proot(c)

    fun hasBinaries(c: Context): Boolean =
        File(LinuxEngine.nativeDir(c), "libproot.so").exists() && File(LinuxEngine.nativeDir(c), "libtalloc.so").exists()

    fun hasRuntime(c: Context): Boolean =
        hasBinaries(c) && File(rootfs(c), "opt/wine/bin/wine").exists() && box64(c).exists() && xvfb(c).exists()

    fun ready(c: Context): Boolean = hasRuntime(c)

    fun bottleReady(c: Context): Boolean = File(bottle(c), "system.reg").exists()

    fun usedBytes(c: Context): Long = rootfs(c).walkTopDown().filter { it.isFile }.sumOf { it.length() }

    fun apps(c: Context): List<File> =
        appsDir(c).listFiles()?.filter { it.isFile }?.sortedByDescending { it.lastModified() } ?: emptyList()

    private fun safeName(name: String): String =
        name.substringAfterLast('/').substringAfterLast('\\').replace("..", "_").ifBlank { "app.exe" }

    suspend fun importApp(c: Context, uri: Uri, name: String? = null): File = withContext(Dispatchers.IO) {
        val display = name?.takeIf { it.isNotBlank() } ?: EngineStore.displayName(c, uri) ?: ("app-" + System.currentTimeMillis() + ".exe")
        val out = File(appsDir(c), safeName(display))
        val input = c.contentResolver.openInputStream(uri) ?: throw IllegalStateException("Impossible d'ouvrir le fichier / cannot open the file")
        input.use { src -> out.outputStream().use { dst -> src.copyTo(dst, 256 * 1024) } }
        out
    }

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
        box.parentFile?.mkdirs()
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
        onStep(0.97f, "finish")
        finish(c)
        runCatching { Os.chmod(xvfb(c).path, 0b111101101) }
        onStep(1f, "done")
    }

    private fun finish(c: Context) {
        val r = rootfs(c)
        for (d in listOf("home/xuser", "tmp", "tmp/.X11-unix", "var/lib/xkb", "etc")) File(r, d).mkdirs()
        val resolv = File(r, "etc/resolv.conf")
        if (!resolv.exists()) resolv.writeText("nameserver 1.1.1.1\nnameserver 8.8.8.8\n")
        val rc = File(r, "etc/config.box64rc")
        runCatching {
            c.assets.open(BOX64RC).use { input -> rc.outputStream().use { out -> input.copyTo(out) } }
        }
        val box = box64(c)
        if (box.exists()) runCatching { Os.chmod(box.path, 0b111101101) }
        if (xvfb(c).exists()) runCatching { Os.chmod(xvfb(c).path, 0b111101101) }
    }

    /** Environment of Box64 and Wine, as the Winlator runtime prepares it. */
    fun wineEnv(c: Context): Map<String, String> {
        val r = rootfs(c).path
        return mapOf(
            "HOME" to "$r/home/xuser",
            "USER" to "xuser",
            "TMPDIR" to "$r/tmp",
            "DISPLAY" to "127.0.0.1:0",
            "PATH" to "$r/opt/wine/bin:$r/usr/local/bin:$r/usr/bin",
            "LD_LIBRARY_PATH" to "$r/lib",
            "BOX64_LD_LIBRARY_PATH" to "$r/lib/x86_64-linux-gnu",
            "BOX64_NOBANNER" to "1",
            "BOX64_DYNAREC" to "1",
            "BOX64_DYNACACHE" to "0",
            "BOX64_DYNAREC_NOHOSTEXT" to "lrcpc2",
            "WINEPREFIX" to bottle(c).path,
            "WINEDLLOVERRIDES" to "mscoree,mshtml=d",
            "WINEDEBUG" to "fixme-all",
            "WINEESYNC" to "1",
            "MESA_DEBUG" to "silent",
            "MESA_NO_ERROR" to "1",
        )
    }

    /** Box64 is an arm64 glibc program: the loader of the rootfs starts it explicitly. */
    fun wineCommand(c: Context, args: List<String>): List<String> {
        val r = rootfs(c).path
        return listOf(loader(c).path, "--library-path", "$r/lib:$r/usr/lib", box64(c).path, "wine") + args
    }

    fun winebootCommand(c: Context): List<String> = wineCommand(c, listOf("wineboot", "-u"))
    fun wineAppCommand(c: Context, exe: File): List<String> = wineCommand(c, listOf(exe.absolutePath))

    /** Environment of proot: proot itself uses the app's native libraries, the guest uses the rootfs libraries. */
    fun prootEnv(c: Context): Map<String, String> {
        val r = rootfs(c).path
        return mapOf(
            "PROOT_TMP_DIR" to tmp(c).path,
            "PROOT_NO_SECCOMP" to "1",
            "LD_LIBRARY_PATH" to LinuxEngine.nativeDir(c) + ":" + "$r/lib:$r/usr/lib",
            "DISPLAY" to "127.0.0.1:0",
            "HOME" to "$r/home/xuser",
            "TMPDIR" to "/tmp",
            "PATH" to "/usr/bin:/usr/local/bin:/bin",
        )
    }

    fun prootArgv(c: Context, guest: List<String>): List<String> {
        val r = rootfs(c).path
        return listOf(
            proot(c), "--link2symlink", "-0", "-r", r,
            "-b", "/dev", "-b", "/proc", "-b", "/sys", "-b", "/dev/urandom:/dev/random",
            "-w", "/",
        ) + guest
    }

    fun xvfbCommand(c: Context): List<String> =
        prootArgv(c, listOf(
            "/usr/bin/Xvfb", ":0",
            "-screen", "0", "1024x768x24",
            "-fbdir", "/tmp",
            "-listen", "tcp", "-nolisten", "local", "-ac",
        ))

    fun click(c: Context, x: Int, y: Int) {
        val argv = prootArgv(c, listOf("/usr/bin/xdotool", "mousemove", x.toString(), y.toString(), "click", "1"))
        runCatching {
            ProcessBuilder(argv).directory(rootfs(c)).apply { environment().putAll(prootEnv(c)) }
                .redirectErrorStream(true).start()
        }
    }

    private class Counting(override val `in`: InputStream) : FilterInputStream(`in`) {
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
    @Volatile private var output: (String) -> Unit = {}

    fun running(): Boolean = process?.isAlive == true

    fun start(c: Context, onLine: (String) -> Unit = {}) {
        if (running()) return
        output = onLine
        val r = WindowsEngine.rootfs(c)
        File(r, "tmp/.X11-unix").mkdirs()
        WindowsEngine.framebuffer(c).delete()
        val pb = ProcessBuilder(WindowsEngine.xvfbCommand(c)).directory(r)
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
