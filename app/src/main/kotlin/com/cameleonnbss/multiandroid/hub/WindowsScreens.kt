package com.cameleonnbss.multiandroid.hub

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cameleonnbss.multiandroid.emulator.formatBytes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.RandomAccessFile
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

private fun stepLabel(fr: Boolean, step: String): String = when (step) {
    "box64" -> if (fr) "Extraction de Box64…" else "Extracting Box64…"
    "wine" -> if (fr) "Extraction du runtime Wine et du rootfs (≈ 650 Mo)…" else "Extracting the Wine runtime and rootfs (≈ 650 MB)…"
    "xserver" -> if (fr) "Extraction de l'affichage X11 (Xvfb, xdotool)…" else "Extracting the X11 display (Xvfb, xdotool)…"
    "check" -> if (fr) "Vérification des chemins du rootfs…" else "Checking the rootfs paths…"
    "finish" -> if (fr) "Préparation des conteneurs…" else "Preparing the containers…"
    else -> if (fr) "Terminé." else "Done."
}

private fun presetLabel(fr: Boolean, preset: String): String = when (preset) {
    "stable" -> if (fr) "Stable" else "Stable"
    "fast" -> if (fr) "Rapide" else "Fast"
    else -> if (fr) "Par défaut" else "Default"
}

private fun sizeLabel(w: Int, h: Int): String = "${w}x$h"

