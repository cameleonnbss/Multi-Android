package com.cameleonnbss.multiandroid.hub

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cameleonnbss.multiandroid.emulator.Catalogue
import com.cameleonnbss.multiandroid.emulator.DownloadCenter
import com.cameleonnbss.multiandroid.emulator.DownloadService
import com.cameleonnbss.multiandroid.emulator.DownloadTask
import com.cameleonnbss.multiandroid.emulator.FirmwareItem
import com.cameleonnbss.multiandroid.emulator.TaskStatus
import com.cameleonnbss.multiandroid.emulator.formatBytes
import com.cameleonnbss.multiandroid.emulator.progressPercent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun AemuPageScreen(
    fr: Boolean,
    lang: String,
    phone: Phone,
    catalogue: Catalogue,
    onBack: () -> Unit,
    onOpenCatalogue: () -> Unit,
    onToast: (String) -> Unit,
) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    val tasks by DownloadCenter.tasks.collectAsState()
    val imports by AemuImports.states.collectAsState()
    val images = remember(catalogue, lang) { AemuImages.official(catalogue, lang) }

    var profiles by remember { mutableStateOf(AemuStore.sync(c)) }
    var used by remember { mutableStateOf(AemuStore.usedBytes(c)) }
    var free by remember { mutableStateOf(AemuStore.freeBytes(c)) }
    var tick by remember { mutableStateOf(0) }
    var showCreate by remember { mutableStateOf(false) }
    var imageForId by remember { mutableStateOf<String?>(null) }
    var deleteForId by remember { mutableStateOf<String?>(null) }
    var localImportForId by remember { mutableStateOf<String?>(null) }
    var stoppingId by remember { mutableStateOf<String?>(null) }
    var pendingNotif by remember { mutableStateOf<(() -> Unit)?>(null) }

    fun refresh() {
        profiles = AemuStore.sync(c)
        used = AemuStore.usedBytes(c)
        free = AemuStore.freeBytes(c)
    }

    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { _ ->
        val action = pendingNotif
        pendingNotif = null
        action?.invoke()
    }

    fun withNotifications(action: () -> Unit) {
        if (Build.VERSION.SDK_INT >= 33 &&
            c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            pendingNotif = action
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            action()
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val pid = localImportForId
        localImportForId = null
        if (uri != null && pid != null) {
            val p = AemuStore.find(c, pid)
            if (p != null) {
                val type = AemuDeviceTypes.of(p.typeId)
                val v = AemuCompat.device(type, phone)
                if (v.support == Support.UNSUPPORTED) {
                    onToast(if (fr) v.lineFr else v.lineEn)
                } else {
                    val name = EngineStore.displayName(c, uri) ?: "firmware.bin"
                    AemuImports.startLocal(c, p, uri, name)
                    onToast(if (fr) "Image importée dans l'appareil…" else "Importing the image into the device…")
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        var n = 0
        while (true) {
            val list = withContext(Dispatchers.IO) { AemuStore.sync(c) }
            profiles = list
            if (n % 5 == 0) {
                used = withContext(Dispatchers.IO) { AemuStore.usedBytes(c) }
                free = withContext(Dispatchers.IO) { AemuStore.freeBytes(c) }
            }
            tick++
            n++
            delay(1000)
        }
    }

    // A finished download is imported into AEmulator automatically.
    LaunchedEffect(tasks, profiles, imports) {
        for (p in profiles) {
            if (p.imageId.isNotBlank() || p.downloadId.isBlank()) continue
            val task = tasks.firstOrNull { it.id == p.downloadId } ?: continue
            if (task.status != TaskStatus.DONE || task.savedUri.isNullOrBlank()) continue
            val st = imports[p.id]
            if (st?.active == true) continue
            if (st == null || st.sourceKey != task.id) {
                AemuImports.startSaved(c, p, task)
            }
        }
    }

    fun startDownload(p: AemuProfile, item: FirmwareItem) {
        val type = AemuDeviceTypes.of(p.typeId)
        val verdict = AemuCompat.image(item, type, phone)
        if (verdict.support == Support.UNSUPPORTED) {
            onToast(if (fr) verdict.lineFr else verdict.lineEn)
            return
        }
        if (AemuStore.hasImage(c, p)) {
            onToast(if (fr) "Cet appareil a déjà une image système." else "This device already has a system image.")
            return
        }
        withNotifications {
            val downloadId = "aemu-" + p.id + "-" + System.currentTimeMillis().toString(36)
            val fi = FirmwareItem(
                id = downloadId,
                title = item.title,
                sourceId = item.sourceId,
                sourceName = item.sourceName,
                fileName = item.fileName ?: "image.zip",
                url = item.url,
                size = item.size,
                version = item.version,
                android = item.android,
                date = item.date,
                sha256 = item.sha256,
                notes = item.notes,
                portalOnly = false,
                pageUrl = item.pageUrl,
            )
            AemuImports.clearState(p.id)
            DownloadService.start(c, fi)
            AemuStore.update(c, p.id) {
                it.copy(downloadId = downloadId, imageTitle = item.title, imageFileName = item.fileName ?: "")
            }
            refresh()
            onToast(if (fr) "Téléchargement de l'image démarré." else "Image download started.")
        }
    }

    fun cancelDownload(p: AemuProfile) {
        if (p.downloadId.isNotBlank()) {
            runCatching { DownloadService.send(c, DownloadService.ACTION_CANCEL, p.downloadId) }
            clearAemuTask(p.downloadId)
        }
        AemuStore.update(c, p.id) { it.copy(downloadId = "") }
        refresh()
        onToast(if (fr) "Téléchargement annulé." else "Download canceled.")
    }

    fun startProfile(p: AemuProfile) {
        val type = AemuDeviceTypes.of(p.typeId)
        val verdict = AemuCompat.device(type, phone)
        if (verdict.support == Support.UNSUPPORTED) {
            onToast(if (fr) verdict.lineFr else verdict.lineEn)
            return
        }
        if (!AemuStore.hasImage(c, p)) {
            onToast(if (fr) "Ajoutez d'abord une image système." else "Add a system image first.")
            return
        }
        val running = AemuRuntime.runningImage(c)
        if (running != null && running != p.imageId) {
            onToast(if (fr) "Un autre appareil tourne déjà. Arrêtez-le d'abord." else "Another device is already running. Stop it first.")
            return
        }
        withNotifications {
            AemuRuntime.start(c, p.imageId)
            tick++
            onToast(if (fr) "Démarrage de ${p.name}…" else "Starting ${p.name}…")
        }
    }

    fun stopProfile(p: AemuProfile) {
        if (stoppingId != null) return
        stoppingId = p.id
        scope.launch {
            val ok = AemuRuntime.stop(c)
            stoppingId = null
            tick++
            if (ok) onToast(if (fr) "Appareil arrêté." else "Device stopped.")
            else onToast(if (fr) "Impossible d'arrêter l'appareil." else "Cannot stop the device.")
        }
    }

    fun deleteProfile(p: AemuProfile) {
        if (p.downloadId.isNotBlank()) {
            runCatching { DownloadService.send(c, DownloadService.ACTION_CANCEL, p.downloadId) }
            clearAemuTask(p.downloadId)
        }
        AemuImports.cancel(p.id)
        AemuImports.clearState(p.id)
        scope.launch {
            withContext(Dispatchers.IO) { AemuStore.delete(c, p) }
            refresh()
            tick++
            onToast(if (fr) "Appareil supprimé." else "Device deleted.")
        }
    }

    val pageVerdict = remember(phone) { Compat.aemulator(phone) }
    val globalRunning = remember(tick) { AemuRuntime.runningImage(c) }
    val lowSpace = free < 3L * 1024L * 1024L * 1024L

    LazyColumn(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).windowInsetsPadding(WindowInsets.navigationBars).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            TextButton(onClick = onBack, contentPadding = PaddingValues(0.dp)) {
                Text("← " + (if (fr) "Accueil" else "Home"), fontSize = 15.sp)
            }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Brand.Card)) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(color = Brand.Accent.copy(alpha = 0.18f), shape = RoundedCornerShape(12.dp)) {
                            Text("A", color = Brand.Accent, fontWeight = FontWeight.Bold, fontSize = 24.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            Text("Android · AEmulator", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Brand.Text)
                            Text("uxazu/AEmulator · GPL-3.0", color = Brand.Muted, fontSize = 11.sp)
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AemuBadge(pageVerdict.label, aemuTone(pageVerdict.support))
                        Text(
                            if (fr) pageVerdict.lineFr else pageVerdict.lineEn,
                            color = Brand.Muted, fontSize = 12.sp, modifier = Modifier.weight(1f),
                        )
                    }
                    Text(
                        if (fr) "Le moteur AEmulator est dans l'APK. Créez un appareil Android, téléchargez une image système officielle ou importez un firmware, puis démarrez, arrêtez ou supprimez l'appareil. Tout reste dans Multi-Android."
                        else "The AEmulator engine is inside the APK. Create an Android device, download an official system image or import a firmware, then start, stop or delete the device. Everything stays inside Multi-Android.",
                        color = Brand.Muted, fontSize = 12.sp,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(onClick = onOpenCatalogue, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
                            Text(if (fr) "Catalogue Android" else "Android catalogue")
                        }
                    }
                    if (pageVerdict.support == Support.UNSUPPORTED) {
                        Text(
                            if (fr) "Incompatible avec ce téléphone : téléchargement bloqué."
                            else "Incompatible with this phone: download blocked.",
                            color = Brand.No, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Brand.Card)) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(if (fr) "Espace disque" else "Disk space", fontWeight = FontWeight.SemiBold, color = Brand.Text)
                    Text(
                        (if (fr) "Utilisé par AEmulator : " else "Used by AEmulator: ") + formatBytes(used) + " · " +
                            (if (fr) "libre dans l'application : " else "free in the app: ") + formatBytes(free),
                        color = Brand.Muted, fontSize = 12.sp,
                    )
                    val total = (used + free).coerceAtLeast(1L)
                    LinearProgressIndicator(
                        progress = { (used.toFloat() / total.toFloat()).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (lowSpace) {
                        Text(
                            if (fr) "Espace libre faible : libérez de l'espace ou supprimez un appareil."
                            else "Low free space: free some space or delete a device.",
                            color = Brand.No, fontSize = 12.sp,
                        )
                    }
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (fr) "Appareils Android" else "Android devices", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Brand.Text, modifier = Modifier.weight(1f))
                Button(onClick = { showCreate = true }, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)) {
                    Text(if (fr) "Créer" else "Create")
                }
            }
        }
        if (profiles.isEmpty()) {
            item {
                Text(
                    if (fr) "Aucun appareil. Créez-en un pour démarrer une image Android dans l'application."
                    else "No device. Create one to start an Android image inside the app.",
                    color = Brand.Muted, fontSize = 13.sp,
                )
            }
        }
        items(profiles, key = { it.id }) { p ->
            val type = AemuDeviceTypes.of(p.typeId)
            val imgOk = AemuStore.hasImage(c, p)
            val task = if (p.downloadId.isNotBlank()) tasks.firstOrNull { it.id == p.downloadId } else null
            val imp = imports[p.id]
            val runningThis = imgOk && globalRunning == p.imageId
            val phase = if (runningThis) AemuRuntime.phase(c, p.imageId) else AemuRuntime.Phase.STOPPED
            AemuProfileCard(
                fr = fr, phone = phone, profile = p, type = type,
                hasImage = imgOk, task = task, imp = imp, phase = phase,
                runningThis = runningThis, otherRunning = globalRunning != null && !runningThis,
                stopping = stoppingId == p.id,
                onStart = { startProfile(p) },
                onStop = { stopProfile(p) },
                onChooseImage = { imageForId = p.id },
                onImportLocal = {
                    localImportForId = p.id
                    picker.launch(arrayOf("*/*"))
                },
                onCancelDownload = { cancelDownload(p) },
                onResumeDownload = { if (task != null) { runCatching { DownloadService.send(c, DownloadService.ACTION_RESUME, task.id) }; tick++ } },
                onCancelImport = {
                    AemuImports.cancel(p.id)
                    onToast(if (fr) "Importation annulée." else "Import canceled.")
                },
                onRetryImport = { if (task != null) AemuImports.startSaved(c, p, task) },
                onDelete = { deleteForId = p.id },
            )
        }
        item { Spacer(Modifier.height(24.dp)) }
    }

    if (showCreate) {
        AemuCreateDialog(
            fr = fr, phone = phone,
            onDismiss = { showCreate = false },
            onCreate = { name, typeId ->
                val p = AemuProfile(id = AemuStore.newId(), name = name, typeId = typeId)
                AemuStore.add(c, p)
                refresh()
                showCreate = false
                imageForId = p.id
            },
        )
    }

    val imageProfile = imageForId?.let { id -> profiles.firstOrNull { it.id == id } }
    if (imageProfile != null) {
        AemuImageDialog(
            fr = fr, lang = lang, phone = phone, profile = imageProfile,
            type = AemuDeviceTypes.of(imageProfile.typeId), images = images,
            onDismiss = { imageForId = null },
            onDownload = { item ->
                imageForId = null
                startDownload(imageProfile, item)
            },
            onImport = {
                localImportForId = imageProfile.id
                imageForId = null
                picker.launch(arrayOf("*/*"))
            },
        )
    }

    val delProfile = deleteForId?.let { id -> profiles.firstOrNull { it.id == id } }
    if (delProfile != null) {
        AlertDialog(
            onDismissRequest = { deleteForId = null },
            title = { Text(if (fr) "Supprimer « ${delProfile.name} » ?" else "Delete “${delProfile.name}”?") },
            text = {
                Text(
                    if (fr) "L'image système et les données de cet appareil sont supprimées de l'application."
                    else "The system image and this device's data are deleted from the app.",
                )
            },
            confirmButton = {
                Button(onClick = {
                    deleteForId = null
                    deleteProfile(delProfile)
                }) { Text(if (fr) "Supprimer" else "Delete") }
            },
            dismissButton = { TextButton(onClick = { deleteForId = null }) { Text(if (fr) "Annuler" else "Cancel") } },
        )
    }
}

