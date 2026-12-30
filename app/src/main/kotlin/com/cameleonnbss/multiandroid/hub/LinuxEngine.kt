package com.cameleonnbss.multiandroid.hub

import android.content.Context
import android.system.Os
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.tukaani.xz.XZInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.zip.GZIPInputStream

/**
 * The Linux engine inside Multi-Android. proot (Termux package, GPL-2.0), Talloc and libandroid-shmem come with the
 * APK as native libraries; the Alpine mini rootfs is bundled as an asset and can also be downloaded from the Linux
 * page. A session is a real proot shell on the app's terminal.
 */
object LinuxEngine {
    fun dir(c: Context): File = File(c.filesDir, "linux").apply { mkdirs() }
    fun rootfs(c: Context): File = File(dir(c), "rootfs")
    fun home(c: Context): File = File(dir(c), "root").apply { mkdirs() }
    fun tmp(c: Context): File = File(dir(c), "tmp").apply { mkdirs() }
    fun nativeDir(c: Context): String = c.applicationInfo.nativeLibraryDir
    fun proot(c: Context): String = File(nativeDir(c), "libproot.so").path
    fun hasBinaries(c: Context): Boolean = File(proot(c)).exists() && File(nativeDir(c), "libtalloc.so").exists()
    fun hasRootfs(c: Context): Boolean = File(rootfs(c), "bin/sh").exists()
    fun ready(c: Context): Boolean = hasBinaries(c) && hasRootfs(c)
    fun reset(c: Context) { rootfs(c).deleteRecursively(); dir(c).mkdirs() }
    fun usedBytes(c: Context): Long = rootfs(c).walkTopDown().filter { it.isFile }.sumOf { it.length() }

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
            else -> throw IllegalStateException("rootfs Alpine absent de l'APK / Alpine rootfs missing from the APK")
        }
        finish(c)
    }

    /** Extracts a rootfs archive (tar.gz, tgz, tar, tar.xz or txz) into the Linux module's private folder. */
    suspend fun extractArchive(c: Context, archive: File): Unit = withContext(Dispatchers.IO) {
        val n = archive.name.lowercase()
        rootfs(c).deleteRecursively()
        rootfs(c).mkdirs()
        when {
            n.endsWith(".tar.gz") || n.endsWith(".tgz") ->
                GZIPInputStream(BufferedInputStream(archive.inputStream())).use { extractTar(it, rootfs(c)) }
            n.endsWith(".tar.xz") || n.endsWith(".txz") ->
                XZInputStream(BufferedInputStream(archive.inputStream())).use { extractTar(it, rootfs(c)) }
            n.endsWith(".tar") -> BufferedInputStream(archive.inputStream()).use { extractTar(it, rootfs(c)) }
            else -> throw IllegalStateException("rootfs tar.gz, tar.xz ou tar attendu / tar.gz, tar.xz or tar rootfs expected")
        }
        finish(c)
    }

    private fun finish(c: Context) {
        val etc = File(rootfs(c), "etc").apply { mkdirs() }
        val resolv = File(etc, "resolv.conf")
        if (!resolv.exists()) resolv.writeText("nameserver 1.1.1.1\nnameserver 8.8.8.8\n")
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

    internal fun extractTar(input: InputStream, root: File) {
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
                                        val r = input.read(buf, 0, minOf(buf.size.toLong(), left).toInt())
                                        if (r < 0) break
                                        out.write(buf, 0, r)
                                        left -= r
                                    }
                                }
                                runCatching { Os.chmod(dest.path, if (mode and 0b001001001 != 0) 0b111101101 else 0b110100100) }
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
