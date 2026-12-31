package com.cameleonnbss.multiandroid.hub

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cameleonnbss.multiandroid.Main
import com.cameleonnbss.multiandroid.Store
import com.cameleonnbss.multiandroid.emulator.DownloadCenter
import com.cameleonnbss.multiandroid.emulator.DownloadService
import com.cameleonnbss.multiandroid.emulator.DownloadTask
import com.cameleonnbss.multiandroid.emulator.FirmwareItem
import com.cameleonnbss.multiandroid.emulator.TaskStatus
import com.cameleonnbss.multiandroid.emulator.formatBytes
import com.cameleonnbss.multiandroid.emulator.progressPercent
import com.cameleonnbss.multiandroid.shared.Device
import com.cameleonnbss.multiandroid.shared.FileSource
import com.cameleonnbss.multiandroid.shared.Firmware
import com.cameleonnbss.multiandroid.shared.Offer
import com.cameleonnbss.multiandroid.shared.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.FileInputStream
import java.util.Locale

/** True when the engine archive shipped inside the APK (assets/msh.bin) can be opened. */
fun harmonyEngineReady(c: Context): Boolean = runCatching { c.assets.open("msh.bin").use { true } }.getOrDefault(false)

/** The official HUAWEI firmware packages the built-in HarmonyOS engine can install. */
object HarmonyOffers {
    fun item(o: Offer): FirmwareItem = FirmwareItem(
        id = "harmony-" + o.id,
        title = "HarmonyOS ${o.name} · ${o.version}",
        sourceId = "harmonyos_huawei",
        sourceName = "HUAWEI official",
        fileName = fileName(o),
        url = o.url,
        size = o.size,
        version = o.version,
        android = null,
        date = null,
        sha256 = null,
        notes = o.model.replace(';', ' '),
        portalOnly = false,
        pageUrl = "https://consumer.huawei.com/en/support/",
    )

    fun fileName(o: Offer): String =
        "HarmonyOS-" + o.name.replace(Regex("[^A-Za-z0-9]+"), "-").trim('-') + "-" +
            o.version.substringBefore(' ').replace(Regex("[^A-Za-z0-9.]+"), "-") + ".zip"

    /** Chip, GPU, kernel, Android and storage verdict for one package. */
    fun verdict(p: Phone, o: Offer, freeBytes: Long = (p.freeGb * 1_000_000_000.0).toLong()): Verdict {
        val base = Compat.harmony(p)
        if (base.support == Support.UNSUPPORTED) return base
        val need = Firmware.room(o.kind).first
        if (freeBytes < need) {
            val have = java.lang.String.format(Locale.US, "%.1f", freeBytes / 1_000_000_000.0)
            val want = java.lang.String.format(Locale.US, "%.1f", need / 1_000_000_000.0)
            val kindFr = if (o.kind == "pc") "bureau" else "téléphone"
            val kindEn = if (o.kind == "pc") "desktop" else "phone"
            return Verdict(
                Support.UNSUPPORTED,
                "Incompatible",
                "Espace libre insuffisant : $have Go libres, $want Go requis pour le conteneur $kindFr ${o.name}.",
                "Not enough free space: $have GB free, $want GB required for the $kindEn container ${o.name}.",
                base.needsFr,
                base.needsEn,
            )
        }
        return base
    }
}

/** Starts the engine with a firmware (official URL or saved file) and shows its progress page. */
object HarmonyLaunch {
    const val EXTRA_URL = "install_url"
    const val EXTRA_URI = "install_uri"
    const val EXTRA_NAME = "install_name"
    const val EXTRA_KIND = "install_kind"
    private const val EXTRA_KEY = "install_key"

    fun installOffer(c: Context, offer: Offer, phone: Phone, freeBytes: Long): Boolean {
        if (HarmonyOffers.verdict(phone, offer, freeBytes).support == Support.UNSUPPORTED) return false
        return start(c, "HarmonyOS ${offer.name}", url = offer.url, kind = offer.kind)
    }

