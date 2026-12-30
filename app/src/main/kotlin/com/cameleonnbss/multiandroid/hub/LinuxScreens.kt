package com.cameleonnbss.multiandroid.hub

import android.os.Handler
import android.os.Looper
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
    val main = remember { Handler(Looper.getMainLooper()) }
    val phone = remember { Phone.of(c) }
    val verdict = remember { Compat.linux(phone) }
    val module = remember { Engines.of("linux") }
    var ready by remember { mutableStateOf(LinuxEngine.ready(c)) }
    var distroName by remember { mutableStateOf(LinuxEngine.distroName(c)) }
    var used by remember { mutableStateOf(LinuxEngine.usedBytes(c)) }
    var free by remember { mutableStateOf(c.filesDir.usableSpace) }
    var activeId by remember { mutableStateOf<String?>(null) }
    var done by remember { mutableStateOf(0L) }
    var total by remember { mutableStateOf(0L) }
    var phase by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var terminal by remember { mutableStateOf(false) }
    var terminalCmd by remember { mutableStateOf<String?>(null) }
    var confirmReset by remember { mutableStateOf(false) }
    var extracting by remember { mutableStateOf(false) }

    fun refresh() {
        ready = LinuxEngine.ready(c)
        distroName = LinuxEngine.distroName(c)
        used = LinuxEngine.usedBytes(c)
        free = c.filesDir.usableSpace
    }

    fun openTerminal(cmd: String? = null) {
        terminalCmd = cmd
        terminal = true
    }

    fun installDistro(d: LinuxDistro) {
        if (activeId != null || extracting) return
        scope.launch {
            activeId = d.id
            error = null
            done = 0L
            total = d.sizeBytes
            phase = "download"
            val res = runCatching {
                LinuxDistros.downloadAndInstall(c, d) { d0, t0, ph ->
                    main.post { done = d0; total = t0; phase = ph }
                }
            }
            activeId = null
            refresh()
            res.onSuccess {
                onToast((if (fr) "Distribution installée : " else "Distribution installed: ") + distroName)
            }
            res.onFailure {
                error = (it.message ?: it.javaClass.simpleName)
                onToast((if (fr) "Installation impossible : " else "Install failed: ") + error)
            }
        }
    }

    fun installBundled() {
        if (activeId != null || extracting) return
        scope.launch {
            extracting = true
            error = null
            val res = runCatching { LinuxEngine.extractAsset(c) }
            extracting = false
            refresh()
            res.onSuccess {
                onToast(if (fr) "Rootfs Alpine embarqué installé. Le terminal est prêt." else "Bundled Alpine rootfs installed. The terminal is ready.")
            }
            res.onFailure {
                error = it.message ?: it.javaClass.simpleName
                onToast((if (fr) "Installation impossible : " else "Install failed: ") + error)
            }
        }
    }

    LaunchedEffect(autoImportKey, autoImportUri) {
        if (!autoImportUri.isNullOrBlank()) {
            extracting = true
            val res = runCatching {
                val f = withContext(Dispatchers.IO) { EngineStore.importSaved(c, "linux", autoImportUri, autoImportName.orEmpty()) }
                LinuxEngine.extractArchive(c, f)
            }
            extracting = false
            refresh()
            res.onSuccess {
                onToast(if (fr) "Rootfs importé et extrait. Le terminal est prêt." else "Rootfs imported and extracted. The terminal is ready.")
            }
            res.onFailure {
                error = it.message ?: it.javaClass.simpleName
                onToast((if (fr) "Import impossible : " else "Import failed: ") + error)
            }
        }
    }

    if (terminal) {
        LinuxTerminalScreen(fr = fr, initialCommand = terminalCmd, onClose = {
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
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF161B22))) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(color = accent.copy(alpha = 0.18f), shape = RoundedCornerShape(12.dp)) {
                            Text(module.glyph, color = accent, fontWeight = FontWeight.Bold, fontSize = 22.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            Text(module.name(fr), fontWeight = FontWeight.Bold, fontSize = 19.sp, color = Color(0xFFE6EDF3))
                            Text(module.origin, color = Color(0xFF6B7280), fontSize = 11.sp)
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LinuxBadge(verdict.label)
                        Text(
                            if (ready) (if (fr) "Rootfs installé : " else "Installed rootfs: ") + distroName.ifBlank { "Linux" }
                            else (if (fr) "Aucun rootfs installé" else "No rootfs installed"),
                            color = Color(0xFFA9B4C4), fontSize = 12.sp, modifier = Modifier.weight(1f),
                        )
                    }
                    Text(
                        if (fr) "Le moteur est dans l'APK : proot (Termux, GPL-2.0), Talloc, libandroid-shmem et le terminal PTY. Choisissez une distribution ci-dessous : elle est téléchargée depuis son serveur officiel, vérifiée avec son SHA-256 puis extraite dans l'espace privé de Multi-Android. Le terminal est un vrai shell Linux dans l'application."
                        else "The engine is inside the APK: proot (Termux, GPL-2.0), Talloc, libandroid-shmem and the PTY terminal. Choose a distribution below: it is downloaded from its official server, checked with its SHA-256 and extracted into Multi-Android's private storage. The terminal is a real Linux shell inside the app.",
                        color = Color(0xFFA9B4C4), fontSize = 12.sp,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Button(onClick = { openTerminal() }, enabled = ready && !blocked) {
                            Text(if (fr) "Démarrer le terminal" else "Start terminal")
                        }
                        OutlinedButton(onClick = { confirmReset = true }, enabled = ready && activeId == null && !extracting) {
                            Text(if (fr) "Réinitialiser le rootfs" else "Reset rootfs")
                        }
                    }
                    if (blocked) {
                        Text(
                            if (fr) "Module Linux Incompatible avec ce téléphone : arm64, Android 12+ et 3 Go libres sont requis."
                            else "Linux module Incompatible with this phone: arm64, Android 12+ and 3 GB free are required.",
                            color = Color(0xFFFF6B6B), fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF161B22))) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(if (fr) "Espace disque" else "Disk space", fontWeight = FontWeight.SemiBold, color = Color(0xFFE6EDF3))
                    Text(
                        (if (fr) "Rootfs utilisé : " else "Rootfs used: ") + formatBytes(used) + " · " +
                            (if (fr) "libre dans l'application : " else "free in the app: ") + formatBytes(free),
                        color = Color(0xFFA9B4C4), fontSize = 12.sp,
                    )
                    if (ready && used > 0) {
                        val total = (used + free).coerceAtLeast(1L)
                        LinearProgressIndicator(progress = { (used.toFloat() / total.toFloat()).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }
        item {
            Text(if (fr) "Distributions téléchargeables" else "Downloadable distributions", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color(0xFFE6EDF3))
        }
        items(LinuxDistros.all, key = { it.id }) { d ->
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF161B22))) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(d.name, fontWeight = FontWeight.SemiBold, color = Color(0xFFE6EDF3), fontSize = 14.sp, modifier = Modifier.weight(1f))
                        LinuxBadge(if (ready && distroName.lowercase().contains(d.name.substringBefore(' ').lowercase())) "Compatible" else "Peut fonctionner")
                    }
                    Text(if (fr) d.detailFr else d.detailEn, color = Color(0xFFA9B4C4), fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (d.sizeBytes > 0) LinuxBadge(formatBytes(d.sizeBytes))
                        if (d.sha256.isNotEmpty() || d.blobDigest.isNotEmpty()) LinuxBadge("SHA-256")
                        LinuxBadge(if (d.archiveName.endsWith(".tar.xz")) "tar.xz" else if (d.archiveName.endsWith(".tar.gz")) "tar.gz" else "rootfs")
                    }
                    val active = activeId == d.id || (d.bundled && extracting)
                    if (active) {
                        if (d.bundled) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            Text(if (fr) "Extraction du rootfs Alpine…" else "Extracting the Alpine rootfs…", color = Color(0xFFA9B4C4), fontSize = 12.sp)
                        } else {
                            val frac = if (phase == "download" && total > 0) (done.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                            else if (phase == "verify" || phase == "extract" || phase == "done") 1f else 0f
                            LinearProgressIndicator(progress = { frac }, modifier = Modifier.fillMaxWidth())
                            val label = when (phase) {
                                "download" -> (if (fr) "Téléchargement… " else "Downloading… ") + (frac * 100).toInt() + " % · " + formatBytes(done) + " / " + formatBytes(total)
                                "verify" -> if (fr) "Vérification SHA-256…" else "Checking SHA-256…"
                                "extract" -> if (fr) "Extraction du rootfs…" else "Extracting the rootfs…"
                                else -> if (fr) "Terminé." else "Done."
                            }
                            Text(label, color = Color(0xFFA9B4C4), fontSize = 12.sp)
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (d.bundled) {
                                Button(
                                    onClick = { installBundled() },
                                    enabled = !blocked && activeId == null && !extracting,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                ) { Text(if (fr) "Installer (sans téléchargement)" else "Install (no download)") }
                            } else {
                                Button(
                                    onClick = { installDistro(d) },
                                    enabled = !blocked && activeId == null && !extracting,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                ) { Text(if (fr) "Télécharger et installer" else "Download and install") }
                            }
                        }
                    }
                    if (d.id == "alpine" || d.id == "debian" || d.id == "ubuntu" || d.id == "kali") {
                        Text(
                            if (fr) "L'installation remplace le rootfs actuel ; le terminal et les commandes rapides utilisent la nouvelle distribution."
                            else "Installing replaces the current rootfs; the terminal and quick commands use the new distribution.",
                            color = Color(0xFF6B7280), fontSize = 11.sp,
                        )
                    }
                }
            }
        }
        error?.let { msg ->
            item {
                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF2A1215))) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(if (fr) "Erreur d'installation" else "Installation error", color = Color(0xFFFF6B6B), fontWeight = FontWeight.SemiBold)
                        Text(msg, color = Color(0xFFE6EDF3), fontSize = 12.sp)
                    }
                }
            }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF161B22))) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (fr) "Commandes rapides" else "Quick commands", fontWeight = FontWeight.SemiBold, color = Color(0xFFE6EDF3))
                    Text(
                        if (fr) "Elles s'exécutent dans le terminal sur la distribution installée (apk sur Alpine, apt sur Debian/Ubuntu/Kali, pacman sur Arch)."
                        else "They run in the terminal on the installed distribution (apk on Alpine, apt on Debian/Ubuntu/Kali, pacman on Arch).",
                        color = Color(0xFFA9B4C4), fontSize = 12.sp,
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
                    if (fr) "Tous les fichiers, paquets et comptes du rootfs Linux sont supprimés de l'espace privé. Les distributions téléchargées restent disponibles pour une nouvelle installation."
                    else "All files, packages and users of the Linux rootfs are removed from private storage. Downloaded distributions stay available for a fresh install.",
                )
            },
            confirmButton = {
                Button(onClick = {
                    confirmReset = false
                    scope.launch {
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
        "Compatible" -> Color(0xFF7BD88F)
        "Peut fonctionner" -> Color(0xFFFFC857)
        "Incompatible" -> Color(0xFFFF6B6B)
        else -> Color(0xFF6FA8FF)
    }
    Surface(color = color.copy(alpha = 0.16f), shape = RoundedCornerShape(6.dp)) {
        Text(text, color = color, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp))
    }
}
