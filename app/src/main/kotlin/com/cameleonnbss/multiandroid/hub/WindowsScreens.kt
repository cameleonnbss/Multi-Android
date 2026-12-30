package com.cameleonnbss.multiandroid.hub

import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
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

private fun stepLabel(fr: Boolean, step: String): String = when (step) {
    "box64" -> if (fr) "Extraction de Box64…" else "Extracting Box64…"
    "wine" -> if (fr) "Extraction du runtime Wine et du rootfs (≈ 650 Mo)…" else "Extracting the Wine runtime and rootfs (≈ 650 MB)…"
    "xserver" -> if (fr) "Extraction de l'affichage X11 (Xvfb, xdotool)…" else "Extracting the X11 display (Xvfb, xdotool)…"
    "finish" -> if (fr) "Préparation de la bottle…" else "Preparing the bottle…"
    else -> if (fr) "Terminé." else "Done."
}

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
    var runtimeReady by remember { mutableStateOf(WindowsEngine.ready(c)) }
    var installing by remember { mutableStateOf(false) }
    var installProgress by remember { mutableStateOf<Float?>(null) }
    var installStep by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var apps by remember { mutableStateOf(WindowsEngine.apps(c)) }
    var busy by remember { mutableStateOf(false) }
    var sessionFile by remember { mutableStateOf<File?>(null) }
    var pendingLaunch by remember { mutableStateOf<File?>(null) }
    var confirmReset by remember { mutableStateOf(false) }

    fun refreshApps() { apps = WindowsEngine.apps(c) }

    fun install(after: (() -> Unit)? = null) {
        if (installing) return
        scope.launch {
            installing = true
            error = null
            installProgress = 0f
            val res = runCatching {
                withContext(Dispatchers.IO) {
                    WindowsEngine.install(c) { p, step ->
                        main.post { installProgress = p; installStep = step }
                    }
                }
            }
            installing = false
            runtimeReady = WindowsEngine.ready(c)
            installProgress = null
            res.onSuccess {
                onToast(if (fr) "Runtime Windows installé. La bottle est prête." else "Windows runtime installed. The bottle is ready.")
                after?.invoke()
            }
            res.onFailure {
                error = it.message ?: it.javaClass.simpleName
                pendingLaunch = null
                onToast((if (fr) "Installation du runtime impossible : " else "Runtime install failed: ") + error)
            }
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && !blocked) {
            scope.launch {
                busy = true
                val res = runCatching { WindowsEngine.importApp(c, uri) }
                busy = false
                res.onSuccess { f ->
                    val n = f.name.lowercase()
                    if (!(n.endsWith(".exe") || n.endsWith(".msi") || n.endsWith(".bat") || n.endsWith(".cmd") || n.endsWith(".com"))) {
                        f.delete()
                        refreshApps()
                        onToast(if (fr) "Choisissez un programme Windows (.exe, .msi, .bat, .cmd)." else "Choose a Windows program (.exe, .msi, .bat, .cmd).")
                        return@launch
                    }
                    refreshApps()
                    if (!WindowsEngine.ready(c)) {
                        pendingLaunch = f
                        install { pendingLaunch?.let { sessionFile = it; pendingLaunch = null } }
                    } else {
                        sessionFile = f
                    }
                }
                res.onFailure { onToast((if (fr) "Import impossible : " else "Import failed: ") + (it.message ?: "?")) }
            }
        }
    }

    val running = sessionFile
    if (running != null) {
        WindowsSessionScreen(exe = running, fr = fr, onClose = {
            sessionFile = null
            runtimeReady = WindowsEngine.ready(c)
            refreshApps()
        })
        return
    }

    val module = remember { Engines.of("windows") }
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
                        EngineStatusBadge(verdict.label)
                    }
                    Text(
                        if (fr) "Le moteur est dans l'APK : Wine 10.10 (x86_64) exécuté par Box64 0.4.4, rootfs glibc aarch64, serveur X11 Xvfb 21.1.7 et xdotool. Box64 traduit le code x86_64 vers arm64 et Wine fournit les API Windows sur le noyau Linux d'Android, sans root ni noyau modifié. Chaque programme tourne dans une vraie bottle (WINEPREFIX) et sa fenêtre s'affiche dans l'application."
                        else "The engine is inside the APK: Wine 10.10 (x86_64) run by Box64 0.4.4, an aarch64 glibc rootfs, the Xvfb 21.1.7 X11 server and xdotool. Box64 translates x86_64 code to arm64 and Wine provides the Windows APIs on Android's Linux kernel, with no root and no custom kernel. Each program runs in a real bottle (WINEPREFIX) and its window is shown inside the app.",
                        color = Color(0xFFA9B4C4), fontSize = 12.sp,
                    )
                }
            }
        }
        if (blocked) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF2A1215))) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(if (fr) "Incompatible avec ce téléphone" else "Incompatible with this phone", fontWeight = FontWeight.SemiBold, color = Color(0xFFFF6B6B))
                        Text(
                            if (fr) "Le module Windows ne peut pas démarrer sur ce téléphone : arm64, Android 12+, GPU Adreno ou Mali et 8 Go libres sont requis."
                            else "The Windows module cannot start on this phone: arm64, Android 12+, an Adreno or Mali GPU and 8 GB free are required.",
                            color = Color(0xFFA9B4C4), fontSize = 12.sp,
                        )
                    }
                }
            }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF161B22))) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            if (runtimeReady) (if (fr) "Runtime Windows prêt" else "Windows runtime ready")
                            else (if (fr) "Runtime Windows non installé" else "Windows runtime not installed"),
                            fontWeight = FontWeight.SemiBold, color = Color(0xFFE6EDF3), modifier = Modifier.weight(1f),
                        )
                        EngineStatusBadge(if (runtimeReady) "Compatible" else "Peut fonctionner")
                    }
                    if (runtimeReady) {
                        Text(
                            (if (fr) "Bottle : " else "Bottle: ") + WindowsEngine.bottle(c).path
                                + (if (WindowsEngine.bottleReady(c)) (if (fr) " · initialisée" else " · initialized") else (if (fr) " · créée au premier lancement" else " · created on first start")),
                            color = Color(0xFFA9B4C4), fontSize = 11.sp, fontFamily = FontFamily.Monospace,
                        )
                        Text(
                            (if (fr) "Espace utilisé par le runtime : " else "Runtime disk use: ") + formatBytes(WindowsEngine.usedBytes(c)),
                            color = Color(0xFF6B7280), fontSize = 11.sp,
                        )
                    }
                    if (installing) {
                        val p = installProgress
                        if (p != null) LinearProgressIndicator(progress = { p.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                        else LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Text(
                            stepLabel(fr, installStep) + (installProgress?.let { " ${(it.coerceIn(0f, 1f) * 100).toInt()} %" } ?: ""),
                            color = Color(0xFFA9B4C4), fontSize = 12.sp,
                        )
                    }
                    error?.let { Text(it, color = Color(0xFFFF6B6B), fontSize = 12.sp) }
                    if (!runtimeReady) {
                        Button(onClick = { install() }, enabled = !installing && !blocked) {
                            Text(if (fr) "Installer le runtime Windows (≈ 690 Mo)" else "Install the Windows runtime (≈ 690 MB)")
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Button(onClick = { picker.launch(arrayOf("*/*")) }, enabled = !busy && !installing && !blocked) {
                            Text(if (fr) "Choisir un .exe et lancer" else "Choose an .exe and start")
                        }
                        if (runtimeReady) {
                            TextButton(onClick = { confirmReset = true }, enabled = !installing) {
                                Text(if (fr) "Réinitialiser le runtime" else "Reset the runtime")
                            }
                        }
                    }
                    if (busy) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            LinearProgressIndicator(Modifier.weight(1f))
                            Text(if (fr) "Import du programme…" else "Importing the program…", color = Color(0xFFA9B4C4), fontSize = 12.sp)
                        }
                    }
                    Text(
                        if (fr) "Vous pouvez aussi installer le runtime d'abord, puis choisir votre .exe. Le programme est copié dans l'espace privé de Multi-Android, puis Wine le lance. Sans X11 actif, Wine affiche « cannot open display » : le message réel est montré dans l'écran du programme."
                        else "You can also install the runtime first, then choose your .exe. The program is copied into Multi-Android's private storage, then Wine starts it. If X11 is not running, Wine prints “cannot open display”: the real message is shown on the program screen.",
                        color = Color(0xFF6B7280), fontSize = 11.sp,
                    )
                }
            }
        }
        item {
            Text(if (fr) "Programmes Windows" else "Windows programs", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color(0xFFE6EDF3))
        }
        if (apps.isEmpty()) {
            item {
                Text(
                    if (fr) "Aucun programme importé. Touchez « Choisir un .exe et lancer » : il est copié ici et démarre tout de suite."
                    else "No program imported yet. Tap “Choose an .exe and start”: it is copied here and starts at once.",
                    color = Color(0xFFA9B4C4), fontSize = 13.sp,
                )
            }
        } else {
            items(apps, key = { it.absolutePath }) { file ->
                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF161B22))) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(file.name, fontWeight = FontWeight.SemiBold, color = Color(0xFFE6EDF3), fontSize = 13.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.weight(1f))
                            EngineStatusBadge("Compatible")
                        }
                        Text(formatBytes(file.length()), color = Color(0xFFA9B4C4), fontSize = 11.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Button(
                                onClick = {
                                    if (!WindowsEngine.ready(c)) {
                                        pendingLaunch = file
                                        install { pendingLaunch?.let { sessionFile = it; pendingLaunch = null } }
                                    } else sessionFile = file
                                },
                                enabled = !blocked && !installing,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            ) { Text(if (fr) "Démarrer" else "Start") }
                            TextButton(onClick = { if (file.delete()) refreshApps() }) { Text(if (fr) "Supprimer" else "Remove") }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text(if (fr) "Réinitialiser le runtime Windows ?" else "Reset the Windows runtime?") },
            text = {
                Text(
                    if (fr) "Le rootfs Wine, la bottle et le serveur X11 sont supprimés de l'espace privé. Les .exe importés sont conservés."
                    else "The Wine rootfs, the bottle and the X11 server are removed from private storage. Imported .exe files are kept.",
                )
            },
            confirmButton = {
                Button(onClick = {
                    confirmReset = false
                    scope.launch {
                        withContext(Dispatchers.IO) { WindowsEngine.reset(c) }
                        runtimeReady = WindowsEngine.ready(c)
                        onToast(if (fr) "Runtime Windows réinitialisé." else "Windows runtime reset.")
                    }
                }) { Text(if (fr) "Réinitialiser" else "Reset") }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text(if (fr) "Annuler" else "Cancel") } },
        )
    }
}