    fun installFile(c: Context, name: String, uri: String, kind: String, phone: Phone, freeBytes: Long): Boolean {
        if (Compat.harmony(phone).support == Support.UNSUPPORTED) return false
        if (freeBytes < Firmware.room(kind).first) return false
        return start(c, name, uri = uri, kind = kind)
    }

    private fun start(c: Context, name: String, url: String? = null, uri: String? = null, kind: String): Boolean {
        val i = Intent(c, com.cameleonnbss.multiandroid.Home::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(EXTRA_KEY, "harmony-" + System.nanoTime())
            .putExtra(EXTRA_NAME, name)
            .putExtra(EXTRA_KIND, kind)
        if (url != null) i.putExtra(EXTRA_URL, url) else if (uri != null) i.putExtra(EXTRA_URI, uri) else return false
        return try {
            c.startActivity(i)
            true
        } catch (_: Throwable) {
            false
        }
    }
}

@Composable
private fun HarmonyBadge(text: String, tone: Color? = null) {
    val c = tone ?: when (text) {
        "Compatible" -> Brand.Ok
        "Peut fonctionner" -> Brand.May
        "Incompatible" -> Brand.No
        else -> Brand.Accent
    }
    Surface(color = c.copy(alpha = 0.16f), shape = RoundedCornerShape(6.dp)) {
        Text(text, color = c, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp))
    }
}

