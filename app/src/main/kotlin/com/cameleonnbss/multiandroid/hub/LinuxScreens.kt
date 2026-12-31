package com.cameleonnbss.multiandroid.hub

import android.Manifest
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
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cameleonnbss.multiandroid.emulator.formatBytes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun LinuxModuleScreen(
    fr: Boolean,
    accent: Color,
    blocked: Boolean,
    autoImportUri: String?,
    autoImportName: String?,
    autoImportKey: String,
    onBack: () -> Unit,
    onToast: (String) -> Unit,
) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    val phone = remember { Phone.of(c) }
    val verdict = remember { Compat.linux(phone) }
    val module = remember { Engines.of("linux") }
    val job by LinuxJobs.state.collectAsState()
    val active = job?.active == true
    var ready by remember { mutableStateOf(LinuxEngine.ready(c)) }
    var binaries by remember { mutableStateOf(LinuxEngine.hasBinaries(c)) }
    var distroName by remember { mutableStateOf(LinuxEngine.distroName(c)) }
    var installedId by remember { mutableStateOf(LinuxEngine.installedId(c)) }
    var usage by remember { mutableStateOf(LinuxEngine.disk(c)) }
    var error by remember { mutableStateOf<String?>(null) }
    var failedId by remember { mutableStateOf<String?>(null) }
    var terminal by remember { mutableStateOf(false) }
    var terminalCmd by remember { mutableStateOf<String?>(null) }
    var confirmReset by remember { mutableStateOf(false) }
    var extracting by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    var pendingId by remember { mutableStateOf<String?>(null) }
    var handledStamp by remember { mutableStateOf(0L) }

    fun refresh() {
        binaries = LinuxEngine.hasBinaries(c)
        ready = LinuxEngine.ready(c)
        distroName = LinuxEngine.distroName(c)
        installedId = LinuxEngine.installedId(c)
        usage = LinuxEngine.disk(c)
    }

    fun openTerminal(cmd: String? = null) {
        terminalCmd = cmd
        terminal = true
    }

    fun startDownload(d: LinuxDistro) {
        error = null
        failedId = null
        LinuxService.start(c, d)
        onToast((if (fr) "Téléchargement démarré : " else "Download started: ") + d.name)
    }

    // Android 13+ asks once for notifications; the download still runs when the user says no.
    val notifPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { _ ->
        val d = pendingId?.let { id -> LinuxDistros.all.firstOrNull { it.id == id } }
        pendingId = null
        if (d != null) startDownload(d)
    }

    fun askDownload(d: LinuxDistro) {
        if (blocked || active || extracting || importing) return
        val need = LinuxDistros.requiredSpace(d)
        if (need > 0 && usage.freeBytes in 1 until need) {
            error = LinuxErrors.describe(fr, LinuxError("space", "${usage.freeBytes}|$need"))
            failedId = d.id
            onToast(if (fr) "Pas assez d'espace libre." else "Not enough free space.")
            return
        }
        val needsPermission = Build.VERSION.SDK_INT >= 33 &&
            c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        if (needsPermission) {
            pendingId = d.id
            notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else startDownload(d)
    }

    fun installBundled() {
        if (blocked || active || extracting || importing) return
        scope.launch {
            extracting = true
            error = null
            failedId = null
            val res = runCatching { LinuxEngine.extractAsset(c) }
            extracting = false
            refresh()
            res.onSuccess {
                onToast(if (fr) "Rootfs Alpine embarqué installé. Le terminal est prêt." else "Bundled Alpine rootfs installed. The terminal is ready.")
            }
            res.onFailure {
                error = LinuxErrors.describe(fr, it)
                onToast((if (fr) "Installation impossible : " else "Install failed: ") + error)
            }
        }
    }

    fun importArchive(uri: Uri) {
        if (blocked || active || extracting || importing) return
        scope.launch {
            importing = true
            error = null
            failedId = null
            val name = EngineStore.displayName(c, uri) ?: ("rootfs-" + System.currentTimeMillis() + ".tar.gz")
            val res = runCatching { LinuxDistros.importArchive(c, uri, name) { _, _, _ -> } }
            importing = false
            refresh()
            res.onSuccess {
                onToast(if (fr) "Rootfs importé et extrait. Le terminal est prêt." else "Rootfs imported and extracted. The terminal is ready.")
            }
            res.onFailure {
                error = LinuxErrors.describe(fr, it)
                onToast(if (fr) "Import impossible." else "Import failed.")
            }
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) importArchive(uri)
    }

    LaunchedEffect(job?.stamp, job?.active) {
        val cur = job ?: return@LaunchedEffect
        if (cur.active) return@LaunchedEffect
        if (handledStamp == cur.stamp) return@LaunchedEffect
        handledStamp = cur.stamp
        refresh()
        when (cur.phase) {
            "done" -> {
                onToast((if (fr) "Distribution installée : " else "Distribution installed: ") + distroName)
                LinuxJobs.clearFinished()
            }
            "error" -> {
                error = cur.error ?: LinuxErrors.describe(fr, RuntimeException())
                failedId = cur.distroId
                onToast(if (fr) "Installation impossible." else "Install failed.")
                LinuxJobs.clearFinished()
            }
            "canceled" -> {
                onToast(if (fr) "Téléchargement annulé." else "Download canceled.")
                LinuxJobs.clearFinished()
            }
        }
    }

    LaunchedEffect(autoImportKey, autoImportUri) {
        if (!autoImportUri.isNullOrBlank()) {
            extracting = true
            error = null
            val res = runCatching {
                val f = withContext(Dispatchers.IO) { EngineStore.importSaved(c, "linux", autoImportUri, autoImportName.orEmpty()) }
                LinuxEngine.extractArchive(c, f)
                runCatching { f.delete() }
                LinuxEngine.markInstalled(c, "imported")
            }
            extracting = false
            refresh()
            res.onSuccess {
                onToast(if (fr) "Rootfs importé et extrait. Le terminal est prêt." else "Rootfs imported and extracted. The terminal is ready.")
            }
            res.onFailure {
                error = LinuxErrors.describe(fr, it)
                onToast((if (fr) "Import impossible : " else "Import failed: ") + error)
            }
        }
    }

    if (terminal) {
        LinuxTerminalScreen(fr = fr, initialCommand = terminalCmd, onToast = onToast, onClose = {
            terminal = false
            terminalCmd = null
            refresh()
        })
        return
    }

    LazyColumn(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).windowInsetsPadding(WindowInsets.navigationBars).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            TextButton(onClick = onBack, contentPadding = PaddingValues(0.dp)) {
                Text("← " + (if (fr) "Retour" else "Back"), fontSize = 15.sp)
            }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF121A30))) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(color = accent.copy(alpha = 0.18f), shape = RoundedCornerShape(12.dp)) {
                            Text(module.glyph, color = accent, fontWeight = FontWeight.Bold, fontSize = 22.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            Text(module.name(fr), fontWeight = FontWeight.Bold, fontSize = 19.sp, color = Color(0xFFE8EEF9))
                            Text(module.origin, color = Color(0xFF6B7280), fontSize = 11.sp)
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LinuxBadge(verdict.label)
                        Text(
                            if (ready) (if (fr) "Rootfs installé : " else "Installed rootfs: ") + distroName.ifBlank { "Linux" }
                            else (if (fr) "Aucun rootfs installé" else "No rootfs installed"),
                            color = Color(0xFF9AA8C7), fontSize = 12.sp, modifier = Modifier.weight(1f),
                        )
                    }
                    Text(
                        if (fr) "Le moteur est dans l'APK : proot (Termux, GPL-2.0), Talloc, libandroid-shmem et le terminal PTY. Choisissez une distribution ci-dessous : elle est téléchargée depuis son serveur officiel, vérifiée avec son empreinte quand le serveur en publie une, puis extraite dans l'espace privé de Multi-Android. Le téléchargement continue si vous quittez la page."
                        else "The engine is inside the APK: proot (Termux, GPL-2.0), Talloc, libandroid-shmem and the PTY terminal. Choose a distribution below: it is downloaded from its official server, checked with its checksum when the server publishes one, then extracted into Multi-Android's private storage. The download continues when you leave the page.",
                        color = Color(0xFF9AA8C7), fontSize = 12.sp,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Button(onClick = { openTerminal() }, enabled = ready && !blocked) {
                            Text(if (fr) "Démarrer le terminal" else "Start terminal")
                        }
                        OutlinedButton(onClick = { confirmReset = true }, enabled = ready && !active && !extracting && !importing) {
                            Text(if (fr) "Réinitialiser le rootfs" else "Reset rootfs")
                        }
                    }
                    if (!binaries) {
                        Text(
                            if (fr) "Le moteur proot est absent de cette installation. Réinstallez Multi-Android."
                            else "The proot engine is missing from this installation. Install Multi-Android again.",
                            color = Color(0xFFF87171), fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                        )
                    }
                    if (blocked) {
                        Text(
                            if (fr) "Module Linux Incompatible avec ce téléphone : arm64, Android 12+ et 3 Go libres sont requis."
                            else "Linux module Incompatible with this phone: arm64, Android 12+ and 3 GB free are required.",
                            color = Color(0xFFF87171), fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
        val cur = job
        if (cur != null && cur.active) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF121A30))) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            (if (fr) "Installation en cours : " else "Installing: ") + cur.distroName,
                            fontWeight = FontWeight.SemiBold, color = Color(0xFFE8EEF9), fontSize = 14.sp,
                        )
                        val fraction = if (cur.total > 0) (cur.done.toFloat() / cur.total.toFloat()).coerceIn(0f, 1f) else 0f
                        if (cur.phase == "verify") LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        else LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
                        val label = when (cur.phase) {
                            "download" -> (if (fr) "Téléchargement… " else "Downloading… ") + (fraction * 100).toInt() + " % · " + formatBytes(cur.done) + " / " + formatBytes(cur.total)
                            "verify" -> if (fr) "Vérification SHA-256…" else "Checking SHA-256…"
                            "extract" -> (if (fr) "Extraction du rootfs… " else "Extracting the rootfs… ") + (fraction * 100).toInt() + " %"
                            else -> if (fr) "Préparation…" else "Preparing…"
                        }
                        Text(label, color = Color(0xFF9AA8C7), fontSize = 12.sp)
                        OutlinedButton(
                            onClick = { LinuxService.cancel(c) },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        ) { Text(if (fr) "Annuler" else "Cancel") }
                    }
                }
            }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF121A30))) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(if (fr) "Espace disque" else "Disk space", fontWeight = FontWeight.SemiBold, color = Color(0xFFE8EEF9))
                    val total = usage.usedBytes + usage.freeBytes
                    if (total > 0) {
                        LinearProgressIndicator(
                            progress = { (usage.usedBytes.toFloat() / total.toFloat()).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Text(
                        (if (fr) "Rootfs : " else "Rootfs: ") + formatBytes(usage.rootfsBytes) +
                            " · " + (if (fr) "Dossier personnel : " else "Home folder: ") + formatBytes(usage.homeBytes) +
                            " · " + (if (fr) "Temporaires : " else "Temporary: ") + formatBytes(usage.tempBytes),
                        color = Color(0xFF9AA8C7), fontSize = 12.sp,
                    )
                    Text(
                        (if (fr) "Total du module : " else "Module total: ") + formatBytes(usage.usedBytes) +
                            " · " + (if (fr) "libre : " else "free: ") + formatBytes(usage.freeBytes),
                        color = Color(0xFF9AA8C7), fontSize = 12.sp,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(
                            onClick = { picker.launch(arrayOf("*/*")) },
                            enabled = !blocked && !active && !extracting && !importing,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        ) { Text(if (fr) "Importer un rootfs" else "Import a rootfs") }
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    val freed = withContext(Dispatchers.IO) { LinuxEngine.cleanTemp(c) }
                                    refresh()
                                    onToast(
                                        if (freed > 0) (if (fr) "Fichiers temporaires supprimés : " else "Temporary files removed: ") + formatBytes(freed)
                                        else (if (fr) "Aucun fichier temporaire." else "No temporary file."),
                                    )
                                }
                            },
                            enabled = usage.tempBytes > 0 && !active && !extracting && !importing,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        ) { Text(if (fr) "Nettoyer les temporaires" else "Clean temporary files") }
                    }
                    if (importing) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            LinearProgressIndicator(Modifier.weight(1f))
                            Text(if (fr) "Import et extraction…" else "Importing and extracting…", color = Color(0xFF9AA8C7), fontSize = 12.sp)
                        }
                    }
                    Text(
                        if (fr) "Formats acceptés : tar, tar.gz, tgz, tar.xz, txz (rootfs arm64)."
                        else "Accepted formats: tar, tar.gz, tgz, tar.xz, txz (arm64 rootfs).",
                        color = Color(0xFF6B7280), fontSize = 11.sp,
                    )
                }
            }
        }
        item {
            Text(if (fr) "Distributions" else "Distributions", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color(0xFFE8EEF9))
        }
        items(LinuxDistros.all, key = { it.id }) { d ->
            val installed = ready && LinuxEngine.matches(c, d)
            val rowJob = job?.takeIf { it.active && it.distroId == d.id }
            val rowActive = rowJob != null || (d.bundled && extracting)
            val busy = active || extracting || importing
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF121A30))) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(d.name, fontWeight = FontWeight.SemiBold, color = Color(0xFFE8EEF9), fontSize = 14.sp, modifier = Modifier.weight(1f))
                        if (installed) LinuxBadge(if (fr) "Installée" else "Installed")
                    }
                    Text(if (fr) d.detailFr else d.detailEn, color = Color(0xFF9AA8C7), fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (d.sizeBytes > 0) LinuxBadge(formatBytes(d.sizeBytes))
                        if (d.sha256.isNotEmpty() || d.blobDigest.isNotEmpty()) LinuxBadge("SHA-256")
                        if (!d.bundled) LinuxBadge(if (d.archiveName.endsWith(".tar.xz")) "tar.xz" else "tar.gz")
                    }
                    if (rowActive) {
                        if (d.bundled) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            Text(if (fr) "Extraction du rootfs Alpine…" else "Extracting the Alpine rootfs…", color = Color(0xFF9AA8C7), fontSize = 12.sp)
                        } else if (rowJob != null) {
                            val frac = if (rowJob.total > 0) (rowJob.done.toFloat() / rowJob.total.toFloat()).coerceIn(0f, 1f) else 0f
                            if (rowJob.phase == "verify") LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            else LinearProgressIndicator(progress = { frac }, modifier = Modifier.fillMaxWidth())
                            val label = when (rowJob.phase) {
                                "download" -> (if (fr) "Téléchargement… " else "Downloading… ") + (frac * 100).toInt() + " % · " + formatBytes(rowJob.done) + " / " + formatBytes(rowJob.total)
                                "verify" -> if (fr) "Vérification SHA-256…" else "Checking SHA-256…"
                                "extract" -> if (fr) "Extraction du rootfs…" else "Extracting the rootfs…"
                                else -> if (fr) "Préparation…" else "Preparing…"
                            }
                            Text(label, color = Color(0xFF9AA8C7), fontSize = 12.sp)
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (d.bundled) {
                                Button(
                                    onClick = { installBundled() },
                                    enabled = !blocked && !busy,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                ) { Text(if (fr) "Installer (sans téléchargement)" else "Install (no download)") }
                            } else {
                                Button(
                                    onClick = { askDownload(d) },
                                    enabled = !blocked && !busy,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                ) {
                                    Text(
                                        if (installed) (if (fr) "Réinstaller" else "Install again")
                                        else (if (fr) "Télécharger et installer" else "Download and install"),
                                    )
                                }
                            }
                        }
                    }
                    if (!d.bundled) {
                        Text(
                            if (fr) "Installation : remplace le rootfs actuel ; le terminal et les commandes rapides utilisent la nouvelle distribution."
                            else "Installing replaces the current rootfs; the terminal and quick commands use the new distribution.",
                            color = Color(0xFF6B7280), fontSize = 11.sp,
                        )
                    }
                }
            }
        }
        val err = error
        if (err != null) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF2A1215))) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(if (fr) "Erreur d'installation" else "Installation error", color = Color(0xFFF87171), fontWeight = FontWeight.SemiBold)
                        Text(err, color = Color(0xFFE8EEF9), fontSize = 12.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            val retry = failedId?.let { id -> LinuxDistros.all.firstOrNull { it.id == id } }
                            if (retry != null) {
                                Button(
                                    onClick = { askDownload(retry) },
                                    enabled = !blocked && !active && !extracting && !importing,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                ) { Text(if (fr) "Réessayer" else "Try again") }
                            }
                            TextButton(onClick = { error = null; failedId = null }) { Text(if (fr) "Fermer" else "Close") }
                        }
                    }
                }
            }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF121A30))) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (fr) "Commandes rapides" else "Quick commands", fontWeight = FontWeight.SemiBold, color = Color(0xFFE8EEF9))
                    Text(
                        if (fr) "Elles s'exécutent dans le terminal sur la distribution installée (apk sur Alpine, apt sur Debian/Ubuntu/Kali, pacman sur Arch)."
                        else "They run in the terminal on the installed distribution (apk on Alpine, apt on Debian/Ubuntu/Kali, pacman on Arch).",
                        color = Color(0xFF9AA8C7), fontSize = 12.sp,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Button(
                            onClick = { openTerminal(LinuxEngine.shellLine(LinuxEngine.updateCommand(c))) },
                            enabled = ready && !blocked,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        ) { Text(if (fr) "Mise à jour" else "Update") }
                        Button(
                            onClick = { openTerminal(LinuxEngine.shellLine(LinuxEngine.installCommand(c, listOf("nano", "curl")))) },
                            enabled = ready && !blocked,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        ) { Text(if (fr) "Installer nano + curl" else "Install nano + curl") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(
                            onClick = { openTerminal(LinuxEngine.shellLine(LinuxEngine.installCommand(c, listOf("git")))) },
                            enabled = ready && !blocked,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        ) { Text(if (fr) "Installer git" else "Install git") }
                        OutlinedButton(
                            onClick = { openTerminal("uname -a && cat /etc/os-release") },
                            enabled = ready && !blocked,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        ) { Text(if (fr) "Infos système" else "System info") }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text(if (fr) "Réinitialiser le rootfs Linux ?" else "Reset the Linux rootfs?") },
            text = {
                Text(
                    if (fr) "Tous les fichiers, paquets et comptes du rootfs Linux, le dossier personnel et les fichiers temporaires sont supprimés de l'espace privé. Une distribution devra être installée à nouveau pour utiliser le terminal."
                    else "All files, packages and users of the Linux rootfs, the home folder and temporary files are removed from private storage. A distribution must be installed again to use the terminal.",
                )
            },
            confirmButton = {
                Button(onClick = {
                    confirmReset = false
                    scope.launch {
                        error = null
                        failedId = null
                        LinuxJobs.clearFinished()
                        withContext(Dispatchers.IO) { LinuxEngine.reset(c) }
                        refresh()
                        onToast(if (fr) "Rootfs Linux réinitialisé." else "Linux rootfs reset.")
                    }
                }) { Text(if (fr) "Réinitialiser" else "Reset") }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text(if (fr) "Annuler" else "Cancel") } },
        )
    }
}

@Composable
private fun LinuxBadge(text: String) {
    val color = when (text) {
        "Compatible", "Installée", "Installed" -> Color(0xFF4ADE80)
        "Peut fonctionner" -> Color(0xFFFBBF24)
        "Incompatible" -> Color(0xFFF87171)
        else -> Color(0xFF818CF8)
    }
    Surface(color = color.copy(alpha = 0.16f), shape = RoundedCornerShape(6.dp)) {
        Text(text, color = color, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp))
    }
}
