package com.cameleonnbss.multiandroid.hub

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.cameleonnbss.multiandroid.emulator.formatBytes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.security.MessageDigest
import javax.net.ssl.SSLException

/** A distribution that the Linux page downloads from its official server, then verifies and extracts. */
data class LinuxDistro(
    val id: String,
    val name: String,
    val detailFr: String,
    val detailEn: String,
    val url: String = "",
    val sha256: String = "",
    val repo: String = "",
    val blobDigest: String = "",
    val sizeBytes: Long = 0L,
    val archiveName: String,
    val bundled: Boolean = false,
)

/** An install or import failure with a code that LinuxErrors turns into a clear message. */
class LinuxError(val code: String, val detail: String = "") : IOException(code)

object LinuxErrors {
    fun describe(fr: Boolean, t: Throwable): String {
        val e = t as? LinuxError
        val code = e?.code ?: when (t) {
            is UnknownHostException, is SSLException -> "network"
            is SocketTimeoutException -> "timeout"
            is IOException -> "network"
            else -> "unknown"
        }
        return when (code) {
            "network" -> if (fr) "Connexion impossible. Vérifiez la connexion Internet puis réessayez."
            else "Cannot connect. Check the Internet connection and try again."
            "timeout" -> if (fr) "Le serveur ne répond pas. Réessayez."
            else "The server does not answer. Try again."
            "http" -> {
                val c = e?.detail.orEmpty()
                when {
                    c == "404" -> if (fr) "Fichier introuvable sur le serveur (HTTP 404)."
                    else "File not found on the server (HTTP 404)."
                    c.isNotBlank() -> if (fr) "Le serveur a refusé la demande (HTTP $c)."
                    else "The server refused the request (HTTP $c)."
                    else -> if (fr) "Erreur du serveur." else "Server error."
                }
            }
            "checksum" -> if (fr) "Le fichier téléchargé est corrompu : l'empreinte SHA-256 ne correspond pas. Réessayez."
            else "The downloaded file is corrupt: the SHA-256 checksum does not match. Try again."
            "space" -> {
                val p = e?.detail.orEmpty().split("|")
                val free = p.getOrNull(0)?.toLongOrNull()
                val need = p.getOrNull(1)?.toLongOrNull()
                if (free != null && need != null) {
                    if (fr) "Pas assez d'espace libre : ${formatBytes(need)} requis, ${formatBytes(free)} libres. Libérez de l'espace puis réessayez."
                    else "Not enough free space: ${formatBytes(need)} needed, ${formatBytes(free)} free. Free some space and try again."
                } else if (fr) "Pas assez d'espace libre sur le téléphone." else "Not enough free space on the phone."
            }
            "archive" -> if (fr) "Archive rootfs illisible ou format non reconnu (tar, tar.gz ou tar.xz attendu)."
            else "Rootfs archive cannot be read or its format is not supported (tar, tar.gz or tar.xz expected)."
            "engine" -> if (fr) "Le moteur proot est absent de cette installation. Réinstallez Multi-Android."
            else "The proot engine is missing from this installation. Install Multi-Android again."
            "no_rootfs" -> if (fr) "Aucun rootfs Linux n'est installé. Installez une distribution d'abord."
            else "No Linux rootfs is installed. Install a distribution first."
            "pty" -> if (fr) "Le terminal n'a pas pu démarrer."
            else "The terminal could not start."
            else -> e?.detail?.takeIf { it.isNotBlank() }
                ?: t.message?.takeIf { it.isNotBlank() }
                ?: (if (fr) "Erreur inattendue." else "Unexpected error.")
        }
    }
}