/** Official HarmonyOS firmware list with in-app downloads, progress and installation. */
@Composable
fun HarmonyOfferPanel(
    fr: Boolean,
    phone: Phone,
    onToast: (String) -> Unit,
    showTitle: Boolean = true,
) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    val tasks by DownloadCenter.tasks.collectAsState()
    var free by remember { mutableStateOf(c.filesDir.usableSpace) }
    val engineReady = remember { harmonyEngineReady(c) }
    val baseVerdict = remember(phone) { Compat.harmony(phone) }
    val baseBlocked = baseVerdict.support == Support.UNSUPPORTED
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
    val notif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        val action = pending
        pending = null
        action?.invoke()
    }

    fun whenAllowed(action: () -> Unit) {
        if (Build.VERSION.SDK_INT >= 33 && c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            pending = action
            notif.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else action()
    }

    LaunchedEffect(tasks) { free = c.filesDir.usableSpace }
    LaunchedEffect(Unit) {
        while (true) {
            delay(2000)
            free = c.filesDir.usableSpace
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val display = EngineStore.displayName(c, uri) ?: "HarmonyOS-firmware.zip"
            scope.launch {
                val res = runCatching {
                    val saved = withContext(Dispatchers.IO) { EngineStore.importUri(c, "harmony", uri, display) }
                    val pack = withContext(Dispatchers.IO) {
                        FileInputStream(saved).use { input -> Firmware.look(FileSource(input.channel)) }
                    }
                    val kind = pack.offer?.kind ?: if (saved.name.lowercase(Locale.ROOT).contains("matebook")) "pc" else "phone"
                    if (baseBlocked) throw IllegalStateException(if (fr) baseVerdict.lineFr else baseVerdict.lineEn)
                    if (!engineReady) throw IllegalStateException(if (fr) "Le moteur Multi-Android est incomplet : assets/msh.bin est absent." else "The Multi-Android engine is incomplete: assets/msh.bin is missing.")
                    val need = Firmware.room(kind).first
                    val now = c.filesDir.usableSpace
                    if (now < need) throw IllegalStateException(if (fr) "Espace libre insuffisant : ${formatBytes(need)} requis." else "Not enough free space: ${formatBytes(need)} required.")
                    val name = display.substringBeforeLast('.').ifBlank { "HarmonyOS" }
                    if (!HarmonyLaunch.installFile(c, name, Uri.fromFile(saved).toString(), kind, phone, now)) {
                        throw IllegalStateException(if (fr) "Impossible d'ouvrir le moteur HarmonyOS." else "Cannot open the HarmonyOS engine.")
                    }
                }
                res.onFailure { onToast((if (fr) "Import impossible : " else "Import failed: ") + (it.message ?: it.javaClass.simpleName)) }
            }
        }
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (showTitle) {
            Text(if (fr) "Firmwares HarmonyOS officiels" else "Official HarmonyOS firmwares", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Brand.Text)
            Text(
                if (fr) "Depuis les serveurs HUAWEI officiels. L'installation crée un conteneur HarmonyOS dans Multi-Android. Les archives vont dans Téléchargements/Multi-Android."
                else "From official HUAWEI servers. Installation creates a HarmonyOS container inside Multi-Android. Archives go to Downloads/Multi-Android.",
                color = Brand.Muted, fontSize = 12.sp,
            )
        }
        if (!engineReady) {
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF2A1215))) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(if (fr) "Moteur HarmonyOS incomplet" else "HarmonyOS engine incomplete", fontWeight = FontWeight.SemiBold, color = Brand.No)
                    Text(if (fr) "assets/msh.bin est absent de cette installation de Multi-Android." else "assets/msh.bin is missing from this Multi-Android installation.", color = Brand.Muted, fontSize = 12.sp)
                }
            }
        }
        for (o in Firmware.offers) {
            val item = HarmonyOffers.item(o)
            val task = tasks.firstOrNull { it.id == item.id }
            HarmonyOfferCard(
                offer = o,
                phone = phone,
                fr = fr,
                freeBytes = free,
                engineReady = engineReady,
                task = task,
                onInstallNow = {
                    whenAllowed {
                        val need = Firmware.room(o.kind).first
                        val now = c.filesDir.usableSpace
                        if (Compat.harmony(phone).support == Support.UNSUPPORTED) {
                            onToast(if (fr) "Téléchargement bloqué : firmware Incompatible." else "Download blocked: Incompatible firmware.")
                        } else if (now < need) {
                            onToast(if (fr) "Espace libre insuffisant : ${formatBytes(need)} requis." else "Not enough free space: ${formatBytes(need)} required.")
                        } else if (!HarmonyLaunch.installOffer(c, o, phone, now)) {
                            onToast(if (fr) "Installation bloquée : firmware Incompatible." else "Installation blocked: Incompatible firmware.")
                        } else {
                            onToast(if (fr) "Installation de HarmonyOS démarrée. La progression s'affiche dans le moteur." else "HarmonyOS installation started. Progress is shown in the engine.")
                        }
                    }
                },
                onDownload = {
                    whenAllowed {
                        val need = Firmware.room(o.kind).first + o.size
                        val now = c.filesDir.usableSpace
                        if (Compat.harmony(phone).support == Support.UNSUPPORTED) {
                            onToast(if (fr) "Téléchargement bloqué : firmware Incompatible." else "Download blocked: Incompatible firmware.")
                        } else if (now < need) {
                            onToast(if (fr) "Espace libre insuffisant pour l'archive : ${formatBytes(need)} requis." else "Not enough free space for the archive: ${formatBytes(need)} required.")
                        } else {
                            DownloadService.start(c, item)
                            onToast(if (fr) "Téléchargement démarré." else "Download started.")
                        }
                    }
                },
                onPause = { DownloadService.send(c, DownloadService.ACTION_PAUSE, item.id) },
                onResume = { DownloadService.send(c, DownloadService.ACTION_RESUME, item.id) },
                onCancel = { DownloadService.send(c, DownloadService.ACTION_CANCEL, item.id) },
                onInstallSaved = {
                    val uri = task?.savedUri
                    if (uri == null) {
                        onToast(if (fr) "Fichier introuvable." else "File not found.")
                    } else whenAllowed {
                        val need = Firmware.room(o.kind).first
                        val now = c.filesDir.usableSpace
                        if (now < need) {
                            onToast(if (fr) "Espace libre insuffisant : ${formatBytes(need)} requis." else "Not enough free space: ${formatBytes(need)} required.")
                        } else if (!HarmonyLaunch.installFile(c, "HarmonyOS ${o.name}", uri, o.kind, phone, now)) {
                            onToast(if (fr) "Installation bloquée : firmware Incompatible." else "Installation blocked: Incompatible firmware.")
                        } else {
                            onToast(if (fr) "Installation de HarmonyOS démarrée. La progression s'affiche dans le moteur." else "HarmonyOS installation started. Progress is shown in the engine.")
                        }
                    }
                },
            )
        }
        OutlinedButton(
            onClick = { picker.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) },
            enabled = !baseBlocked && engineReady,
        ) { Text(if (fr) "Importer un firmware local" else "Import a local firmware") }
        Text((if (fr) "Espace libre : " else "Free space: ") + formatBytes(free), color = Brand.Muted, fontSize = 11.sp)
    }
}

