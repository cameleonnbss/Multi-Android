package com.cameleonnbss.multiandroid.emulator

import com.cameleonnbss.multiandroid.R

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.IBinder
import android.os.SystemClock
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.core.content.FileProvider
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.security.MessageDigest
import java.util.Collections
import java.util.concurrent.Executors

enum class TaskStatus { QUEUED, RUNNING, PAUSED, VERIFYING, SAVING, DONE, FAILED, CANCELED }

data class DownloadTask(
    val id: String,
    val title: String,
    val url: String,
    val fileName: String,
    val sha256: String?,
    val sourceName: String,
    val totalBytes: Long = -1L,
    val downloadedBytes: Long = 0L,
    val status: TaskStatus = TaskStatus.QUEUED,
    val error: String? = null,
    val savedUri: String? = null,
    val savedLabel: String? = null,
    val verified: Boolean = false
)

/** Shared in-memory state between the download service and the UI. */
object DownloadCenter {
    val tasks = MutableStateFlow<List<DownloadTask>>(emptyList())
    private val lock = Any()

    fun get(id: String): DownloadTask? = tasks.value.firstOrNull { it.id == id }

    fun upsert(task: DownloadTask) = synchronized(lock) {
        val list = tasks.value.toMutableList()
        val i = list.indexOfFirst { it.id == task.id }
        if (i >= 0) list[i] = task else list.add(0, task)
        tasks.value = list
    }

    fun update(id: String, block: (DownloadTask) -> DownloadTask) = synchronized(lock) {
        tasks.value = tasks.value.map { if (it.id == id) block(it) else it }
    }

    fun remove(id: String) = synchronized(lock) {
        tasks.value = tasks.value.filterNot { it.id == id }
    }
}

/** Cleans a file name for storage: no path separators, no traversal names and a bounded length. */
fun sanitizeFileName(name: String): String {
    val base = name.substringAfterLast('/').substringAfterLast('\\').trim()
    var cleaned = base.replace(Regex("[^A-Za-z0-9._()+-]"), "_").trim('.')
    if (cleaned.isEmpty()) return "firmware.bin"
    if (cleaned.length > 180) {
        val dot = cleaned.lastIndexOf('.')
        val ext = if (dot > 0 && cleaned.length - dot <= 12) cleaned.substring(dot) else ""
        cleaned = cleaned.substring(0, 180 - ext.length) + ext
    }
    return cleaned
}

class DownloadService : Service() {

    companion object {
        const val ACTION_START = "com.cameleonnbss.multiandroid.emulator.action.START"
        const val ACTION_PAUSE = "com.cameleonnbss.multiandroid.emulator.action.PAUSE"
        const val ACTION_RESUME = "com.cameleonnbss.multiandroid.emulator.action.RESUME"
        const val ACTION_CANCEL = "com.cameleonnbss.multiandroid.emulator.action.CANCEL"

        const val EXTRA_ID = "id"
        const val EXTRA_URL = "url"
        const val EXTRA_FILE = "file"
        const val EXTRA_TITLE = "title"
        const val EXTRA_SHA = "sha"
        const val EXTRA_SOURCE = "source"

        private const val CHANNEL_ID = "downloads"
        private const val NOTIFICATION_ID = 1001
        private const val PREFS = "settings"
        const val KEY_TREE_URI = "tree_uri"
        const val KEY_TREE_NAME = "tree_name"

        fun start(ctx: Context, item: FirmwareItem) {
            val i = Intent(ctx, DownloadService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_ID, item.id)
                putExtra(EXTRA_URL, item.url)
                putExtra(EXTRA_FILE, item.fileName ?: "firmware.bin")
                putExtra(EXTRA_TITLE, item.title)
                putExtra(EXTRA_SHA, item.sha256)
                putExtra(EXTRA_SOURCE, item.sourceName)
            }
            try {
                ctx.startForegroundService(i)
            } catch (_: Exception) {
                ctx.startService(i)
            }
        }