object LinuxDistros {
    val all: List<LinuxDistro> = listOf(
        LinuxDistro(
            "alpine", "Alpine Linux 3.25.1",
            "Mini rootfs officiel, très léger (4 Mo). Idéal pour commencer.",
            "Official mini rootfs, very light (4 MB). A good first choice.",
            url = "https://dl-cdn.alpinelinux.org/alpine/latest-stable/releases/aarch64/alpine-minirootfs-3.25.1-aarch64.tar.gz",
            sha256 = "ec3045bc27d4fdb0a6f4405f7f8a71058477832225c03f853f062e949d442964",
            sizeBytes = 4_048_131L,
            archiveName = "alpine-minirootfs-3.25.1-aarch64.tar.gz",
        ),
        LinuxDistro(
            "debian", "Debian 12 Bookworm",
            "Rootfs conteneur arm64 officiel (48 Mo), paquets stables et apt.",
            "Official arm64 container rootfs (48 MB), stable packages and apt.",
            repo = "library/debian",
            blobDigest = "sha256:100f19ce285856fb5d4ea208918929481fc18e73f4b87af515524504594d85d7",
            sizeBytes = 48_431_337L,
            archiveName = "debian-12-rootfs.tar.gz",
        ),
        LinuxDistro(
            "ubuntu", "Ubuntu Base 24.04.5",
            "Base Ubuntu arm64 officielle, sans bureau.",
            "Official Ubuntu arm64 base, without a desktop.",
            url = "https://cdimage.ubuntu.com/ubuntu-base/releases/24.04/release/ubuntu-base-24.04.5-base-arm64.tar.gz",
            sha256 = "a91d5a93010193712d346d761372b7c9db6dfcf093893161c64ca107f05914f2",
            sizeBytes = 29_936_675L,
            archiveName = "ubuntu-base-24.04.5-base-arm64.tar.gz",
        ),
        LinuxDistro(
            "arch", "Arch Linux ARM (aarch64)",
            "Rootfs générique ARMv8 (830 Mo), pacman. Version glissante publiée sans empreinte fixe.",
            "Generic ARMv8 rootfs (830 MB), pacman. Rolling release published without a fixed checksum.",
            url = "https://va.us.mirror.archlinuxarm.org/os/ArchLinuxARM-aarch64-latest.tar.gz",
            sizeBytes = 829_367_415L,
            archiveName = "ArchLinuxARM-aarch64-latest.tar.gz",
        ),
        LinuxDistro(
            "kali", "Kali Linux 2026.4",
            "Image conteneur arm64 officielle kalilinux/kali-rolling (outils à installer avec apt).",
            "Official arm64 container image kalilinux/kali-rolling (tools installed with apt).",
            repo = "kalilinux/kali-rolling",
            blobDigest = "sha256:213a7faaa1ccf76de4ccd10dc89961d02549a94e833b1415be552184e46b0eaf",
            sizeBytes = 53_481_132L,
            archiveName = "kali-rootfs.tar.gz",
        ),
        LinuxDistro(
            "bundled", "Alpine Linux (dans l'APK)",
            "Rootfs Alpine 3.25.1 embarqué dans l'APK, extrait sans téléchargement.",
            "Alpine 3.25.1 rootfs bundled in the APK, extracted without download.",
            archiveName = "alpine.tar.gz",
            bundled = true,
        ),
    )

    fun of(id: String): LinuxDistro = all.firstOrNull { it.id == id } ?: all.first()

    /** Free space needed to download the archive and extract it, with a margin for the rootfs. */
    fun requiredSpace(d: LinuxDistro): Long {
        if (d.bundled) return 0L
        if (d.sizeBytes <= 0L) return 300L * 1024 * 1024
        val margin = (d.sizeBytes * 3 / 2).coerceAtLeast(64L * 1024 * 1024)
        return d.sizeBytes + margin
    }