@Composable
private fun HarmonyOfferCard(
    offer: Offer,
    phone: Phone,
    fr: Boolean,
    freeBytes: Long,
    engineReady: Boolean,
    task: DownloadTask?,
    onInstallNow: () -> Unit,
    onDownload: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
    onInstallSaved: () -> Unit,
) {
    val verdict = HarmonyOffers.verdict(phone, offer, freeBytes)
    val impossible = verdict.support == Support.UNSUPPORTED
    val need = Firmware.room(offer.kind).first
    val canKeepArchive = freeBytes >= need + offer.size
    Card(colors = CardDefaults.cardColors(containerColor = Brand.Card)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("HarmonyOS ${offer.name}", fontWeight = FontWeight.SemiBold, color = Brand.Text, modifier = Modifier.weight(1f), fontSize = 14.sp)
                HarmonyBadge(if (impossible) "Incompatible" else verdict.label)
            }
            Text(HarmonyOffers.fileName(offer), color = Brand.Muted, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                HarmonyBadge(formatBytes(offer.size), Brand.Accent)
                HarmonyBadge("v" + offer.version, Brand.AccentSoft)
                HarmonyBadge(
                    if (offer.kind == "pc") (if (fr) "bureau" else "desktop") else (if (fr) "téléphone" else "phone"),
                    Brand.Accent,
                )
            }
            if (impossible) {
                Text(if (fr) verdict.lineFr else verdict.lineEn, color = Brand.No, fontSize = 12.sp)
                Text(if (fr) "Téléchargement bloqué : Incompatible." else "Download blocked: Incompatible.", color = Brand.No, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                return@Column
            }
            if (!engineReady) {
                Text(if (fr) "Le moteur Multi-Android est incomplet : assets/msh.bin est absent." else "The Multi-Android engine is incomplete: assets/msh.bin is missing.", color = Brand.No, fontSize = 12.sp)
                return@Column
            }
            val reason = if (fr) verdict.lineFr else verdict.lineEn
            if (reason.isNotBlank() && verdict.support != Support.WORKS) Text(reason, color = Brand.Muted, fontSize = 11.sp)

            if (task != null && (task.status == TaskStatus.RUNNING || task.status == TaskStatus.QUEUED || task.status == TaskStatus.VERIFYING || task.status == TaskStatus.SAVING)) {
                val fraction = if (task.totalBytes > 0) (task.downloadedBytes.toFloat() / task.totalBytes).coerceIn(0f, 1f) else 0f
                if (task.totalBytes > 0) LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
                else LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                val pct = if (task.totalBytes > 0) progressPercent(task.downloadedBytes, task.totalBytes) else 0
                Text(
                    if (fr) "Téléchargement… $pct % · ${formatBytes(task.downloadedBytes)} / ${formatBytes(task.totalBytes)}"
                    else "Downloading… $pct % · ${formatBytes(task.downloadedBytes)} / ${formatBytes(task.totalBytes)}",
                    color = Brand.Muted, fontSize = 11.sp,
                )
            } else if (task != null && task.status == TaskStatus.PAUSED) {
                Text(
                    if (fr) "En pause · ${formatBytes(task.downloadedBytes)}" else "Paused · ${formatBytes(task.downloadedBytes)}",
                    color = Brand.May, fontSize = 11.sp,
                )
            } else if (task != null && task.status == TaskStatus.FAILED) {
                Text((if (fr) "Échec : " else "Failed: ") + (task.error ?: "?"), color = Brand.No, fontSize = 11.sp)
            } else if (task != null && task.status == TaskStatus.DONE) {
                Text(
                    (if (fr) "Archive enregistrée : " else "Archive saved: ") + (task.savedLabel ?: formatBytes(task.totalBytes)),
                    color = Brand.Ok, fontSize = 11.sp,
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                when {
                    task == null || task.status == TaskStatus.FAILED || task.status == TaskStatus.CANCELED -> {
                        Button(onClick = onInstallNow, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
                            Text(if (fr) "Installer maintenant" else "Install now")
                        }
                        if (canKeepArchive) {
                            OutlinedButton(onClick = onDownload, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
                                Text(if (fr) "Télécharger" else "Download")
                            }
                        }
                    }
                    task.status == TaskStatus.PAUSED -> {
                        Button(onClick = onResume, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
                            Text(if (fr) "Reprendre" else "Resume")
                        }
                        OutlinedButton(onClick = onCancel, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
                            Text(if (fr) "Annuler" else "Cancel")
                        }
                    }
                    task.status == TaskStatus.DONE -> {
                        Button(onClick = onInstallSaved, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
                            Text(if (fr) "Installer l'archive" else "Install archive")
                        }
                    }
                    else -> {
                        if (task.status == TaskStatus.RUNNING) {
                            OutlinedButton(onClick = onPause, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
                                Text(if (fr) "Pause" else "Pause")
                            }
                        }
                        OutlinedButton(onClick = onCancel, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
                            Text(if (fr) "Annuler" else "Cancel")
                        }
                    }
                }
            }
            if ((task == null || task.status == TaskStatus.FAILED || task.status == TaskStatus.CANCELED) && !canKeepArchive) {
                Text(
                    if (fr) "Espace libre insuffisant pour conserver l'archive (${formatBytes(need + offer.size)} requis). L'installation directe reste possible."
                    else "Not enough free space to keep the archive (${formatBytes(need + offer.size)} required). Direct installation is still possible.",
                    color = Brand.Muted, fontSize = 11.sp,
                )
            }
        }
    }
}