@Composable
fun WindowsModuleScreen(
    fr: Boolean,
    accent: Color,
    blocked: Boolean,
    onBack: () -> Unit,
    onToast: (String) -> Unit,
) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    val main = remember { Handler(Looper.getMainLooper()) }
    val verdict = remember { Compat.windowsApps(Phone.of(c)) }
    val module = remember { Engines.of("windows") }
    var runtimeReady by remember { mutableStateOf(WindowsEngine.ready(c)) }
    var missing by remember { mutableStateOf(WindowsEngine.missingPaths(c)) }
    var installing by remember { mutableStateOf(false) }
    var installProgress by remember { mutableStateOf<Float?>(null) }
    var installStep by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var apps by remember { mutableStateOf(WindowsEngine.apps(c)) }
    var busy by remember { mutableStateOf(false) }
    var containers by remember { mutableStateOf(WindowsEngine.ensureContainers(c)) }
    var active by remember { mutableStateOf(WindowsEngine.activeContainer(c)) }
    var installed by remember { mutableStateOf<List<WindowsEngine.InstalledApp>>(emptyList()) }
    var scanning by remember { mutableStateOf(false) }
    var sessionFile by remember { mutableStateOf<File?>(null) }
    var pendingLaunch by remember { mutableStateOf<File?>(null) }
    var confirmReset by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<WindowsEngine.WineContainer?>(null) }
    var createOpen by remember { mutableStateOf(false) }
    var editContainer by remember { mutableStateOf<WindowsEngine.WineContainer?>(null) }
    var askNotif by remember { mutableStateOf(false) }
    var pendingInstallAfter by remember { mutableStateOf<(() -> Unit)?>(null) }
    var scanTick by remember { mutableStateOf(0) }

    fun refreshContainers() {
        containers = WindowsEngine.ensureContainers(c)
        active = WindowsEngine.activeContainer(c)
    }

    fun refreshRuntime() {
        runtimeReady = WindowsEngine.ready(c)
        missing = WindowsEngine.missingPaths(c)
    }

    fun refreshApps() {
        apps = WindowsEngine.apps(c)
    }

    fun scanInstalled() {
        val cont = active
        if (cont == null || !WindowsEngine.ready(c) || !WindowsEngine.bottleReady(c, cont)) {
            installed = emptyList()
            scanning = false
            return
        }
        scanning = true
        val id = cont.id
        scope.launch {
            val list = withContext(Dispatchers.IO) { runCatching { WindowsEngine.installedApps(c, cont) }.getOrDefault(emptyList()) }
            if (WindowsEngine.activeContainer(c)?.id == id) installed = list
            scanning = false
        }
    }

    fun installNow(after: (() -> Unit)? = null) {
        if (installing) return
        scope.launch {
            installing = true
            error = null
            installProgress = 0f
            installStep = "box64"
            val res = runCatching {
                withContext(Dispatchers.IO) {
                    WindowsEngine.install(c) { p, step ->
                        main.post { installProgress = p; installStep = step }
                    }
                }
            }
            installing = false
            runtimeReady = WindowsEngine.ready(c)
            missing = WindowsEngine.missingPaths(c)
            installProgress = null
            refreshContainers()
            res.onSuccess {
                WindowsNotify.done(c, fr, true)
                onToast(if (fr) "Runtime Windows installé. Le conteneur est prêt." else "Windows runtime installed. The container is ready.")
                after?.invoke()
                scanInstalled()
            }
            res.onFailure {
                val msg = it.message ?: it.javaClass.simpleName
                error = msg
                pendingLaunch = null
                WindowsNotify.done(c, fr, false)
                onToast((if (fr) "Installation du runtime impossible : " else "Runtime install failed: ") + msg)
            }
        }
    }

    fun requestInstall(after: (() -> Unit)? = null) {
        if (installing || blocked) return
        if (!WindowsNotify.granted(c) && Build.VERSION.SDK_INT >= 33) {
            pendingInstallAfter = after
            askNotif = true
        } else {
            installNow(after)
        }
    }

    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { _ ->
        val after = pendingInstallAfter
        pendingInstallAfter = null
        installNow(after)
    }

    fun launchFile(file: File) {
        if (blocked) {
            onToast(if (fr) "Module Windows Incompatible avec ce téléphone." else "Windows module Incompatible with this phone.")
            return
        }
        if (!WindowsEngine.ready(c)) {
            pendingLaunch = file
            requestInstall {
                pendingLaunch?.let { f ->
                    pendingLaunch = null
                    sessionFile = f
                }
            }
            return
        }
        val miss = WindowsEngine.missingPaths(c)
        if (miss.isNotEmpty()) {
            missing = miss
            runtimeReady = false
            error = (if (fr) "Rootfs incomplet, chemins manquants : " else "Incomplete rootfs, missing paths: ") + miss.joinToString(", ")
            return
        }
        val cont = active ?: WindowsEngine.ensureContainers(c).firstOrNull()?.also {
            active = it
            containers = WindowsEngine.containers(c)
        }
        if (cont == null) {
            error = if (fr) "Créez un conteneur avant de lancer un programme." else "Create a container before starting a program."
            return
        }
        error = null
        sessionFile = file
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && !blocked) {
            scope.launch {
                busy = true
                val res = runCatching { WindowsEngine.importApp(c, uri) }
                busy = false
                res.onSuccess { f ->
                    refreshApps()
                    launchFile(f)
                }
                res.onFailure {
                    onToast((if (fr) "Import impossible : " else "Import failed: ") + (it.message ?: "?"))
                }
            }
        }
    }

    LaunchedEffect(active?.id, runtimeReady, scanTick) {
        scanInstalled()
    }

    val running = sessionFile
    if (running != null) {
        val cont = active ?: WindowsEngine.ensureContainers(c).first()
        WindowsSessionScreen(exe = running, container = cont, fr = fr, onClose = {
            sessionFile = null
            refreshRuntime()
            refreshContainers()
            refreshApps()
            scanInstalled()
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
                        EngineStatusBadge(verdict.label)
                    }
                    Text(
                        if (fr) "Le moteur est dans l'APK : Wine 10.10 (x86_64) exécuté par Box64 0.4.4, rootfs glibc aarch64, serveur X11 Xvfb et xdotool. Chaque programme tourne dans une vraie bottle (WINEPREFIX) et sa fenêtre s'affiche dans l'application."
                        else "The engine is inside the APK: Wine 10.10 (x86_64) run by Box64 0.4.4, an aarch64 glibc rootfs, the Xvfb X11 server and xdotool. Each program runs in a real bottle (WINEPREFIX) and its window is shown inside the app.",
                        color = Color(0xFF9AA8C7), fontSize = 12.sp,
                    )
                }
            }
        }
        if (blocked) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF2A1215))) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(if (fr) "Incompatible avec ce téléphone" else "Incompatible with this phone", fontWeight = FontWeight.SemiBold, color = Color(0xFFF87171))
                        Text(
                            if (fr) "Le module Windows ne peut pas démarrer sur ce téléphone : arm64, Android 12+, GPU Adreno ou Mali et 8 Go libres sont requis. Les téléchargements et le lancement sont désactivés."
                            else "The Windows module cannot start on this phone: arm64, Android 12+, an Adreno or Mali GPU and 8 GB free are required. Downloads and launching are disabled.",
                            color = Color(0xFF9AA8C7), fontSize = 12.sp,
                        )
                    }
                }
            }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF121A30))) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            if (runtimeReady) (if (fr) "Runtime Windows prêt" else "Windows runtime ready")
                            else (if (fr) "Runtime Windows non installé" else "Windows runtime not installed"),
                            fontWeight = FontWeight.SemiBold, color = Color(0xFFE8EEF9), modifier = Modifier.weight(1f),
                        )
                        EngineStatusBadge(if (runtimeReady) "Compatible" else "Peut fonctionner")
                    }
                    if (runtimeReady) {
                        Text(
                            if (missing.isEmpty()) (if (fr) "Chemins du rootfs vérifiés : Wine, Box64, loader, Xvfb, xdotool et bibliothèques." else "Rootfs paths checked: Wine, Box64, loader, Xvfb, xdotool and libraries.")
                            else (if (fr) "Chemins manquants : " else "Missing paths: ") + missing.joinToString(", "),
                            color = if (missing.isEmpty()) Color(0xFF4ADE80) else Color(0xFFF87171), fontSize = 12.sp,
                        )
                        Text(
                            (if (fr) "Conteneurs : " else "Containers: ") + containers.size + " · " +
                                (if (fr) "runtime " else "runtime ") + formatBytes(WindowsEngine.usedBytes(c)) + " · " +
                                (if (fr) "bottles " else "bottles ") + formatBytes(WindowsEngine.containersBytes(c)),
                            color = Color(0xFF6B7280), fontSize = 11.sp,
                        )
                    } else {
                        Text(
                            if (fr) "L'installation extrait Wine 10.10, Box64 0.4.4 et le serveur X11 dans l'espace privé de Multi-Android (≈ 690 Mo). Aucune application externe n'est nécessaire."
                            else "Installation extracts Wine 10.10, Box64 0.4.4 and the X11 server into Multi-Android's private storage (≈ 690 MB). No external app is needed.",
                            color = Color(0xFF9AA8C7), fontSize = 12.sp,
                        )
                    }
                    if (installing) {
                        val p = installProgress
                        if (p != null) LinearProgressIndicator(progress = { p.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                        else LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Text(
                            stepLabel(fr, installStep) + (installProgress?.let { " ${(it.coerceIn(0f, 1f) * 100).toInt()} %" } ?: ""),
                            color = Color(0xFF9AA8C7), fontSize = 12.sp,
                        )
                    }
                    error?.let { Text(it, color = Color(0xFFF87171), fontSize = 12.sp) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (!runtimeReady) {
                            Button(onClick = { requestInstall() }, enabled = !installing && !blocked) {
                                Text(if (fr) "Installer le runtime Windows (≈ 690 Mo)" else "Install the Windows runtime (≈ 690 MB)")
                            }
                        } else {
                            Button(onClick = { picker.launch(arrayOf("*/*")) }, enabled = !busy && !installing && !blocked) {
                                Text(if (fr) "Choisir un .exe ou un raccourci" else "Choose an .exe or a shortcut")
                            }
                            TextButton(onClick = { confirmReset = true }, enabled = !installing) {
                                Text(if (fr) "Réinitialiser le runtime" else "Reset the runtime")
                            }
                        }
                    }
                    if (!runtimeReady && missing.isNotEmpty() && WindowsEngine.rootfs(c).exists()) {
                        TextButton(onClick = { confirmReset = true }, enabled = !installing) {
                            Text(if (fr) "Réinitialiser le rootfs" else "Reset the rootfs")
                        }
                    }
                    if (busy) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            LinearProgressIndicator(Modifier.weight(1f))
                            Text(if (fr) "Import du programme…" else "Importing the program…", color = Color(0xFF9AA8C7), fontSize = 12.sp)
                        }
                    }
                    Text(
                        if (fr) "Formats acceptés : .exe, .msi, .bat, .cmd, .com et raccourcis .lnk ou .url. L'import passe par le sélecteur Android (SAF) : aucune permission de stockage n'est demandée pour les programmes Windows. Les fichiers sont copiés dans l'espace privé de l'application."
                        else "Accepted formats: .exe, .msi, .bat, .cmd, .com and .lnk or .url shortcuts. Import goes through Android's file picker (SAF): no storage permission is requested for Windows programs. Files are copied into the app's private storage.",
                        color = Color(0xFF6B7280), fontSize = 11.sp,
                    )
                }
            }
        }
        if (runtimeReady) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (fr) "Conteneurs Windows (bottles)" else "Windows containers (bottles)", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color(0xFFE8EEF9), modifier = Modifier.weight(1f))
                    TextButton(onClick = { createOpen = true }, enabled = !blocked && !installing) {
                        Text(if (fr) "Nouveau" else "New")
                    }
                }
            }
            if (containers.isEmpty()) {
                item {
                    Text(
                        if (fr) "Aucun conteneur. Touchez « Nouveau » pour créer une bottle." else "No container. Tap “New” to create a bottle.",
                        color = Color(0xFF9AA8C7), fontSize = 13.sp,
                    )
                }
            } else {
                items(containers, key = { it.id }) { cont ->
                    val isActive = active?.id == cont.id
                    val bottle = WindowsEngine.bottleReady(c, cont)
                    Card(colors = CardDefaults.cardColors(containerColor = if (isActive) Color(0xFF17233F) else Color(0xFF121A30))) {
                        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(cont.name, fontWeight = FontWeight.SemiBold, color = Color(0xFFE8EEF9), fontSize = 14.sp, modifier = Modifier.weight(1f))
                                if (isActive) EngineStatusBadge("Actif")
                            }
                            Text(
                                (if (fr) "Résolution : " else "Resolution: ") + cont.resolution + " · " +
                                    (if (fr) "Box64 : " else "Box64: ") + presetLabel(fr, cont.preset) + " · " +
                                    (if (cont.virtualDesktop) (if (fr) "bureau virtuel" else "virtual desktop") else (if (fr) "fenêtres natives" else "native windows")),
                                color = Color(0xFF9AA8C7), fontSize = 12.sp,
                            )
                            Text(
                                if (bottle) (if (fr) "Bottle initialisée" else "Bottle initialized") else (if (fr) "Bottle créée au premier lancement" else "Bottle created on first start"),
                                color = Color(0xFF6B7280), fontSize = 11.sp,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (!isActive) {
                                    Button(
                                        onClick = {
                                            WindowsEngine.selectContainer(c, cont.id)
                                            active = cont
                                            scanTick++
                                        },
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                    ) { Text(if (fr) "Utiliser" else "Use") }
                                }
                                OutlinedButton(onClick = { editContainer = cont }, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)) {
                                    Text(if (fr) "Réglages" else "Settings")
                                }
                                TextButton(onClick = { confirmDelete = cont }) {
                                    Text(if (fr) "Supprimer" else "Delete")
                                }
                            }
                        }
                    }
                }
            }
            item {
                Text(if (fr) "Programmes et raccourcis importés" else "Imported programs and shortcuts", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color(0xFFE8EEF9))
            }
            if (apps.isEmpty()) {
                item {
                    Text(
                        if (fr) "Aucun programme importé. Touchez « Choisir un .exe ou un raccourci » : le fichier est copié ici et démarre dans le conteneur actif."
                        else "No program imported yet. Tap “Choose an .exe or a shortcut”: the file is copied here and starts in the active container.",
                        color = Color(0xFF9AA8C7), fontSize = 13.sp,
                    )
                }
            } else {
                items(apps, key = { it.absolutePath }) { file ->
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF121A30))) {
                        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(file.name, fontWeight = FontWeight.SemiBold, color = Color(0xFFE8EEF9), fontSize = 13.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.weight(1f))
                                EngineStatusBadge("Compatible")
                            }
                            Text(formatBytes(file.length()), color = Color(0xFF9AA8C7), fontSize = 11.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Button(
                                    onClick = { launchFile(file) },
                                    enabled = !blocked && !installing,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                ) { Text(if (fr) "Démarrer" else "Start") }
                                TextButton(onClick = { if (WindowsEngine.removeApp(file)) refreshApps() }) {
                                    Text(if (fr) "Supprimer" else "Remove")
                                }
                            }
                        }
                    }
                }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (fr) "Applications installées dans le conteneur" else "Applications installed in the container", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color(0xFFE8EEF9), modifier = Modifier.weight(1f))
                    TextButton(onClick = { scanTick++ }, enabled = active != null && !scanning) {
                        Text(if (fr) "Actualiser" else "Refresh")
                    }
                }
            }
            item {
                val cont = active
                Text(
                    when {
                        cont == null -> if (fr) "Aucun conteneur actif." else "No active container."
                        !WindowsEngine.bottleReady(c, cont) -> if (fr) "La bottle de « ${cont.name} » n'est pas encore initialisée. Lancez un programme : Wine la crée au premier démarrage." else "The bottle of “${cont.name}” is not initialized yet. Start a program: Wine creates it on first start."
                        scanning -> if (fr) "Recherche des applications installées…" else "Looking for installed applications…"
                        installed.isEmpty() -> if (fr) "Aucune application installée trouvée dans « ${cont.name} » (menu Démarrer et Program Files)." else "No installed application found in “${cont.name}” (Start menu and Program Files)."
                        else -> (if (fr) installed.size.toString() + " application(s) trouvée(s) dans « " else installed.size.toString() + " application(s) found in “") + cont.name + "”."
                    },
                    color = Color(0xFF9AA8C7), fontSize = 12.sp,
                )
            }
            if (scanning) {
                item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            } else {
                items(installed, key = { it.file.absolutePath }) { app ->
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF121A30))) {
                        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(app.name, fontWeight = FontWeight.SemiBold, color = Color(0xFFE8EEF9), fontSize = 13.sp, modifier = Modifier.weight(1f))
                                EngineStatusBadge("Compatible")
                            }
                            Text(
                                (if (app.shortcut) (if (fr) "Raccourci du menu Démarrer" else "Start menu shortcut") else (if (fr) "Programme" else "Program")) +
                                    if (app.folder.isNotBlank()) " · " + app.folder else "",
                                color = Color(0xFF9AA8C7), fontSize = 11.sp,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Button(
                                    onClick = { launchFile(app.file) },
                                    enabled = !blocked && !installing && active != null,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                ) { Text(if (fr) "Démarrer" else "Start") }
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }

    if (createOpen) {
        ContainerDialog(
            fr = fr, accent = accent, initial = null,
            onDismiss = { createOpen = false },
            onSave = { name, w, h, preset, vd ->
                createOpen = false
                scope.launch {
                    val created = withContext(Dispatchers.IO) { WindowsEngine.createContainer(c, name, w, h, preset, vd) }
                    refreshContainers()
                    active = created
                    scanTick++
                }
            },
        )
    }
    editContainer?.let { cont ->
        ContainerDialog(
            fr = fr, accent = accent, initial = cont,
            onDismiss = { editContainer = null },
            onSave = { name, w, h, preset, vd ->
                editContainer = null
                scope.launch {
                    withContext(Dispatchers.IO) {
                        WindowsEngine.updateContainer(c, cont.copy(name = name, width = w, height = h, preset = preset, virtualDesktop = vd))
                    }
                    refreshContainers()
                    scanTick++
                }
            },
        )
    }
    confirmDelete?.let { cont ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text(if (fr) "Supprimer le conteneur « ${cont.name} » ?" else "Delete the container “${cont.name}”?") },
            text = {
                Text(
                    if (fr) "La bottle (WINEPREFIX) de ce conteneur est supprimée de l'espace privé, avec les programmes installés dedans. Les fichiers .exe et raccourcis importés sont conservés."
                    else "This container's bottle (WINEPREFIX) is removed from private storage, with the programs installed inside. Imported .exe files and shortcuts are kept.",
                )
            },
            confirmButton = {
                Button(onClick = {
                    confirmDelete = null
                    scope.launch {
                        withContext(Dispatchers.IO) { WindowsEngine.deleteContainer(c, cont.id) }
                        if (active?.id == cont.id) installed = emptyList()
                        refreshContainers()
                        onToast(if (fr) "Conteneur supprimé." else "Container deleted.")
                        scanTick++
                    }
                }) { Text(if (fr) "Supprimer" else "Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text(if (fr) "Annuler" else "Cancel") } },
        )
    }
    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text(if (fr) "Réinitialiser le runtime Windows ?" else "Reset the Windows runtime?") },
            text = {
                Text(
                    if (fr) "Le rootfs Wine/Box64 et le serveur X11 sont supprimés de l'espace privé. Les fichiers .exe importés et les conteneurs (bottles) sont conservés ; le runtime est à réinstaller."
                    else "The Wine/Box64 rootfs and the X11 server are removed from private storage. Imported .exe files and containers (bottles) are kept; the runtime must be installed again.",
                )
            },
            confirmButton = {
                Button(onClick = {
                    confirmReset = false
                    scope.launch {
                        withContext(Dispatchers.IO) { WindowsEngine.reset(c) }
                        refreshRuntime()
                        installed = emptyList()
                        onToast(if (fr) "Runtime Windows réinitialisé." else "Windows runtime reset.")
                    }
                }) { Text(if (fr) "Réinitialiser" else "Reset") }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text(if (fr) "Annuler" else "Cancel") } },
        )
    }
    if (askNotif) {
        AlertDialog(
            onDismissRequest = {
                askNotif = false
                val after = pendingInstallAfter
                pendingInstallAfter = null
                installNow(after)
            },
            title = { Text(if (fr) "Notifications" else "Notifications") },
            text = {
                Text(
                    if (fr) "Multi-Android peut vous prévenir à la fin de l'installation du runtime Windows. Sans cette autorisation, l'installation se fait de la même façon et la progression reste affichée dans l'application."
                    else "Multi-Android can tell you when the Windows runtime installation is done. Without this permission, the installation works the same and progress stays visible inside the app.",
                )
            },
            confirmButton = {
                Button(onClick = {
                    askNotif = false
                    notifLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                }) { Text(if (fr) "Autoriser" else "Allow") }
            },
            dismissButton = {
                TextButton(onClick = {
                    askNotif = false
                    val after = pendingInstallAfter
                    pendingInstallAfter = null
                    installNow(after)
                }) { Text(if (fr) "Sans notifications" else "Without notifications") }
            },
        )
    }
}