    private fun open(url: String, headers: Map<String, String> = emptyMap()): HttpURLConnection {
        var current = URL(url)
        var redirects = 0
        while (true) {
            val conn = try {
                current.openConnection() as HttpURLConnection
            } catch (e: IOException) {
                throw LinuxError("network", e.message ?: "")
            }
            conn.connectTimeout = 20_000
            conn.readTimeout = 30_000
            conn.instanceFollowRedirects = false
            conn.setRequestProperty("User-Agent", "Multi-Android/0.6.0")
            for ((k, v) in headers) conn.setRequestProperty(k, v)
            val code = try {
                conn.responseCode
            } catch (e: SocketTimeoutException) {
                conn.disconnect()
                throw LinuxError("timeout")
            } catch (e: IOException) {
                conn.disconnect()
                throw LinuxError("network", e.message ?: "")
            }
            if (code in 300..399 && redirects < 6) {
                val loc = conn.getHeaderField("Location")
                conn.disconnect()
                if (loc.isNullOrBlank()) throw LinuxError("http", code.toString())
                current = URL(current, loc)
                redirects++
                continue
            }
            if (code !in 200..299) {
                conn.disconnect()
                throw LinuxError("http", if (code == 404) "404" else code.toString())
            }
            return conn
        }
    }

    private fun dockerToken(repo: String): String {
        val conn = open("https://auth.docker.io/token?service=registry.docker.io&scope=repository:$repo:pull")
        try {
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            return Regex("\"token\"\\s*:\\s*\"([^\"]+)\"").find(body)?.groupValues?.get(1)
                ?: throw LinuxError("http", "401")
        } finally {
            conn.disconnect()
        }
    }