/** Full HarmonyOS module page: engine state, containers, launch and official firmware installation. */
@Composable
fun HarmonyModuleScreen(
    fr: Boolean,
    accent: Color,
    onBack: () -> Unit,
    onToast: (String) -> Unit,
) {
    val c = LocalContext.current
    val phone = remember { Phone.of(c) }
    val verdict = remember(phone) { Compat.harmony(phone) }
    val blocked = verdict.support == Support.UNSUPPORTED
    val engineReady = remember { harmonyEngineReady(c) }
    val module = remember { Engines.of("harmony") }
    val scope = rememberCoroutineScope()
    var tick by remember { mutableStateOf(0) }
    val devices by produceState(initialValue = emptyList<Device>(), tick) {
        value = withContext(Dispatchers.IO) { Store.all(c) }
    }
    val running by produceState(initialValue = emptyMap<String, Int>(), tick) {
        value = withContext(Dispatchers.IO) { Store.running() }
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay(2000)
            tick++
        }
    }

    fun openHome(route: String? = null) {
        val i = Intent(c, com.cameleonnbss.multiandroid.Home::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (route != null) i.putExtra("route", route)
        runCatching { c.startActivity(i) }.onFailure { onToast(if (fr) "Impossible d'ouvrir le moteur." else "Cannot open the engine.") }
    }

    fun show(id: String) {
        runCatching { c.startActivity(Intent(c, Main::class.java).putExtra("device", id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { onToast(if (fr) "Impossible d'afficher le conteneur." else "Cannot show the container.") }
    }

    fun stop(id: String) {
        runCatching {
            c.startActivity(
                Intent(c, Main::class.java).putExtra("device", id).putExtra("stop", true)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION),
            )
        }
    }

    fun start(id: String) {
        if (blocked) {
            onToast(if (fr) "Incompatible avec ce téléphone." else "Incompatible with this phone.")
            return
        }
        scope.launch {
            val others = withContext(Dispatchers.IO) { Store.running().keys.filter { it != id } }
            for (o in others) {
                stop(o)
                withTimeoutOrNull(20000) {
                    while (withContext(Dispatchers.IO) { Store.running().containsKey(o) }) delay(300)
                }
                delay(500)
            }
            withContext(Dispatchers.IO) { Store.app(c, Settings.LAST, id) }
            show(id)
        }
    }

    LazyColumn(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).windowInsetsPadding(WindowInsets.navigationBars).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onBack, contentPadding = PaddingValues(0.dp)) {
                    Text("← " + (if (fr) "Retour" else "Back"), fontSize = 15.sp)
                }
            }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Brand.Card)) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(color = accent.copy(alpha = 0.18f), shape = RoundedCornerShape(12.dp)) {
                            Text("H", color = accent, fontWeight = FontWeight.Bold, fontSize = 22.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            Text(module.name(fr), fontWeight = FontWeight.Bold, fontSize = 19.sp, color = Brand.Text)
                            Text(module.origin, color = Brand.Muted, fontSize = 11.sp)
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        HarmonyBadge(verdict.label)
                        HarmonyBadge(if (engineReady) "assets/msh.bin" else (if (fr) "msh.bin absent" else "msh.bin missing"), if (engineReady) Brand.Ok else Brand.No)
                    }
                    Text(module.state(fr), color = Brand.Muted, fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Button(onClick = { openHome() }, enabled = !blocked) {
                            Text(if (fr) "Ouvrir le moteur" else "Open engine")
                        }
                        OutlinedButton(onClick = { openHome("new") }, enabled = !blocked && engineReady) {
                            Text(if (fr) "Nouveau conteneur" else "New container")
                        }
                    }
                }
            }
        }
        if (blocked) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF2A1215))) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(if (fr) "Incompatible avec ce téléphone" else "Incompatible with this phone", fontWeight = FontWeight.SemiBold, color = Brand.No)
                        Text(if (fr) verdict.lineFr else verdict.lineEn, color = Brand.Muted, fontSize = 12.sp)
                        Text(
                            if (fr) "Les téléchargements et le lancement sont désactivés." else "Downloads and launching are disabled.",
                            color = Brand.Muted, fontSize = 12.sp,
                        )
                    }
                }
            }
        }
        item {
            Text(if (fr) "Conteneurs HarmonyOS" else "HarmonyOS containers", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Brand.Text)
            if (devices.isEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(if (fr) "Aucun conteneur. Installez un firmware officiel ci-dessous." else "No container. Install an official firmware below.", color = Brand.Muted, fontSize = 13.sp)
            }
        }
        items(devices, key = { it.id }) { d ->
            val isRunning = running.containsKey(d.id)
            val installed = remember(d.id) { Store.installed(c, d.id) }
            val version by produceState("", d.id, tick) { value = withContext(Dispatchers.IO) { Store.version(c, d) } }
            Card(colors = CardDefaults.cardColors(containerColor = Brand.Card)) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(d.name, fontWeight = FontWeight.SemiBold, color = Brand.Text, modifier = Modifier.weight(1f), fontSize = 14.sp)
                        HarmonyBadge(
                            if (isRunning) (if (fr) "En marche" else "Running")
                            else if (installed) (if (fr) "Arrêté" else "Stopped")
                            else (if (fr) "Incomplet" else "Incomplete"),
                            if (isRunning) Brand.Ok else if (installed) Brand.Muted else Brand.No,
                        )
                    }
                    Text("HarmonyOS $version", color = Brand.Muted, fontSize = 11.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (isRunning) {
                            Button(onClick = { show(d.id) }, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
                                Text(if (fr) "Afficher" else "Show")
                            }
                            OutlinedButton(onClick = { stop(d.id) }, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
                                Text(if (fr) "Éteindre" else "Switch off")
                            }
                        } else {
                            Button(
                                onClick = {
                                    if (!installed) onToast(if (fr) "Ce conteneur est incomplet." else "This container is incomplete.")
                                    else start(d.id)
                                },
                                enabled = !blocked && installed,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            ) { Text(if (fr) "Démarrer" else "Start") }
                        }
                        OutlinedButton(onClick = { openHome("device/${d.id}") }, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
                            Text(if (fr) "Gérer" else "Manage")
                        }
                    }
                }
            }
        }
        item {
            HarmonyOfferPanel(fr = fr, phone = phone, onToast = onToast)
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}
