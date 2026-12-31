package com.cameleonnbss.multiandroid.hub

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import com.cameleonnbss.multiandroid.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** State of the current Linux download, verify or extraction step. */
data class LinuxJob(
    val stamp: Long,
    val distroId: String,
    val distroName: String,
    val phase: String,
    val done: Long = 0L,
    val total: Long = 0L,
    val error: String? = null,
) {
    val active: Boolean get() = phase == "download" || phase == "verify" || phase == "extract"
}

object LinuxJobs {
    private val _state = MutableStateFlow<LinuxJob?>(null)
    val state: StateFlow<LinuxJob?> = _state
    fun set(job: LinuxJob?) { _state.value = job }
    fun update(block: (LinuxJob) -> LinuxJob) {
        val cur = _state.value ?: return
        _state.value = block(cur)
    }
    fun clearFinished() {
        if (_state.value?.active != true) _state.value = null
    }
}

/**
 * Downloads, verifies and extracts a Linux distribution while the user can leave the page or the app.
 * A foreground notification shows the progress; without the notification permission it still runs.
 */
class LinuxService : Service() {
    companion object {
        const val ACTION_START = "com.cameleonnbss.multiandroid.hub.linux.START"
        const val ACTION_CANCEL = "com.cameleonnbss.multiandroid.hub.linux.CANCEL"
        const val EXTRA_ID = "distro"
        private const val CHANNEL = "linux_downloads"
        private const val NOTIF = 3001
        private const val NOTIF_DONE = 3002

        fun start(c: Context, d: LinuxDistro) {
            val i = Intent(c, LinuxService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_ID, d.id)
            }
            try {
                c.startForegroundService(i)
            } catch (_: Throwable) {
                runCatching { c.startService(i) }
            }
        }

        fun cancel(c: Context) {
            val i = Intent(c, LinuxService::class.java).apply { action = ACTION_CANCEL }
            runCatching { c.startService(i) }
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null

    private fun fr(): Boolean = java.util.Locale.getDefault().language == "fr"

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            val ch = NotificationChannel(
                CHANNEL,
                if (fr()) "Téléchargements Linux" else "Linux downloads",
                NotificationManager.IMPORTANCE_LOW,
            )
            ch.description = if (fr()) "Installation des distributions Linux" else "Linux distribution installation"
            nm.createNotificationChannel(ch)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CANCEL -> {
                job?.cancel()
                LinuxJobs.update { if (it.active) it.copy(phase = "canceled") else it }
                finish()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                val d = LinuxDistros.of(intent.getStringExtra(EXTRA_ID).orEmpty())
                if (job?.isActive == true) {
                    val cur = LinuxJobs.state.value ?: LinuxJob(0L, d.id, d.name, "download")
                    startForeground(NOTIF, note(cur))
                    return START_NOT_STICKY
                }
                val base = LinuxJob(System.currentTimeMillis(), d.id, d.name, "download", 0L, d.sizeBytes)
                LinuxJobs.set(base)
                startForeground(NOTIF, note(base))
                job = scope.launch {
                    var failed: Throwable? = null
                    var canceled = false
                    try {
                        LinuxDistros.downloadAndInstall(applicationContext, d) { done, total, phase ->
                            LinuxJobs.update { j ->
                                if (j.stamp != base.stamp) j else j.copy(done = done, total = total, phase = phase)
                            }
                            val cur = LinuxJobs.state.value
                            if (cur != null && cur.stamp == base.stamp) notify(note(cur))
                        }
                        LinuxJobs.update { if (it.stamp == base.stamp) it.copy(phase = "done", done = 1L, total = 1L) else it }
                    } catch (ce: CancellationException) {
                        canceled = true
                        LinuxJobs.update { if (it.stamp == base.stamp) it.copy(phase = "canceled") else it }
                    } catch (t: Throwable) {
                        failed = t
                        val msg = LinuxErrors.describe(fr(), t)
                        LinuxJobs.update { if (it.stamp == base.stamp) it.copy(phase = "error", error = msg) else it }
                    } finally {
                        notifyDone(d.name, failed != null, canceled)
                        finish()
                    }
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun finish() {
        job = null
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    private fun openApp(): PendingIntent = PendingIntent.getActivity(
        this,
        0,
        Intent(this, HubActivity::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun note(j: LinuxJob): Notification {
        val fr = fr()
        val b = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_download)
            .setContentIntent(openApp())
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setContentTitle("Linux · ${j.distroName}")
        when (j.phase) {
            "download" -> {
                val pct = if (j.total > 0) ((j.done * 100) / j.total).coerceIn(0, 100).toInt() else 0
                b.setContentText(if (fr) "Téléchargement… $pct %" else "Downloading… $pct %")
                if (j.total > 0) b.setProgress(100, pct, false) else b.setProgress(0, 0, true)
            }
            "verify" -> {
                b.setContentText(if (fr) "Vérification SHA-256…" else "Checking SHA-256…")
                b.setProgress(0, 0, true)
            }
            "extract" -> {
                val pct = if (j.total > 0) ((j.done * 100) / j.total).coerceIn(0, 100).toInt() else 0
                b.setContentText(if (fr) "Extraction du rootfs… $pct %" else "Extracting the rootfs… $pct %")
                b.setProgress(100, pct, false)
            }
            else -> {
                b.setContentText(if (fr) "Préparation…" else "Preparing…")
                b.setProgress(0, 0, true)
            }
        }
        return b.build()
    }

    private fun notify(n: Notification) {
        runCatching { getSystemService(NotificationManager::class.java).notify(NOTIF, n) }
    }

    private fun notifyDone(name: String, failed: Boolean, canceled: Boolean) {
        if (canceled) return
        val fr = fr()
        val text = if (failed) (if (fr) "Installation impossible : $name" else "Install failed: $name")
        else (if (fr) "$name est installé. Le terminal est prêt." else "$name is installed. The terminal is ready.")
        val n = Notification.Builder(this, CHANNEL)
            .setSmallIcon(if (failed) R.drawable.ic_error else R.drawable.ic_check_circle)
            .setContentIntent(openApp())
            .setAutoCancel(true)
            .setContentTitle("Linux")
            .setContentText(text)
            .build()
        runCatching { getSystemService(NotificationManager::class.java).notify(NOTIF_DONE, n) }
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }
}