        fun send(ctx: Context, action: String, id: String) {
            val i = Intent(ctx, DownloadService::class.java).apply {
                this.action = action
                putExtra(EXTRA_ID, id)
            }
            try {
                ctx.startForegroundService(i)
            } catch (_: Exception) {
                ctx.startService(i)
            }
        }
    }

    private val executor = Executors.newSingleThreadExecutor()
    private val workerLock = Any()
    private var workerRunning = false
    private val pausedIds: MutableSet<String> = Collections.synchronizedSet(HashSet())
    private val canceledIds: MutableSet<String> = Collections.synchronizedSet(HashSet())
    private var notificationCounter = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
        restoreMeta()
    }

    private fun createChannel() {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            val ch = NotificationChannel(CHANNEL_ID, getString(R.string.notif_channel), NotificationManager.IMPORTANCE_LOW)
            ch.description = getString(R.string.notif_title)
            nm.createNotificationChannel(ch)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // the service is always started from the foreground: show the notification at once
        startForeground(NOTIFICATION_ID, buildNotification(null, 0, 0))

        val action = intent?.action
        val id = intent?.getStringExtra(EXTRA_ID)
        if (action == null || id == null) {
            ensureWorker()
            return START_NOT_STICKY
        }

        when (action) {
            ACTION_START -> {
                val url = intent.getStringExtra(EXTRA_URL) ?: return START_NOT_STICKY
                val fileName = sanitizeFileName(intent.getStringExtra(EXTRA_FILE) ?: "firmware.bin")
                val existing = DownloadCenter.get(id)
                if (existing == null || existing.status == TaskStatus.DONE || existing.status == TaskStatus.FAILED || existing.status == TaskStatus.CANCELED) {
                    pausedIds.remove(id)
                    canceledIds.remove(id)
                    // if the app was restarted and a partial file exists, resume from it
                    val partial = File(File(filesDir, "staging"), "$id.part")
                    DownloadCenter.upsert(
                        DownloadTask(
                            id = id,
                            title = intent.getStringExtra(EXTRA_TITLE) ?: fileName,
                            url = url,
                            fileName = fileName,
                            sha256 = intent.getStringExtra(EXTRA_SHA),
                            sourceName = intent.getStringExtra(EXTRA_SOURCE) ?: "",
                            downloadedBytes = if (partial.exists()) partial.length() else 0L
                        )
                    )
                    saveMeta(DownloadCenter.get(id))
                }
            }
            ACTION_PAUSE -> {
                pausedIds.add(id)
                DownloadCenter.update(id) { t ->
                    if (t.status == TaskStatus.QUEUED) t.copy(status = TaskStatus.PAUSED) else t
                }
                val t = DownloadCenter.get(id)
                if (t?.status == TaskStatus.PAUSED) saveMeta(t)
            }
            ACTION_RESUME -> {
                canceledIds.remove(id)
                pausedIds.remove(id)
                DownloadCenter.update(id) { t ->
                    if (t.status == TaskStatus.PAUSED || t.status == TaskStatus.FAILED) t.copy(status = TaskStatus.QUEUED, error = null) else t
                }
                DownloadCenter.get(id)?.let { saveMeta(it) }
            }
            ACTION_CANCEL -> {
                canceledIds.add(id)
                pausedIds.remove(id)
                val staging = File(File(filesDir, "staging"), "$id.part")
                try {
                    if (staging.exists()) staging.delete()
                } catch (_: Exception) {
                }
                deleteMeta(id)
                val t = DownloadCenter.get(id)
                if (t != null && (t.status == TaskStatus.RUNNING || t.status == TaskStatus.VERIFYING || t.status == TaskStatus.SAVING)) {
                    DownloadCenter.update(id) { it.copy(status = TaskStatus.CANCELED, downloadedBytes = 0L) }
                } else {
                    DownloadCenter.remove(id)
                }
            }
        }
        ensureWorker()
        return START_NOT_STICKY
    }

    // ---------- worker ----------

    private fun ensureWorker() {
        synchronized(workerLock) {
            if (workerRunning) return
            workerRunning = true
        }
        executor.execute {
            try {
                while (true) {
                    val next = DownloadCenter.tasks.value.reversed().firstOrNull { it.status == TaskStatus.QUEUED } ?: break
                    canceledIds.remove(next.id)
                    pausedIds.remove(next.id)
                    process(next)
                }
            } finally {
                synchronized(workerLock) { workerRunning = false }
                val more = DownloadCenter.tasks.value.any { it.status == TaskStatus.QUEUED }
                if (more) {
                    ensureWorker()
                } else {
                    try {
                        stopForeground(STOP_FOREGROUND_REMOVE)
                    } catch (_: Exception) {
                    }
                    stopSelf()
                }
            }
        }
    }

    private fun process(task: DownloadTask) {
        val stagingDir = File(filesDir, "staging").apply { mkdirs() }
        val part = File(stagingDir, "${task.id}.part")
        var conn: HttpURLConnection? = null
        try {
            var existing = if (part.exists()) part.length() else 0L
            var total = task.totalBytes
            // free-space check when the size is already known
            if (total > 0) {
                val need = (total - existing).coerceAtLeast(0)
                if (part.usableSpace in 1 until need) {
                    throw RuntimeException(getString(R.string.emu_not_enough_space))
                }
            }
            var req = Http.open(task.url, mapOf("Accept" to "*/*", "Range" to "bytes=$existing-"))
            conn = req
            var code = req.responseCode
            if (code == 416) {
                req.disconnect()
                if (total > 0 && existing >= total) {
                    handlePauseOrCancel(task, part)
                    if (!isStopped(task.id)) finish(task, part)
                    return
                }
                if (part.exists()) part.delete()
                existing = 0L
                req = Http.open(task.url, mapOf("Accept" to "*/*"))
                conn = req
                code = req.responseCode
            }
            if (code == 200) {
                if (existing > 0) {
                    part.delete()
                    existing = 0L
                }
            } else if (code != 206) {
                throw RuntimeException("HTTP $code")
            }
            val len = req.contentLengthLong
            if (len > 0) total = existing + len
            var downloaded = existing
            DownloadCenter.update(task.id) { it.copy(status = TaskStatus.RUNNING, totalBytes = total, downloadedBytes = downloaded, error = null) }
            updateNotificationSafely(task.title, downloaded, total)
            var lastUi = 0L
            var lastMeta = SystemClock.elapsedRealtime()
            req.inputStream.use { input ->
                java.io.RandomAccessFile(part, "rw").use { raf ->
                    raf.seek(existing)
                    val buf = ByteArray(128 * 1024)
                    while (true) {
                        if (isStopped(task.id)) {
                            handlePauseOrCancel(task, part)
                            return
                        }
                        val n = input.read(buf)
                        if (n < 0) break
                        raf.write(buf, 0, n)
                        downloaded += n
                        val now = SystemClock.elapsedRealtime()
                        if (now - lastUi >= 300) {
                            lastUi = now
                            DownloadCenter.update(task.id) { it.copy(downloadedBytes = downloaded, totalBytes = total) }
                            updateNotificationSafely(task.title, downloaded, total)
                        }
                        if (now - lastMeta >= 2000) {
                            lastMeta = now
                            DownloadCenter.get(task.id)?.let { saveMeta(it) }
                        }
                    }
                }
            }
            req.disconnect()
            conn = null
            DownloadCenter.update(task.id) { it.copy(downloadedBytes = downloaded, totalBytes = if (total > 0) total else downloaded) }
            if (isStopped(task.id)) {
                handlePauseOrCancel(task, part)
                return
            }
            finish(task, part)
        } catch (e: Exception) {
            try {
                conn?.disconnect()
            } catch (_: Exception) {
            }
            if (isStopped(task.id)) {
                handlePauseOrCancel(task, part)
                return
            }
            DownloadCenter.update(task.id) { it.copy(status = TaskStatus.FAILED, error = e.message ?: e.javaClass.simpleName) }
            DownloadCenter.get(task.id)?.let { saveMeta(it) }
            notifyFinished(task.title, failed = true)
        }
    }

    private fun isStopped(id: String): Boolean = pausedIds.contains(id) || canceledIds.contains(id)

    private fun handlePauseOrCancel(task: DownloadTask, part: File) {
        if (canceledIds.contains(task.id)) {
            try {
                if (part.exists()) part.delete()
            } catch (_: Exception) {
            }
            deleteMeta(task.id)
            return
        }
        if (pausedIds.contains(task.id)) {
            val size = if (part.exists()) part.length() else 0L
            DownloadCenter.update(task.id) { it.copy(status = TaskStatus.PAUSED, downloadedBytes = size) }
            DownloadCenter.get(task.id)?.let { saveMeta(it) }
        }
    }

    private fun finish(task: DownloadTask, part: File) {
        val size = if (part.exists()) part.length() else 0L
        DownloadCenter.update(task.id) { it.copy(status = TaskStatus.VERIFYING, downloadedBytes = size, totalBytes = if (it.totalBytes > 0) it.totalBytes else size) }
        updateNotificationSafely(task.title, size, size)

        var verified = false
        if (!task.sha256.isNullOrBlank()) {
            val actual = sha256(part)
            if (!actual.equals(task.sha256.trim(), ignoreCase = true)) {
                try {
                    part.delete()
                } catch (_: Exception) {
                }
                deleteMeta(task.id)
                DownloadCenter.update(task.id) { it.copy(status = TaskStatus.FAILED, error = getString(R.string.sha_bad)) }
                notifyFinished(task.title, failed = true)
                return
            }
            verified = true
        }

        DownloadCenter.update(task.id) { it.copy(status = TaskStatus.SAVING, verified = verified) }
        try {
            val saved = saveToDestination(task, part)
            try {
                if (part.exists()) part.delete()
            } catch (_: Exception) {
            }
            deleteMeta(task.id)
            DownloadCenter.update(task.id) {
                it.copy(status = TaskStatus.DONE, savedUri = saved.first, savedLabel = saved.second, error = null, verified = verified)
            }
            notifyFinished(task.title, failed = false)
        } catch (e: Exception) {
            val msg = e.message ?: e.javaClass.simpleName
            DownloadCenter.update(task.id) { it.copy(status = TaskStatus.FAILED, error = msg) }
            DownloadCenter.get(task.id)?.let { saveMeta(it) }
            notifyFinished(task.title, failed = true)
        }
    }

    private fun saveToDestination(task: DownloadTask, part: File): Pair<String, String> {
        val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
        val tree = prefs.getString(KEY_TREE_URI, null)
        if (!tree.isNullOrBlank()) {
            val treeUri = Uri.parse(tree)
            val parent = DocumentsContract.buildDocumentUriUsingTree(treeUri, DocumentsContract.getTreeDocumentId(treeUri))
            val docUri = DocumentsContract.createDocument(contentResolver, parent, "application/octet-stream", task.fileName)
                ?: throw RuntimeException("cannot create file in the chosen folder")
            contentResolver.openOutputStream(docUri)?.use { out ->
                part.inputStream().use { input -> input.copyTo(out, 256 * 1024) }
            } ?: throw RuntimeException("cannot open the chosen folder")
            val label = prefs.getString(KEY_TREE_NAME, null) ?: Uri.decode(treeUri.lastPathSegment ?: "folder")
            return docUri.toString() to "$label/${task.fileName}"
        }
        if (Build.VERSION.SDK_INT >= 30 && Environment.isExternalStorageManager()) {
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Multi-Android").apply { mkdirs() }
            val target = File(dir, task.fileName)
            part.inputStream().use { input -> target.outputStream().use { out -> input.copyTo(out, 256 * 1024) } }
            val uri = FileProvider.getUriForFile(this, "$packageName.files", target)
            return uri.toString() to target.absolutePath
        }
        if (Build.VERSION.SDK_INT >= 29) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, task.fileName)
                put(MediaStore.Downloads.MIME_TYPE, "application/octet-stream")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Multi-Android")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw RuntimeException("MediaStore insert failed")
            try {
                contentResolver.openOutputStream(uri)?.use { out ->
                    part.inputStream().use { input -> input.copyTo(out, 256 * 1024) }
                } ?: throw RuntimeException("cannot open the MediaStore file")
                val done = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
                contentResolver.update(uri, done, null, null)
                return uri.toString() to "Downloads/Multi-Android/${task.fileName}"
            } catch (e: Exception) {
                try {
                    contentResolver.delete(uri, null, null)
                } catch (_: Exception) {
                }
                throw e
            }
        } else {
            @Suppress("DEPRECATION")
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Multi-Android").apply { mkdirs() }
            val target = File(dir, task.fileName)
            part.inputStream().use { input -> target.outputStream().use { out -> input.copyTo(out, 256 * 1024) } }
            return Uri.fromFile(target).toString() to target.absolutePath
        }
    }

    private fun sha256(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(256 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    // ---------- meta files (resume after app restart) ----------

    private fun metaFile(id: String) = File(File(filesDir, "tasks").apply { mkdirs() }, "$id.json")

    private fun saveMeta(task: DownloadTask?) {
        if (task == null) return
        if (DownloadCenter.get(task.id) == null) return
        try {
            val o = JSONObject()
            o.put("id", task.id)
            o.put("title", task.title)
            o.put("url", task.url)
            o.put("fileName", task.fileName)
            o.put("sha256", task.sha256 ?: "")
            o.put("sourceName", task.sourceName)
            o.put("totalBytes", task.totalBytes)
            o.put("downloadedBytes", task.downloadedBytes)
            o.put("status", task.status.name)
            metaFile(task.id).writeText(o.toString())
        } catch (_: Exception) {
        }
    }

    private fun deleteMeta(id: String) {
        try {
            metaFile(id).delete()
        } catch (_: Exception) {
        }
    }

    private fun restoreMeta() {
        val dir = File(filesDir, "tasks")
        val files = dir.listFiles() ?: return
        for (f in files) {
            try {
                val o = JSONObject(f.readText())
                val id = o.optString("id")
                if (id.isBlank() || DownloadCenter.get(id) != null) continue
                val status = try {
                    TaskStatus.valueOf(o.optString("status"))
                } catch (_: Exception) {
                    TaskStatus.PAUSED
                }
                val staging = File(File(filesDir, "staging"), "$id.part")
                val hasPart = staging.exists() && staging.length() > 0
                if (status == TaskStatus.DONE || status == TaskStatus.CANCELED || (!hasPart && (status == TaskStatus.RUNNING || status == TaskStatus.QUEUED))) {
                    f.delete()
                    continue
                }
                DownloadCenter.upsert(
                    DownloadTask(
                        id = id,
                        title = o.optString("title"),
                        url = o.optString("url"),
                        fileName = o.optString("fileName"),
                        sha256 = o.optString("sha256").ifBlank { null },
                        sourceName = o.optString("sourceName"),
                        totalBytes = o.optLong("totalBytes", -1L),
                        downloadedBytes = if (hasPart) staging.length() else 0L,
                        status = TaskStatus.PAUSED,
                        error = if (status == TaskStatus.FAILED) "interrupted" else null
                    )
                )
            } catch (_: Exception) {
                try {
                    f.delete()
                } catch (_: Exception) {
                }
            }
        }
    }

    // ---------- notifications ----------

    private fun buildNotification(title: String?, downloaded: Long, total: Long): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, FirmwareActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val b = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentIntent(open)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setContentTitle(getString(R.string.notif_title))
        if (title != null) {
            val pct = if (total > 0) ((downloaded * 100) / total).coerceIn(0, 100).toString() else "…"
            b.setContentText(getString(R.string.notif_text, title, pct))
            if (total > 0) b.setProgress(100, ((downloaded * 100) / total).toInt().coerceIn(0, 100), false)
            else b.setProgress(0, 0, true)
        } else {
            b.setContentText(getString(R.string.home_subtitle))
        }
        return b.build()
    }

    private fun updateNotificationSafely(title: String, downloaded: Long, total: Long) {
        try {
            getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification(title, downloaded, total))
        } catch (_: Exception) {
        }
    }

    private fun notifyFinished(title: String, failed: Boolean) {
        try {
            notificationCounter++
            val open = PendingIntent.getActivity(
                this, 0, Intent(this, FirmwareActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val n = Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentIntent(open)
                .setAutoCancel(true)
                .setContentTitle(if (failed) getString(R.string.status_failed) else getString(R.string.notif_done, title))
                .setContentText(title)
                .build()
            getSystemService(NotificationManager::class.java).notify(2000 + notificationCounter, n)
        } catch (_: Exception) {
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        executor.shutdown()
    }
}
