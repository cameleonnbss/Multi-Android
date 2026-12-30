package com.cameleonnbss.multiandroid.hub

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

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
            "Image cloud générique arm64, paquets stables et apt.",
            "Generic arm64 cloud image, stable packages and apt.",
            url = "https://cloud.debian.org/images/cloud/bookworm/20261217-2695/debian-12-genericcloud-arm64.tar.xz",
            sha256 = "5e402cea332d40ffc409d5cfc56bdb59648bb3094bf97d89532a2bcbcb4c72fc",
            sizeBytes = 207_099_128L,
            archiveName = "debian-12-genericcloud-arm64.tar.xz",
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
            "Rootfs générique ARMv8 (830 Mo), pacman.",
            "Generic ARMv8 rootfs (830 MB), pacman.",
            url = "http://va.us.mirror.archlinuxarm.org/os/ArchLinuxARM-aarch64-latest.tar.gz",
            sha256 = "42a4eeaa038994ffd31fa173256ef2f0ef511358eeb41b9ea1f8626391b9b319",
            sizeBytes = 829_367_415L,
            archiveName = "ArchLinuxARM-aarch64-latest.tar.gz",
        ),
        LinuxDistro(
            "kali", "Kali Linux 2026.4",
            "Image conteneur arm64 officielle kalilinux/kali-rolling (outils à installer avec apt).",
            "Official arm64 container image kalilinux/kali-rolling (tools installed with apt).",
            repo = "kalilinux/kali-rolling",
            blobDigest = "sha256:fe494a51cd7e7355154b4dfdcfbed000a9804aac47b088aeef273cfc0670b10c",
            sizeBytes = 53_379_479L,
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

    private fun open(url: String, headers: Map<String, String> = emptyMap()): HttpURLConnection {
        var current = URL(url)
        var redirects = 0
        while (true) {
            val conn = current.openConnection() as HttpURLConnection
            conn.connectTimeout = 20_000
            conn.readTimeout = 30_000
            conn.instanceFollowRedirects = false
            conn.setRequestProperty("User-Agent", "Multi-Android/0.5.0")
            for ((k, v) in headers) conn.setRequestProperty(k, v)
            val code = conn.responseCode
            if (code in 300..399 && redirects < 6) {
                val loc = conn.getHeaderField("Location")
                conn.disconnect()
                if (loc.isNullOrBlank()) throw IOException("HTTP $code sans redirection / without redirect")
                current = URL(current, loc)
                redirects++
                continue
            }
            if (code !in 200..299) {
                conn.disconnect()
                throw IOException("HTTP $code")
            }
            return conn
        }
    }

    private fun dockerToken(repo: String): String {
        val conn = open("https://auth.docker.io/token?service=registry.docker.io&scope=repository:$repo:pull")
        val body = conn.inputStream.bufferedReader().use { it.readText() }
        conn.disconnect()
        return Regex("\\"token\\"\\\\s*:\\\\s*\\"([^\\"]+)\\"").find(body)?.groupValues?.get(1)
            ?: throw IllegalStateException("Jeton Docker absent / Docker token missing")
    }

    /** Downloads, verifies the SHA-256, extracts the rootfs into the Linux module and deletes the archive. */
    suspend fun downloadAndInstall(
        c: Context,
        distro: LinuxDistro,
        onProgress: (done: Long, total: Long, phase: String) -> Unit,
    ): Unit = withContext(Dispatchers.IO) {
        val dlDir = File(LinuxEngine.dir(c), "downloads").apply { mkdirs() }
        val part = File(dlDir, distro.archiveName + ".part")
        val archive = File(dlDir, distro.archiveName)
        part.delete()
        archive.delete()
        val md = MessageDigest.getInstance("SHA-256")
        try {
            onProgress(0, distro.sizeBytes, "download")
            val headers = if (distro.repo.isNotEmpty()) {
                mapOf("Authorization" to "Bearer " + dockerToken(distro.repo))
            } else emptyMap()
            val url = if (distro.repo.isNotEmpty()) {
                "https://registry-1.docker.io/v2/${distro.repo}/blobs/${distro.blobDigest}"
            } else distro.url
            val conn = open(url, headers)
            val total = if (distro.sizeBytes > 0) distro.sizeBytes else conn.contentLengthLong.coerceAtLeast(0L)
            conn.inputStream.use { input ->
                part.outputStream().use { out ->
                    val buf = ByteArray(256 * 1024)
                    var done = 0L
                    var last = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        md.update(buf, 0, n)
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
            conn.disconnect()
            val sha = md.digest().joinToString("") { "%02x".format(it) }
            val want = if (distro.sha256.isNotEmpty()) distro.sha256 else distro.blobDigest.removePrefix("sha256:")
            onProgress(part.length(), part.length(), "verify")
            if (!sha.equals(want, ignoreCase = true)) {
                throw IllegalStateException("SHA-256 incorrect : $sha")
            }
            if (!part.renameTo(archive)) {
                part.copyTo(archive, overwrite = true)
                part.delete()
            }
            onProgress(archive.length(), archive.length(), "extract")
            LinuxEngine.extractArchive(c, archive)
            archive.delete()
            onProgress(1, 1, "done")
        } catch (e: Throwable) {
            runCatching { part.delete() }
            throw e
        }
    }
}