@Composable
private fun AemuProfileCard(
    fr: Boolean,
    phone: Phone,
    profile: AemuProfile,
    type: AemuDeviceType,
    hasImage: Boolean,
    task: DownloadTask?,
    imp: AemuImportState?,
    phase: AemuRuntime.Phase,
    runningThis: Boolean,
    otherRunning: Boolean,
    stopping: Boolean,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onChooseImage: () -> Unit,
    onImportLocal: () -> Unit,
    onCancelDownload: () -> Unit,
    onResumeDownload: () -> Unit,
    onCancelImport: () -> Unit,
    onRetryImport: () -> Unit,
    onDelete: () -> Unit,
) {
    val verdict = AemuCompat.device(type, phone)
    val blocked = verdict.support == Support.UNSUPPORTED
    val importing = imp?.active == true
    val downloadActive = task != null && (task.status == TaskStatus.QUEUED || task.status == TaskStatus.RUNNING ||
        task.status == TaskStatus.PAUSED || task.status == TaskStatus.VERIFYING || task.status == TaskStatus.SAVING)
    val downloadDone = task != null && task.status == TaskStatus.DONE
    val downloadFailed = task != null && task.status == TaskStatus.FAILED
    val downloadPaused = task?.status == TaskStatus.PAUSED
    val errorShown = !imp?.error.isNullOrBlank()
    val cancelledShown = imp?.cancelled == true
    val showChooser = !hasImage && !blocked && !importing && !downloadActive && !downloadDone && !downloadFailed && !errorShown && !cancelledShown

    val stateLabel = when {
        blocked -> "Incompatible"
        stopping -> if (fr) "Arrêt…" else "Stopping…"
        runningThis -> if (phase == AemuRuntime.Phase.RUNNING) (if (fr) "En cours d'exécution" else "Running") else (if (fr) "Démarrage…" else "Starting…")
        hasImage -> if (fr) "Prêt" else "Ready"
        importing -> if (fr) "Importation…" else "Importing…"
        downloadActive -> if (fr) "Téléchargement…" else "Downloading…"
        downloadDone -> if (fr) "Préparation…" else "Preparing…"
        imp?.cancelled == true -> if (fr) "Importation annulée" else "Import canceled"
        imp?.error?.isNotBlank() == true -> if (fr) "Échec de l'importation" else "Import failed"
        downloadFailed -> if (fr) "Échec du téléchargement" else "Download failed"
        else -> if (fr) "Image requise" else "Image required"
    }
    val stateTone = when {
        blocked -> Brand.No
        stopping || runningThis || hasImage -> Brand.Ok
        importing || downloadActive || downloadDone -> Brand.May
        imp?.cancelled == true || imp?.error?.isNotBlank() == true || downloadFailed -> Brand.No
        else -> Brand.AccentSoft
    }

    Card(colors = CardDefaults.cardColors(containerColor = Brand.Card)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(profile.name, fontWeight = FontWeight.SemiBold, color = Brand.Text, fontSize = 16.sp)
                    Text("${type.name(fr)} · ${type.android(fr)}", color = Brand.Muted, fontSize = 12.sp)
                }
                AemuBadge(stateLabel, stateTone)
            }
            Text(
                "${type.width}×${type.height} · ${type.ramMb} ${if (fr) "Mo" else "MB"} · %.1f ${if (fr) "Go libres" else "GB free"}".format(phone.freeGb),
                color = Brand.Muted, fontSize = 11.sp,
            )
            if (profile.imageTitle.isNotBlank()) {
                Text(profile.imageTitle, color = Brand.Muted, fontSize = 11.sp, fontFamily = FontFamily.Monospace, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (blocked) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AemuBadge("Incompatible", Brand.No)
                    Text(if (fr) verdict.lineFr else verdict.lineEn, color = Brand.No, fontSize = 12.sp, modifier = Modifier.weight(1f))
                }
                Text(
                    if (fr) "Téléchargement bloqué : Incompatible." else "Download blocked: Incompatible.",
                    color = Brand.No, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                )
            }

            if (importing) {
                val frac = imp?.progress ?: -1f
                if (frac in 0f..1f) {
                    LinearProgressIndicator(progress = { frac }, modifier = Modifier.fillMaxWidth())
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                Text(
                    (if (fr) "Préparation de l'image système…" else "Preparing the system image…") +
                        (if (frac in 0f..1f) " ${(frac * 100).toInt()} %" else ""),
                    color = Brand.Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                TextButton(onClick = onCancelImport) { Text(if (fr) "Annuler" else "Cancel") }
            } else if (downloadActive && task != null) {
                val frac = if (task.totalBytes > 0) (task.downloadedBytes.toFloat() / task.totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
                if (task.totalBytes > 0) {
                    LinearProgressIndicator(progress = { frac }, modifier = Modifier.fillMaxWidth())
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                val pct = if (task.totalBytes > 0) progressPercent(task.downloadedBytes, task.totalBytes) else -1
                Text(
                    (if (fr) "Téléchargement de l'image… " else "Downloading image… ") +
                        (if (pct >= 0) "$pct % · " else "") + formatBytes(task.downloadedBytes) +
                        (if (task.totalBytes > 0) " / " + formatBytes(task.totalBytes) else ""),
                    color = Brand.Muted, fontSize = 12.sp,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (downloadPaused) TextButton(onClick = onResumeDownload) { Text(if (fr) "Reprendre" else "Resume") }
                    TextButton(onClick = onCancelDownload) { Text(if (fr) "Annuler" else "Cancel") }
                }
            } else if (downloadDone && !hasImage && imp == null) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Text(if (fr) "Image téléchargée, préparation de l'appareil…" else "Image downloaded, preparing the device…", color = Brand.Muted, fontSize = 12.sp)
            }

            if (!blocked && !importing && !downloadActive) {
                if (cancelledShown) {
                    Text(if (fr) "Importation annulée." else "Import canceled.", color = Brand.May, fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (downloadDone && task != null) {
                            Button(onClick = onRetryImport, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
                                Text(if (fr) "Réessayer l'importation" else "Retry import")
                            }
                        }
                        OutlinedButton(onClick = onChooseImage, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
                            Text(if (fr) "Choisir une autre image" else "Choose another image")
                        }
                    }
                } else if (errorShown) {
                    Text(
                        (if (fr) "Importation impossible : " else "Import failed: ") + (imp?.error ?: "").take(120),
                        color = Brand.No, fontSize = 12.sp,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (downloadDone && task != null) {
                            Button(onClick = onRetryImport, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
                                Text(if (fr) "Réessayer" else "Retry")
                            }
                        }
                        OutlinedButton(onClick = onChooseImage, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
                            Text(if (fr) "Choisir une image" else "Choose an image")
                        }
                    }
                }
            }

            if (downloadFailed && !blocked) {
                Text(
                    (if (fr) "Téléchargement impossible : " else "Download failed: ") + (task?.error?.take(120) ?: ""),
                    color = Brand.No, fontSize = 12.sp,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(onClick = onResumeDownload, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
                        Text(if (fr) "Réessayer" else "Retry")
                    }
                    OutlinedButton(onClick = onChooseImage, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
                        Text(if (fr) "Choisir une autre image" else "Choose another image")
                    }
                    TextButton(onClick = onCancelDownload) { Text(if (fr) "Annuler" else "Cancel") }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (hasImage) {
                    if (runningThis) {
                        Button(
                            onClick = onStop,
                            enabled = !stopping,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        ) { Text(if (fr) "Arrêter" else "Stop") }
                    } else {
                        Button(
                            onClick = onStart,
                            enabled = !blocked && !otherRunning && !stopping,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        ) { Text(if (fr) "Démarrer" else "Start") }
                    }
                } else if (showChooser) {
                    Button(
                        onClick = onChooseImage,
                        enabled = !importing && !downloadActive,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    ) { Text(if (fr) "Choisir une image" else "Choose an image") }
                    OutlinedButton(
                        onClick = onImportLocal,
                        enabled = !importing && !downloadActive,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    ) { Text(if (fr) "Importer un fichier" else "Import a file") }
                }
                if (hasImage && runningThis) {
                    Text(
                        if (fr) "Arrêtez l'appareil avant de le supprimer." else "Stop the device before deleting it.",
                        color = Brand.Muted, fontSize = 11.sp, modifier = Modifier.weight(1f),
                    )
                } else if (otherRunning && hasImage && !blocked) {
                    Text(
                        if (fr) "Un autre appareil tourne déjà." else "Another device is already running.",
                        color = Brand.Muted, fontSize = 11.sp, modifier = Modifier.weight(1f),
                    )
                } else {
                    Spacer(Modifier.weight(1f))
                }
                if (!runningThis && !stopping) {
                    TextButton(onClick = onDelete) { Text(if (fr) "Supprimer" else "Delete") }
                }
            }
            if (blocked && hasImage) {
                Text(
                    if (fr) "Démarrage bloqué : Incompatible avec ce téléphone."
                    else "Start blocked: Incompatible with this phone.",
                    color = Brand.No, fontSize = 12.sp,
                )
            }
        }
    }
}

@Composable
private fun AemuCreateDialog(
    fr: Boolean,
    phone: Phone,
    onDismiss: () -> Unit,
    onCreate: (String, String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var typeId by remember { mutableStateOf(AemuDeviceTypes.all.first().id) }
    val type = AemuDeviceTypes.of(typeId)
    val verdict = AemuCompat.device(type, phone)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (fr) "Créer un appareil Android" else "Create an Android device") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(if (fr) "Nom de l'appareil" else "Device name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(if (fr) "Profil d'appareil" else "Device profile", fontWeight = FontWeight.SemiBold, color = Brand.Text)
                AemuDeviceTypes.all.forEach { t ->
                    val tv = AemuCompat.device(t, phone)
                    val selected = t.id == typeId
                    Surface(
                        color = if (selected) Brand.Accent.copy(alpha = 0.16f) else Brand.Bg,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth().clickable { typeId = t.id },
                    ) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                RadioButton(selected = selected, onClick = { typeId = t.id })
                                Text(t.name(fr), fontWeight = FontWeight.SemiBold, color = Brand.Text, fontSize = 14.sp, modifier = Modifier.weight(1f))
                                AemuBadge(tv.label, aemuTone(tv.support))
                            }
                            Text("${t.android(fr)} · ${t.width}×${t.height} · ${t.ramMb} ${if (fr) "Mo" else "MB"} · ${t.minFreeGb.toInt()} ${if (fr) "Go libres" else "GB free"}", color = Brand.Muted, fontSize = 11.sp)
                            Text(t.desc(fr), color = Brand.Muted, fontSize = 12.sp)
                            if (tv.support == Support.UNSUPPORTED) {
                                Text(if (fr) tv.lineFr else tv.lineEn, color = Brand.No, fontSize = 11.sp)
                            }
                        }
                    }
                }
                if (verdict.support == Support.UNSUPPORTED) {
                    Text(
                        if (fr) "Ce profil est Incompatible avec ce téléphone : téléchargement bloqué."
                        else "This profile is Incompatible with this phone: download blocked.",
                        color = Brand.No, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(name.trim(), typeId) },
                enabled = name.isNotBlank(),
            ) { Text(if (fr) "Créer" else "Create") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(if (fr) "Annuler" else "Cancel") } },
    )
}