    /** Downloads, verifies the SHA-256, extracts the rootfs into the Linux module and deletes the archive. */
    suspend fun downloadAndInstall(
        c: Context,
        distro: LinuxDistro,
        onProgress: (done: Long, total: Long, phase: String) -> Unit,
    ): Unit = withContext(Dispatchers.IO) {
        val dir = LinuxEngine.dir(c)
        val dlDir = File(dir, "downloads").apply { mkdirs() }
        val part = File(dlDir, distro.archiveName + ".part")
        val archive = File(dlDir, distro.archiveName)
        runCatching { part.delete() }
        runCatching { archive.delete() }
        val need = requiredSpace(distro)
        val free = dir.usableSpace
        if (need > 0 && free in 1 until need) throw LinuxError("space", "$free|$need")
        val want = if (distro.sha256.isNotEmpty()) distro.sha256 else distro.blobDigest.removePrefix("sha256:")
        val ctx = coroutineContext
        try {
            onProgress(0, distro.sizeBytes, "download")
            val headers = if (distro.repo.isNotEmpty()) {
                mapOf("Authorization" to "Bearer " + dockerToken(distro.repo))
            } else emptyMap()
            val url = if (distro.repo.isNotEmpty()) {
                "https://registry-1.docker.io/v2/${distro.repo}/blobs/${distro.blobDigest}"
            } else distro.url
            val conn = open(url, headers)
            val md = if (want.isNotEmpty()) MessageDigest.getInstance("SHA-256") else null
            try {
                val headTotal = runCatching { conn.contentLengthLong }.getOrDefault(-1L)
                val total = if (headTotal > 0) headTotal else distro.sizeBytes
                conn.inputStream.use { input ->
                    part.outputStream().use { out ->
                        val buf = ByteArray(256 * 1024)
                        var done = 0L
                        var last = 0L
                        while (true) {
                            ctx.ensureActive()
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            md?.update(buf, 0, n)
                            done += n
                            val now = System.currentTimeMillis()
                            if (now - last > 200) {
                                last = now
                                onProgress(done, total, "download")
                            }
                        }
                        onProgress(done, total, "download")
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: SocketTimeoutException) {
                throw LinuxError("timeout")
            } catch (e: IOException) {
                throw if (e is LinuxError) e else LinuxError("network", e.message ?: "")
            } finally {
                runCatching { conn.disconnect() }
            }
            if (md != null) {
                onProgress(part.length(), part.length(), "verify")
                ctx.ensureActive()
                val sha = md.digest().joinToString("") { "%02x".format(it) }
                if (!sha.equals(want, ignoreCase = true)) throw LinuxError("checksum")
            }
            if (!part.renameTo(archive)) {
                val copied = runCatching {
                    part.copyTo(archive, overwrite = true)
                    part.delete()
                }
                if (copied.isFailure) throw LinuxError("archive", copied.exceptionOrNull()?.message ?: "")
            }
            val archiveLen = archive.length().coerceAtLeast(1L)
            onProgress(0L, archiveLen, "extract")
            LinuxEngine.extractArchive(c, archive, { done, total -> onProgress(done, total, "extract") }) { !ctx.isActive }
            runCatching { archive.delete() }
            LinuxEngine.markInstalled(c, distro.id)
            onProgress(1, 1, "done")
        } catch (t: Throwable) {
            runCatching { part.delete() }
            runCatching { archive.delete() }
            throw when (t) {
                is CancellationException -> t
                is LinuxError -> t
                is UnknownHostException, is SSLException -> LinuxError("network", t.message ?: "")
                is SocketTimeoutException -> LinuxError("timeout")
                is IOException -> LinuxError("network", t.message ?: "")
                else -> t
            }
        }
    }

    private fun querySize(c: Context, uri: Uri): Long = runCatching {
        c.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cur ->
            if (cur.moveToFirst() && !cur.isNull(0)) cur.getLong(0) else 0L
        } ?: 0L
    }.getOrDefault(0L)

    /** Copies a rootfs archive picked from the phone into the Linux module, then extracts it. */
    suspend fun importArchive(
        c: Context,
        uri: Uri,
        name: String,
        onProgress: (done: Long, total: Long, phase: String) -> Unit,
    ): Unit = withContext(Dispatchers.IO) {
        val lower = name.lowercase()
        val known = lower.endsWith(".tar.gz") || lower.endsWith(".tgz") || lower.endsWith(".tar.xz") ||
            lower.endsWith(".txz") || lower.endsWith(".tar")
        if (!known) throw LinuxError("archive", name)
        val dlDir = File(LinuxEngine.dir(c), "downloads").apply { mkdirs() }
        val safe = name.substringAfterLast('/').substringAfterLast('\\').replace("..", "_").ifBlank { "rootfs.tar.gz" }
        val archive = File(dlDir, safe)
        runCatching { archive.delete() }
        val size = querySize(c, uri)
        val need = if (size > 0) size * 3 else 300L * 1024 * 1024
        val free = dlDir.usableSpace
        if (free in 1 until need) throw LinuxError("space", "$free|$need")
        val ctx = coroutineContext
        try {
            onProgress(0L, size, "copy")
            val input = c.contentResolver.openInputStream(uri) ?: throw LinuxError("archive", safe)
            var done = 0L
            var last = 0L
            input.use { src ->
                archive.outputStream().use { out ->
                    val buf = ByteArray(256 * 1024)
                    while (true) {
                        ctx.ensureActive()
                        val r = src.read(buf)
                        if (r < 0) break
                        out.write(buf, 0, r)
                        done += r
                        val now = System.currentTimeMillis()
                        if (now - last > 200) {
                            last = now
                            onProgress(done, if (size > 0) size else done, "copy")
                        }
                    }
                }
            }
            onProgress(done, if (size > 0) size else done, "copy")
            val archiveLen = archive.length().coerceAtLeast(1L)
            onProgress(0L, archiveLen, "extract")
            LinuxEngine.extractArchive(c, archive, { d, t -> onProgress(d, t, "extract") }) { !ctx.isActive }
            LinuxEngine.markInstalled(c, "imported")
            onProgress(1, 1, "done")
        } catch (t: Throwable) {
            throw when (t) {
                is CancellationException -> t
                is LinuxError -> t
                is IOException -> LinuxError("archive", t.message ?: "")
                else -> t
            }
        } finally {
            runCatching { archive.delete() }
        }
    }
}
