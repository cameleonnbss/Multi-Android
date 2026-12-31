package com.cameleonnbss.multiandroid.hub

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import com.cameleonnbss.multiandroid.shared.Release
import com.cameleonnbss.multiandroid.shared.Version
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Checks GitHub for a newer Multi-Android, downloads its APK inside the app and hands it to Android's own installer.
 * Nothing is sent about the phone or the user. Only an APK of this package with a newer versionCode is passed on.
 */
object UpdateCenter {
    private const val ASK = "https://api.github.com/repos/cameleonnbss/Multi-Android/releases?per_page=30"
    private const val PACKAGE_MIME = "application/vnd.android.package-archive"

    enum class Fail { DOWNLOAD, NOT_NEWER, INSTALL }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var checkJob: Deferred<List<Release>>? = null
    private var downloadJob: Job? = null

    var checking by mutableStateOf(false); private set
    var checked by mutableStateOf(false); private set
    var failed by mutableStateOf(false); private set
    /** Newer releases, the newest first. */
    var newer by mutableStateOf(emptyList<Release>()); private set
    var downloading by mutableStateOf<Release?>(null); private set
    var done by mutableLongStateOf(0L); private set
    var total by mutableLongStateOf(0L); private set
    var failure by mutableStateOf<Fail?>(null); private set
    /** The downloaded APK of the newest release, once its package and versionCode are verified. */
    var ready by mutableStateOf<File?>(null); private set

    fun versionName(c: Context): String = try {
        c.packageManager.getPackageInfo(c.packageName, 0).versionName ?: ""
    } catch (e: Exception) { "" }

    @Suppress("DEPRECATION")
    fun versionCode(c: Context): Long = try {
        val p = c.packageManager.getPackageInfo(c.packageName, 0)
        if (Build.VERSION.SDK_INT >= 28) p.longVersionCode else p.versionCode.toLong()
    } catch (e: Exception) { 0L }

    fun current(c: Context): Version = Version.of(versionName(c)) ?: Version.of("0.0.0")!!

    fun folder(c: Context) = File(c.cacheDir, "updates")

    fun file(c: Context, r: Release) = File(folder(c), "Multi-Android-${r.version}.apk")

    fun hasReady(c: Context, r: Release) = ready?.isFile == true && ready?.absolutePath == file(c, r).absolutePath

    /** Asks GitHub for the releases and keeps those newer than this app. Never throws; on failure sets [failed]. */
    suspend fun check(c: Context): List<Release> {
        val running = checkJob
        if (running != null && running.isActive) return running.await()
        val ctx = c.applicationContext
        val job = scope.async { lookUp(ctx) }
        checkJob = job
        return job.await()
    }

    private suspend fun lookUp(c: Context): List<Release> {
        checking = true; failed = false
        try {
            val list = withContext(Dispatchers.IO) {
                val u = URL(ASK).openConnection() as HttpURLConnection
                try {
                    u.connectTimeout = 10000; u.readTimeout = 15000
                    u.setRequestProperty("Accept", "application/vnd.github+json")
                    u.setRequestProperty("User-Agent", "Multi-Android")
                    if (u.responseCode != 200) throw IOException("GitHub: ${u.responseCode}")
                    val text = u.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
                    Release.newer(text, current(c))
                } finally { u.disconnect() }
            }
            newer = list; checked = true
            return list
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.w("msh", "updates", e)
            failed = true; checked = true
            return emptyList()
        } finally {
            checking = false
        }
    }

    /** Downloads the APK of [r] in the app. Progress is in [done] and [total]; cancel stops it and removes the partial file. */
    fun download(c: Context, r: Release) {
        if (downloading != null) return
        val ctx = c.applicationContext
        failure = null; ready = null; done = 0L; total = if (r.size > 0) r.size else 0L
        downloading = r
        downloadJob = scope.launch {
            try {
                val f = withContext(Dispatchers.IO) {
                    fetch(ctx, r) { got, all ->
                        withContext(Dispatchers.Main.immediate) {
                            done = got
                            if (all > 0) total = all
                        }
                    }
                }
                verify(ctx, f)
                ready = f
            } catch (e: CancellationException) {
                throw e
            } catch (e: NotNewer) {
                failure = Fail.NOT_NEWER
            } catch (e: Exception) {
                android.util.Log.w("msh", "update download", e)
                failure = Fail.DOWNLOAD
            } finally {
                downloading = null; done = 0L; total = 0L; downloadJob = null
            }
        }
    }