@Composable
private fun ContainerDialog(
    fr: Boolean,
    accent: Color,
    initial: WindowsEngine.WineContainer?,
    onDismiss: () -> Unit,
    onSave: (String, Int, Int, String, Boolean) -> Unit,
) {
    var name by remember(initial?.id) { mutableStateOf(initial?.name ?: "") }
    var width by remember(initial?.id) { mutableStateOf(initial?.width ?: 1024) }
    var height by remember(initial?.id) { mutableStateOf(initial?.height ?: 768) }
    var preset by remember(initial?.id) { mutableStateOf(initial?.preset ?: "default") }
    var virtualDesktop by remember(initial?.id) { mutableStateOf(initial?.virtualDesktop ?: true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) (if (fr) "Nouveau conteneur Windows" else "New Windows container") else (if (fr) "Réglages du conteneur" else "Container settings")) },
        text = {
            Column(
                Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(48) },
                    label = { Text(if (fr) "Nom du conteneur" else "Container name") },
                    placeholder = { Text(if (fr) "Mes applications Windows" else "My Windows applications") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(if (fr) "Résolution de l'écran" else "Screen resolution", color = Color(0xFF9AA8C7), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                for (row in WindowsEngine.RESOLUTIONS.chunked(3)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        for (r in row) {
                            val selected = r.width == width && r.height == height
                            if (selected) {
                                Button(onClick = { width = r.width; height = r.height }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) {
                                    Text(r.text, fontSize = 12.sp)
                                }
                            } else {
                                OutlinedButton(onClick = { width = r.width; height = r.height }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) {
                                    Text(r.text, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
                Text(if (fr) "Profil Box64" else "Box64 profile", color = Color(0xFF9AA8C7), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    for (p in WindowsEngine.PRESETS) {
                        if (p == preset) {
                            Button(onClick = { preset = p }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) { Text(presetLabel(fr, p), fontSize = 12.sp) }
                        } else {
                            OutlinedButton(onClick = { preset = p }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) { Text(presetLabel(fr, p), fontSize = 12.sp) }
                        }
                    }
                }
                Text(
                    when (preset) {
                        "stable" -> if (fr) "Stable : traductions Box64 prudentes, pour les programmes qui plantent avec les réglages rapides." else "Stable: cautious Box64 translations, for programs that crash with fast settings."
                        "fast" -> if (fr) "Rapide : traductions Box64 agressives, plus rapides sur les jeux et les gros programmes." else "Fast: aggressive Box64 translations, faster on games and large programs."
                        else -> if (fr) "Par défaut : réglages Box64 de Winlator (fichier box64.box64rc)." else "Default: Winlator's Box64 settings (box64.box64rc file)."
                    },
                    color = Color(0xFF6B7280), fontSize = 11.sp,
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (fr) "Bureau virtuel Wine" else "Wine virtual desktop", color = Color(0xFF9AA8C7), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    if (virtualDesktop) {
                        Button(onClick = { virtualDesktop = false }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) { Text(if (fr) "Activé" else "Enabled", fontSize = 12.sp) }
                    } else {
                        OutlinedButton(onClick = { virtualDesktop = true }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) { Text(if (fr) "Désactivé" else "Disabled", fontSize = 12.sp) }
                    }
                }
                Text(
                    if (virtualDesktop) (if (fr) "Les programmes s'affichent dans un bureau Wine à la résolution choisie : les jeux plein écran restent dans l'écran de l'application." else "Programs open in a Wine desktop at the chosen resolution: fullscreen games stay inside the app screen.")
                    else (if (fr) "Chaque programme ouvre ses propres fenêtres à la taille de l'écran X11." else "Each program opens its own windows at the size of the X11 screen."),
                    color = Color(0xFF6B7280), fontSize = 11.sp,
                )
                Text(
                    if (fr) "L'identifiant du conteneur et sa bottle sont dans l'espace privé de Multi-Android."
                    else "The container id and its bottle live in Multi-Android's private storage.",
                    color = Color(0xFF6B7280), fontSize = 11.sp,
                )
            }
        },
        confirmButton = {
            Button(onClick = { onSave(name, width, height, preset, virtualDesktop) }) {
                Text(if (initial == null) (if (fr) "Créer" else "Create") else (if (fr) "Enregistrer" else "Save"))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(if (fr) "Annuler" else "Cancel") } },
    )
}

@Composable
private fun EngineStatusBadge(text: String) {
    val color = when (text) {
        "Compatible", "Actif" -> Color(0xFF4ADE80)
        "Peut fonctionner" -> Color(0xFFFBBF24)
        "Incompatible" -> Color(0xFFF87171)
        else -> Color(0xFF818CF8)
    }
    Surface(color = color.copy(alpha = 0.16f), shape = RoundedCornerShape(6.dp)) {
        Text(text, color = color, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp))
    }
}