@Composable
private fun EngineStatusBadge(text: String) {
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

/** Shows the Xvfb framebuffer of the Wine session, sends taps as clicks and shows Wine's real output and errors. */
@Composable
fun WindowsSessionScreen(exe: File, fr: Boolean, onClose: () -> Unit) {
    val c = LocalContext.current
    val main = remember { Handler(Looper.getMainLooper()) }
    var attempt by remember { mutableStateOf(0) }
    var running by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf(if (fr) "Démarrage de l'affichage X11…" else "Starting the X11 display…") }
    var log by remember { mutableStateOf("") }
    var frame by remember { mutableStateOf<Bitmap?>(null) }
    var showLog by remember { mutableStateOf(false) }
    var ended by remember { mutableStateOf(false) }
    val logBuf = remember { StringBuilder() }
    val procRef = remember { mutableStateOf<Process?>(null) }

    fun append(line: String) {
        synchronized(logBuf) {
            logBuf.append(line).append('\n')
            if (logBuf.length > 14000) logBuf.delete(0, logBuf.length - 14000)
            val text = logBuf.toString()
            main.post { log = text }
        }
    }

    fun runProcess(cmd: List<String>, env: Map<String, String>, timeoutMs: Long = 0L): Int {
        val pb = ProcessBuilder(cmd).directory(WindowsEngine.rootfs(c))
        pb.environment().putAll(env)
        pb.redirectErrorStream(true)
        val p = pb.start()
        procRef.value = p
        val reader = Thread {
            runCatching {
                p.inputStream.bufferedReader().use { br ->
                    while (true) {
                        val line = br.readLine() ?: break
                        append(line)
                    }
                }
            }
        }
        reader.isDaemon = true
        reader.start()
        if (timeoutMs > 0) {
            if (!p.waitFor(timeoutMs, TimeUnit.MILLISECONDS)) {
                p.destroyForcibly()
                append(if (fr) "[Multi-Android] délai dépassé pour : ${cmd.lastOrNull() ?: ""}" else "[Multi-Android] timed out: ${cmd.lastOrNull() ?: ""}")
                reader.join(500)
                return -1
            }
        } else {
            p.waitFor()
        }
        reader.join(500)
        return runCatching { p.exitValue() }.getOrDefault(-1)
    }

    fun stopAll() {
        runCatching { procRef.value?.destroy() }
        runCatching { procRef.value?.destroyForcibly() }
        XvfbRunner.stop()
    }

    LaunchedEffect(exe.absolutePath, attempt) {
        withContext(Dispatchers.IO) {
            synchronized(logBuf) { logBuf.setLength(0) }
            main.post {
                running = true
                ended = false
                error = null
                log = ""
                frame = null
                status = if (fr) "Démarrage de l'affichage X11…" else "Starting the X11 display…"
            }

            // 1. Real X11 display: Xvfb in the glibc rootfs, through proot.
            XvfbRunner.start(c) { line -> append("[X11] $line") }
            val fb = WindowsEngine.framebuffer(c)
            var waited = 0
            while (waited < 150 && !XvfbRunner.running()) {
                Thread.sleep(100); waited++
            }
            var ready = false
            val start = System.currentTimeMillis()
            while (System.currentTimeMillis() - start < 30000) {
                if (!XvfbRunner.running()) break
                if (fb.exists() && fb.length() > 100) { ready = true; break }
                Thread.sleep(200)
            }
            if (!ready) {
                val tail = synchronized(logBuf) { logBuf.toString().trim().takeLast(1800) }
                val reason = if (XvfbRunner.running()) {
                    if (fr) "Le serveur X11 (Xvfb) n'a pas créé son écran dans le temps prévu." else "The X11 server (Xvfb) did not create its screen in time."
                } else {
                    if (fr) "Le serveur X11 (Xvfb) s'est arrêté. Wine ne peut pas ouvrir de fenêtre sans affichage X11." else "The X11 server (Xvfb) stopped. Wine cannot open a window without an X11 display."
                }
                main.post {
                    error = reason + if (tail.isBlank()) "" else "\n\n$tail"
                    running = false
                }
                XvfbRunner.stop()
                return@withContext
            }

            // 2. Real bottle: Wine creates the prefix once.
            if (!WindowsEngine.bottleReady(c)) {
                main.post { status = if (fr) "Création de la bottle Windows (wineboot)…" else "Creating the Windows bottle (wineboot)…" }
                append("[Multi-Android] " + (if (fr) "wineboot -u (première initialisation de la bottle)" else "wineboot -u (first bottle initialization)"))
                runProcess(WindowsEngine.winebootCommand(c), WindowsEngine.wineEnv(c), 240_000L)
            }

            // 3. The Windows program itself.
            main.post { status = if (fr) "Lancement de ${exe.name}…" else "Starting ${exe.name}…" }
            append("[Multi-Android] " + (if (fr) "Commande : " else "Command: ") + WindowsEngine.wineAppCommand(c, exe).joinToString(" "))
            val code = try {
                runProcess(WindowsEngine.wineAppCommand(c, exe), WindowsEngine.wineEnv(c), 0L)
            } catch (e: Throwable) {
                val tail = synchronized(logBuf) { logBuf.toString().trim().takeLast(1500) }
                val msg = (e.message ?: e.javaClass.simpleName + " (errno)") + "\n" + (if (fr) "Wine n'a pas pu être lancé par Box64." else "Wine could not be started by Box64.")
                main.post { error = msg + if (tail.isBlank()) "" else "\n\n$tail"; running = false }
                XvfbRunner.stop()
                return@withContext
            }
            append("[Multi-Android] " + (if (fr) "Le programme s'est terminé avec le code $code." else "The program ended with code $code."))
            main.post {
                ended = true
                running = false
                status = if (fr) "Le programme s'est terminé (code $code)." else "The program ended (code $code)."
                if (code != 0) {
                    val tail = synchronized(logBuf) { logBuf.toString().trim().takeLast(1800) }
                    error = if (tail.isBlank()) {
                        if (fr) "Wine a quitté avec le code $code sans message. Vérifiez que le fichier est un programme Windows valide (x86/x86_64)."
                        else "Wine exited with code $code and no message. Check that the file is a valid Windows program (x86/x86_64)."
                    } else tail
                }
            }
        }
    }

    LaunchedEffect(exe.absolutePath, attempt) {
        while (running) {
            val bmp = withContext(Dispatchers.IO) { readXwd(WindowsEngine.framebuffer(c)) }
            if (bmp != null) frame = bmp
            delay(200)
        }
    }

    DisposableEffect(Unit) { onDispose { stopAll() } }

    Column(
        Modifier.fillMaxSize().background(Color(0xFF0B0F14))
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = { stopAll(); onClose() }, contentPadding = PaddingValues(4.dp)) {
                Text("← " + (if (fr) "Module Windows" else "Windows module"), fontSize = 14.sp)
            }
            Column(Modifier.weight(1f)) {
                Text(exe.name, color = Color(0xFFE6EDF3), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace)
                Text(status, color = Color(0xFFA9B4C4), fontSize = 11.sp)
            }
            TextButton(onClick = { showLog = !showLog }, contentPadding = PaddingValues(4.dp)) {
                Text(if (fr) (if (showLog) "Écran" else "Console") else (if (showLog) "Screen" else "Console"), fontSize = 13.sp)
            }
        }
        val err = error
        if (err != null && !ended) {
            Column(
                Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(if (fr) "Le programme n'a pas pu démarrer" else "The program could not start", color = Color(0xFFFF6B6B), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF161B22))) {
                    Text(err, color = Color(0xFFE6EDF3), fontSize = 12.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.padding(12.dp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { attempt++; }) { Text(if (fr) "Réessayer" else "Try again") }
                    TextButton(onClick = { stopAll(); onClose() }) { Text(if (fr) "Retour" else "Back") }
                }
            }
        } else {
            Box(Modifier.weight(1f).fillMaxWidth().background(Color.Black)) {
                val f = frame
                if (f != null && !showLog) {
                    Image(
                        bitmap = f.asImageBitmap(),
                        contentDescription = "Wine",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize().pointerInput(f) {
                            detectTapGestures { off ->
                                val vw = size.width.toFloat()
                                val vh = size.height.toFloat()
                                val bw = f.width.toFloat()
                                val bh = f.height.toFloat()
                                if (vw > 0 && vh > 0 && bw > 0 && bh > 0) {
                                    val scale = minOf(vw / bw, vh / bh)
                                    val ox = (vw - bw * scale) / 2f
                                    val oy = (vh - bh * scale) / 2f
                                    val sx = ((off.x - ox) / scale).toInt().coerceIn(0, f.width - 1)
                                    val sy = ((off.y - oy) / scale).toInt().coerceIn(0, f.height - 1)
                                    kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch { WindowsEngine.click(c, sx, sy) }
                                }
                            }
                        },
                    )
                } else {
                    Column(
                        Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (showLog || f == null) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                LinearProgressIndicator(Modifier.weight(1f))
                                Text(status, color = Color(0xFFA9B4C4), fontSize = 12.sp)
                            }
                        }
                        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF161B22))) {
                            Text(
                                if (log.isBlank()) (if (fr) "En attente de la sortie de Wine…" else "Waiting for Wine output…") else log,
                                color = Color(0xFFE6EDF3), fontSize = 11.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.padding(12.dp),
                            )
                        }
                    }
                }
            }
            if (showLog && frame != null) {
                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF0B0F14)), shape = RoundedCornerShape(0.dp), modifier = Modifier.fillMaxWidth().height(220.dp)) {
                    Text(
                        if (log.isBlank()) (if (fr) "Aucune sortie de Wine." else "No Wine output.") else log,
                        color = Color(0xFFA9B4C4), fontSize = 11.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp),
                    )
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (fr) "Touchez l'écran : le clic est envoyé à Wine. Le clic est un clic gauche à la position touchée."
                    else "Touch the screen: the click is sent to Wine as a left click at that position.",
                    color = Color(0xFF6B7280), fontSize = 11.sp, modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { stopAll(); onClose() }) { Text(if (fr) "Fermer" else "Close") }
            }
        }
    }
}