@Composable
private fun AemuImageDialog(
    fr: Boolean,
    lang: String,
    phone: Phone,
    profile: AemuProfile,
    type: AemuDeviceType,
    images: List<Pair<com.cameleonnbss.multiandroid.emulator.Source, FirmwareItem>>,
    onDismiss: () -> Unit,
    onDownload: (FirmwareItem) -> Unit,
    onImport: () -> Unit,
) {
    val deviceVerdict = AemuCompat.device(type, phone)
    val deviceBlocked = deviceVerdict.support == Support.UNSUPPORTED
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (fr) "Image système de ${profile.name}" else "System image for ${profile.name}") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    if (fr) "Téléchargez une image officielle ou importez un firmware de votre téléphone. Le téléchargement se fait dans l'application, avec progression et annulation."
                    else "Download an official image or import a firmware from your phone. The download runs inside the app, with progress and cancel.",
                    color = Brand.Muted, fontSize = 12.sp,
                )
                if (deviceBlocked) {
                    Text(
                        (if (fr) "Incompatible : " else "Incompatible: ") + (if (fr) deviceVerdict.lineFr else deviceVerdict.lineEn),
                        color = Brand.No, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    )
                }
                if (images.isEmpty()) {
                    Text(if (fr) "Aucune image officielle dans le catalogue." else "No official image in the catalogue.", color = Brand.Muted, fontSize = 12.sp)
                }
                images.forEach { (source, item) ->
                    val v = AemuCompat.image(item, type, phone)
                    val blocked = v.support == Support.UNSUPPORTED
                    Card(colors = CardDefaults.cardColors(containerColor = Brand.Bg)) {
                        Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(item.title, fontWeight = FontWeight.SemiBold, color = Brand.Text, fontSize = 13.sp, modifier = Modifier.weight(1f))
                                AemuBadge(v.label, aemuTone(v.support))
                            }
                            item.fileName?.let { Text(it, color = Brand.Muted, fontSize = 11.sp, fontFamily = FontFamily.Monospace) }
                            Text(source.name, color = Brand.Muted, fontSize = 11.sp)
                            if (blocked) {
                                Text(if (fr) "Incompatible : téléchargement bloqué." else "Incompatible: download blocked.", color = Brand.No, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                Text(if (fr) v.lineFr else v.lineEn, color = Brand.No, fontSize = 11.sp)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Button(
                                    onClick = { onDownload(item) },
                                    enabled = !blocked,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                ) { Text(if (blocked) "Incompatible" else if (fr) "Télécharger" else "Download") }
                                if (blocked) AemuBadge("Incompatible", Brand.No)
                            }
                        }
                    }
                }
                OutlinedButton(
                    onClick = onImport,
                    enabled = !deviceBlocked,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(if (fr) "Importer un fichier depuis le téléphone" else "Import a file from the phone") }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(if (fr) "Fermer" else "Close") } },
    )
}

private fun aemuTone(s: Support): Color = when (s) {
    Support.WORKS -> Brand.Ok
    Support.MAY_WORK -> Brand.May
    Support.UNSUPPORTED -> Brand.No
}

@Composable
private fun AemuBadge(text: String, tone: Color) {
    Surface(color = tone.copy(alpha = 0.16f), shape = RoundedCornerShape(6.dp)) {
        Text(text, color = tone, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp))
    }
}
