package com.cameleonnbss.multiandroid.hub

import android.content.Context
import android.system.Os
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.tukaani.xz.XZInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.zip.GZIPInputStream

/** Disk use of the Linux module: the rootfs, the home folder and leftover temporary files. */
data class LinuxDisk(
    val rootfsBytes: Long,
    val homeBytes: Long,
    val tempBytes: Long,
    val freeBytes: Long,
    val totalBytes: Long,
) {
    val usedBytes: Long get() = rootfsBytes + homeBytes + tempBytes
}

/**
 * The Linux engine inside Multi-Android. proot (Termux package, GPL-2.0), Talloc and libandroid-shmem come with the
 * APK as native libraries; the Alpine mini rootfs is bundled as an asset and can also be downloaded from the Linux
 * page. A session is a real proot shell on the app's terminal.
 */
object LinuxEngine {
    private const val PREFS = "linux_module"
    private const val KEY_DISTRO = "installed_distro"

    fun dir(c: Context): File = File(c.filesDir, "linux").apply { mkdirs() }
    fun rootfs(c: Context): File = File(dir(c), "rootfs")
    fun home(c: Context): File = File(dir(c), "root").apply { mkdirs() }
    fun tmp(c: Context): File = File(dir(c), "tmp").apply { mkdirs() }
    fun nativeDir(c: Context): String = c.applicationInfo.nativeLibraryDir
    fun proot(c: Context): String = File(nativeDir(c), "libproot.so").path
    fun hasBinaries(c: Context): Boolean =
        File(proot(c)).exists() && File(nativeDir(c), "libtalloc.so").exists() && File(nativeDir(c), "libandroid-shmem.so").exists()
    fun hasRootfs(c: Context): Boolean = File(rootfs(c), "bin/sh").exists()
    fun ready(c: Context): Boolean = hasBinaries(c) && hasRootfs(c)