    fun cancel() {
        downloadJob?.cancel()
        downloadJob = null
        downloading = null; done = 0L; total = 0L
    }

    fun failInstall() { failure = Fail.INSTALL }

    /** The installer has taken over: the file stays only until the next download cleans it. */
    fun consume() { ready = null; failure = null }

    fun dismissFailure() { failure = null }

    private class NotNewer : IOException("not a newer Multi-Android")

    private suspend fun fetch(c: Context, r: Release, onProgress: suspend (Long, Long) -> Unit): File {
        if (r.apk.isEmpty()) throw IOException("no APK for ${r.version}")
        val dir = folder(c)
        if (!dir.isDirectory && !dir.mkdirs()) throw IOException("$dir")
        val target = File(dir, "Multi-Android-${r.version}.apk")
        for (f in dir.listFiles().orEmpty()) if (f.absolutePath != target.absolutePath) f.delete()
        val part = File(dir, target.name + ".part")
        part.delete()
        try {
            var url = URL(r.apk)
            var conn: HttpURLConnection? = null
            var response = 0
            for (hop in 0..5) {
                val u = url.openConnection() as? HttpURLConnection ?: throw IOException("not HTTP")
                u.connectTimeout = 15000; u.readTimeout = 30000
                u.instanceFollowRedirects = false
                u.setRequestProperty("User-Agent", "Multi-Android")
                u.setRequestProperty("Accept", "application/octet-stream")
                val code = u.responseCode
                if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                    val to = u.getHeaderField("Location") ?: throw IOException("redirect without a location")
                    u.disconnect()
                    url = URL(url, to)
                    continue
                }
                conn = u; response = code
                break
            }
            val u = conn ?: throw IOException("too many redirects")
            try {
                if (response != 200) throw IOException("HTTP $response")
                val len = u.contentLengthLong.takeIf { it > 0 } ?: r.size
                var got = 0L; var last = 0L
                u.inputStream.use { i ->
                    part.outputStream().use { o ->
                        val b = ByteArray(1 shl 16)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val n = i.read(b)
                            if (n < 0) break
                            o.write(b, 0, n); got += n
                            val now = System.currentTimeMillis()
                            if (now - last >= 150 || (len > 0 && got >= len)) {
                                last = now
                                onProgress(got, len)
                            }
                        }
                        o.flush()
                    }
                }
                if (len > 0 && got != len) throw IOException("short file: $got of $len")
                onProgress(got, if (len > 0) len else got)
            } finally { u.disconnect() }
            if (!part.renameTo(target)) {
                target.delete()
                if (!part.renameTo(target)) throw IOException("cannot move ${target.name}")
            }
            return target
        } catch (e: Throwable) {
            part.delete()
            throw e
        }
    }

    /** Only a real newer build of this app is handed to the installer. */
    @Suppress("DEPRECATION")
    private fun verify(c: Context, f: File) {
        val info = if (Build.VERSION.SDK_INT >= 33) c.packageManager.getPackageArchiveInfo(f.path, PackageManager.PackageInfoFlags.of(0))
        else c.packageManager.getPackageArchiveInfo(f.path, 0)
        if (info == null || info.packageName != c.packageName) {
            f.delete(); throw NotNewer()
        }
        val code = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()
        if (code <= versionCode(c)) {
            f.delete(); throw NotNewer()
        }
    }

    /** Whether Android lets Multi-Android install apps ("install unknown apps"). */
    fun canInstall(c: Context): Boolean = c.packageManager.canRequestPackageInstalls()

    /** Android's page for "install unknown apps" of this app. */
    fun unknownSourcesIntent(c: Context): Intent =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + c.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Opens the system installer on the downloaded APK. */
    fun install(c: Context, f: File): Boolean = try {
        val uri = FileProvider.getUriForFile(c, c.packageName + ".files", f)
        val i = Intent(Intent.ACTION_VIEW).setDataAndType(uri, PACKAGE_MIME)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        c.startActivity(i)
        true
    } catch (e: Exception) {
        android.util.Log.w("msh", "update install", e)
        false
    }
}