/** Reads the XWD framebuffer that Xvfb keeps up to date in its -fbdir directory. */
private fun readXwd(file: File): Bitmap? {
    if (!file.exists() || file.length() < 100) return null
    return runCatching {
        RandomAccessFile(file, "r").use { f ->
            val h = ByteArray(100)
            f.readFully(h)
            fun u32(o: Int): Long =
                ((h[o].toLong() and 0xFF) shl 24) or ((h[o + 1].toLong() and 0xFF) shl 16) or
                    ((h[o + 2].toLong() and 0xFF) shl 8) or (h[o + 3].toLong() and 0xFF)
            val headerSize = u32(0).toInt()
            val w = u32(16).toInt()
            val hgt = u32(20).toInt()
            val byteOrder = u32(28).toInt()
            val bpp = u32(44).toInt()
            val bpl = u32(48).toInt()
            val rmask = u32(56).toInt()
            val gmask = u32(60).toInt()
            val bmask = u32(64).toInt()
            if (w <= 0 || hgt <= 0 || w > 4096 || hgt > 4096 || bpp != 32 || bpl < w * 4) return null
            val need = headerSize.toLong() + bpl.toLong() * hgt
            if (file.length() < need) return null
            f.seek(headerSize.toLong())
            val row = ByteArray(bpl)
            val pixels = IntArray(w * hgt)
            val rsh = Integer.numberOfTrailingZeros(rmask).coerceAtMost(31)
            val gsh = Integer.numberOfTrailingZeros(gmask).coerceAtMost(31)
            val bsh = Integer.numberOfTrailingZeros(bmask).coerceAtMost(31)
            val rmax = (rmask ushr rsh).coerceAtLeast(1)
            val gmax = (gmask ushr gsh).coerceAtLeast(1)
            val bmax = (bmask ushr bsh).coerceAtLeast(1)
            for (y in 0 until hgt) {
                f.readFully(row, 0, bpl)
                val base = y * w
                for (x in 0 until w) {
                    val o = x * 4
                    val p = if (byteOrder == 0) {
                        (row[o].toInt() and 0xFF) or ((row[o + 1].toInt() and 0xFF) shl 8) or
                            ((row[o + 2].toInt() and 0xFF) shl 16) or ((row[o + 3].toInt() and 0xFF) shl 24)
                    } else {
                        ((row[o].toInt() and 0xFF) shl 24) or ((row[o + 1].toInt() and 0xFF) shl 16) or
                            ((row[o + 2].toInt() and 0xFF) shl 8) or (row[o + 3].toInt() and 0xFF)
                    }
                    val r = (((p ushr rsh) and rmax) * 255) / rmax
                    val g = (((p ushr gsh) and gmax) * 255) / gmax
                    val b = (((p ushr bsh) and bmax) * 255) / bmax
                    pixels[base + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                }
            }
            Bitmap.createBitmap(pixels, w, hgt, Bitmap.Config.ARGB_8888)
        }
    }.getOrNull()
}