    /** Removes the rootfs, the home folder, temporary files and temporary archives, then makes the folders again. */
    fun reset(c: Context) {
        rootfs(c).deleteRecursively()
        home(c).deleteRecursively()
        tmp(c).deleteRecursively()
        File(dir(c), "downloads").deleteRecursively()
        dir(c).mkdirs()
        home(c)
        tmp(c)
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_DISTRO).apply()
    }

    /** Removes incomplete downloads and leftovers; returns the number of bytes freed. */
    fun cleanTemp(c: Context): Long {
        var freed = 0L
        fun clear(d: File) {
            d.listFiles()?.forEach { f ->
                if (!f.isDirectory) {
                    freed += f.length()
                    runCatching { f.delete() }
                }
            }
        }
        clear(File(dir(c), "downloads"))
        clear(tmp(c))
        return freed
    }

    private fun sizeOf(f: File): Long =
        if (!f.exists()) 0L else f.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    fun disk(c: Context): LinuxDisk {
        val d = dir(c)
        return LinuxDisk(
            rootfsBytes = sizeOf(File(d, "rootfs")),
            homeBytes = sizeOf(File(d, "root")),
            tempBytes = sizeOf(File(d, "downloads")) + sizeOf(File(d, "tmp")),
            freeBytes = d.usableSpace,
            totalBytes = d.totalSpace,
        )
    }

    fun usedBytes(c: Context): Long = disk(c).usedBytes

    /** Records which distribution was installed last, so the page can mark it. */
    fun markInstalled(c: Context, id: String) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_DISTRO, id).apply()
    }

    fun installedId(c: Context): String =
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_DISTRO, "").orEmpty()

    /** True when this distribution is the one currently installed in the rootfs. */
    fun matches(c: Context, d: LinuxDistro): Boolean {
        if (!hasRootfs(c)) return false
        val id = installedId(c)
        if (id.isNotEmpty()) {
            return id == d.id ||
                (id == "bundled" && d.id == "alpine") ||
                (id == "alpine" && d.id == "bundled")
        }
        val text = runCatching { File(rootfs(c), "etc/os-release").readText() }.getOrDefault("")
        val oid = Regex("(?m)^ID=\"?([^\"\\n]+)\"?").find(text)?.groupValues?.get(1)?.lowercase().orEmpty()
        return oid.isNotEmpty() && (oid == d.id || (oid == "arch" && d.id == "arch"))
    }

    /** Name of the distribution installed in the rootfs, read from /etc/os-release. */
    fun distroName(c: Context): String {
        val f = File(rootfs(c), "etc/os-release")
        if (!f.exists()) return if (hasRootfs(c)) "Alpine Linux" else ""
        val text = runCatching { f.readText() }.getOrDefault("")
        val pretty = Regex("(?m)^PRETTY_NAME=\"?([^\"\\n]+)\"?").find(text)?.groupValues?.get(1)
        val name = Regex("(?m)^NAME=\"?([^\"\\n]+)\"?").find(text)?.groupValues?.get(1)
        return (pretty ?: name ?: "Linux").trim()
    }

    /** Package manager commands of the installed distribution. */
    fun updateCommand(c: Context): List<String> = when {
        File(rootfs(c), "usr/bin/apt-get").exists() || File(rootfs(c), "usr/bin/apt").exists() ->
            listOf("apt-get", "update", "&&", "apt-get", "upgrade", "-y")
        File(rootfs(c), "usr/bin/pacman").exists() -> listOf("pacman", "-Syu", "--noconfirm")
        else -> listOf("apk", "update", "&&", "apk", "upgrade", "-y")
    }
    fun installCommand(c: Context, packages: List<String>): List<String> = when {
        File(rootfs(c), "usr/bin/apt-get").exists() || File(rootfs(c), "usr/bin/apt").exists() ->
            listOf("apt-get", "update", "&&", "apt-get", "install", "-y") + packages
        File(rootfs(c), "usr/bin/pacman").exists() -> listOf("pacman", "-Sy", "--noconfirm", "--needed") + packages
        else -> listOf("apk", "add") + packages
    }
    fun shellLine(words: List<String>): String = words.joinToString(" ") { w ->
        if (w == "&&" || w.matches(Regex("[A-Za-z0-9_./:=+-]+"))) w else "'" + w.replace("'", "'\\''") + "'"
    }

    fun environment(c: Context): Map<String, String> = mapOf(
        "PROOT_TMP_DIR" to tmp(c).path,
        "PROOT_NO_SECCOMP" to "1",
        "LD_LIBRARY_PATH" to nativeDir(c),
    )

    fun command(c: Context): List<String> = listOf(
        proot(c),
        "--link2symlink",
        "-0",
        "-r", rootfs(c).path,
        "-b", "/dev",
        "-b", "/proc",
        "-b", "/sys",
        "-b", "/dev/urandom:/dev/random",
        "-b", home(c).path + ":/root",
        "-w", "/root",
        "/usr/bin/env", "-i",
        "HOME=/root", "TERM=xterm-256color",
        "PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin",
        "/bin/sh", "-i",
    )

    /** Extracts the Alpine mini rootfs bundled in the APK (stored as a .tar or .tar.gz asset). */
    suspend fun extractAsset(c: Context): Unit = withContext(Dispatchers.IO) {
        rootfs(c).deleteRecursively()
        val gz = runCatching { c.assets.open("engines/alpine.tar.gz") }.getOrNull()
        val raw = runCatching { c.assets.open("engines/alpine.tar") }.getOrNull()
        when {
            gz != null -> gz.use { input -> GZIPInputStream(BufferedInputStream(input)).use { extractTar(it, rootfs(c)) } }
            raw != null -> raw.use { input ->
                BufferedInputStream(input).use { buffered ->
                    buffered.mark(2)
                    val a = buffered.read()
                    val b = buffered.read()
                    buffered.reset()
                    if (a == 0x1f && b == 0x8b) GZIPInputStream(buffered).use { extractTar(it, rootfs(c)) }
                    else extractTar(buffered, rootfs(c))
                }
            }
            else -> throw LinuxError("archive", "engines/alpine.tar absent de l'APK")
        }
        finish(c)
        markInstalled(c, "bundled")
    }

    /** Extracts a rootfs archive (tar.gz, tgz, tar, tar.xz or txz) into the Linux module's private folder. */
    suspend fun extractArchive(
        c: Context,
        archive: File,
        onProgress: (done: Long, total: Long) -> Unit = { _, _ -> },
        cancelled: () -> Boolean = { false },
    ): Unit = withContext(Dispatchers.IO) {
        val n = archive.name.lowercase()
        rootfs(c).deleteRecursively()
        rootfs(c).mkdirs()
        val length = archive.length().coerceAtLeast(1L)
        var last = 0L
        val counted = CountingStream(archive.inputStream()) { read ->
            val now = System.currentTimeMillis()
            if (now - last > 200) {
                last = now
                onProgress(read.coerceAtMost(length), length)
            }
        }
        try {
            when {
                n.endsWith(".tar.gz") || n.endsWith(".tgz") ->
                    GZIPInputStream(BufferedInputStream(counted)).use { extractTar(it, rootfs(c), cancelled) }
                n.endsWith(".tar.xz") || n.endsWith(".txz") ->
                    XZInputStream(BufferedInputStream(counted)).use { extractTar(it, rootfs(c), cancelled) }
                n.endsWith(".tar") -> BufferedInputStream(counted).use { extractTar(it, rootfs(c), cancelled) }
                else -> throw LinuxError("archive", archive.name)
            }
            onProgress(length, length)
        } catch (t: Throwable) {
            throw when (t) {
                is CancellationException -> t
                is LinuxError -> t
                else -> LinuxError("archive", t.message ?: "")
            }
        } finally {
            runCatching { counted.close() }
        }
        finish(c)
    }

    private class CountingStream(private val inner: InputStream, private val onRead: (Long) -> Unit) : InputStream() {
        private var count = 0L
        private fun tick(n: Long) {
            count += n
            onRead(count)
        }
        override fun read(): Int {
            val b = inner.read()
            if (b >= 0) tick(1)
            return b
        }
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            val n = inner.read(b, off, len)
            if (n > 0) tick(n.toLong())
            return n
        }
        override fun close() = inner.close()
    }

    private fun finish(c: Context) {
        val etc = File(rootfs(c), "etc").apply { mkdirs() }
        val resolv = File(etc, "resolv.conf")
        if (!resolv.exists()) resolv.writeText("nameserver 1.1.1.1\nnameserver 8.8.8.8\n")
        else runCatching { if (resolv.length() == 0L) resolv.writeText("nameserver 1.1.1.1\nnameserver 8.8.8.8\n") }
        home(c)
        tmp(c)
    }

    private fun safePath(root: File, name: String): File? {
        val clean = name.removePrefix("./").trimStart('/')
        if (clean.isEmpty() || clean == ".") return null
        val parts = clean.split('/')
        if (parts.any { it == ".." }) return null
        return File(root, parts.joinToString("/"))
    }

    internal fun extractTar(input: InputStream, root: File, cancelled: () -> Boolean = { false }) {
        root.mkdirs()
        val header = ByteArray(512)
        var longName: String? = null
        var paxPath: String? = null

        fun readHeader(): Boolean {
            var off = 0
            while (off < 512) {
                val r = input.read(header, off, 512 - off)
                if (r < 0) return false
                off += r
            }
            return true
        }
        fun cstr(b: ByteArray, off: Int, len: Int): String {
            var end = off
            while (end < off + len && b[end] != 0.toByte()) end++
            return String(b, off, end - off, Charsets.UTF_8)
        }
        fun skip(n: Long) {
            var left = n
            val buf = ByteArray(8192)
            while (left > 0) {
                if (cancelled()) throw CancellationException("cancelled")
                val r = input.read(buf, 0, minOf(buf.size.toLong(), left).toInt())
                if (r < 0) break
                left -= r
            }
        }
        fun readBytes(n: Int): ByteArray {
            val b = ByteArray(n)
            var off = 0
            while (off < n) {
                val r = input.read(b, off, n - off)
                if (r < 0) break
                off += r
            }
            return b
        }

        while (readHeader()) {
            if (cancelled()) throw CancellationException("cancelled")
            var any = false
            for (b in header) if (b != 0.toByte()) { any = true; break }
            if (!any) break
            val name = cstr(header, 0, 100)
            val prefix = cstr(header, 345, 155)
            val mode = (cstr(header, 100, 8).trim().trim('\u0000', ' ').toIntOrNull(8) ?: 0)
            val size = (cstr(header, 124, 12).trim().trim('\u0000', ' ').toLongOrNull(8) ?: 0L)
            val type = header[156].toInt().toChar()
            val link = cstr(header, 157, 100)
            val padded = ((size + 511) / 512) * 512
            val full = longName ?: paxPath ?: (if (prefix.isNotEmpty()) "$prefix/$name" else name)

            when (type) {
                'L' -> {
                    longName = String(readBytes(size.toInt()), Charsets.UTF_8).trimEnd('\u0000')
                    skip(padded - size)
                }
                'x', 'g' -> {
                    val txt = String(readBytes(size.toInt()), Charsets.UTF_8)
                    val m = Regex("(?m)^\\d+ path=(.*)$").find(txt)
                    if (m != null) paxPath = m.groupValues[1]
                    skip(padded - size)
                }
                'K' -> skip(padded)
                else -> {
                    val dest = safePath(root, full)
                    if (dest != null) {
                        when (type) {
                            '5' -> dest.mkdirs()
                            '0', '\u0000', '7' -> {
                                dest.parentFile?.mkdirs()
                                if (dest.exists()) dest.delete()
                                var left = size
                                FileOutputStream(dest).use { out ->
                                    val buf = ByteArray(65536)
                                    while (left > 0) {
                                        if (cancelled()) throw CancellationException("cancelled")
                                        val r = input.read(buf, 0, minOf(buf.size.toLong(), left).toInt())
                                        if (r < 0) break
                                        out.write(buf, 0, r)
                                        left -= r
                                    }
                                }
                                val bits = if (mode and 0b001001001 != 0) 0b111101101 else 0b110100100
                                runCatching { Os.chmod(dest.path, bits) }
                            }
                            '2' -> {
                                dest.parentFile?.mkdirs()
                                if (dest.exists()) dest.delete()
                                runCatching { Os.symlink(link, dest.path) }
                            }
                            '1' -> {
                                dest.parentFile?.mkdirs()
                                val target = safePath(root, link)
                                if (target != null && target.exists()) {
                                    if (dest.exists()) dest.delete()
                                    val ok = runCatching { Os.link(target.path, dest.path) }.isSuccess
                                    if (!ok) runCatching { target.copyTo(dest, overwrite = true) }
                                }
                            }
                        }
                    }
                    skip(padded - size)
                }
            }
            longName = null
            paxPath = null
        }
    }
}
