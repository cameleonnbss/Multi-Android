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

/** Shows the Xvfb framebuffer of the Wine session, sends touch, mouse and keyboard input and shows Wine's real output. */
@Composable
fun WindowsSessionScreen(exe: File, container: WindowsEngine.WineContainer, fr: Boolean, onClose: () -> Unit) {
    val c = LocalContext.current
    val main = remember { Handler(Looper.getMainLooper()) }
    var attempt by remember { mutableStateOf(0) }
    var running by remember { mutableStateOf(true) }
    var ended by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf(if (fr) "Démarrage de l'affichage X11…" else "Starting the X11 display…") }
    var progress by remember { mutableStateOf<Float?>(0.02f) }
    var log by remember { mutableStateOf("") }
    var frame by remember { mutableStateOf<Bitmap?>(null) }
    var showLog by remember { mutableStateOf(false) }
    var showKeyboard by remember { mutableStateOf(false) }
    var typed by remember { mutableStateOf("") }
    var ctrlHeld by remember { mutableStateOf(false) }
    var altHeld by remember { mutableStateOf(false) }
    var shiftHeld by remember { mutableStateOf(false) }
    val logBuf = remember { StringBuilder() }
    val procRef = remember { AtomicReference<Process?>(null) }
    val stopFlag = remember { AtomicBoolean(false) }
    val prefixPath = remember(container.id) { WindowsEngine.prefix(c, container).path }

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
        procRef.set(p)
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
        try {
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
        } finally {
            procRef.compareAndSet(p, null)
        }
        reader.join(800)
        return runCatching { p.exitValue() }.getOrDefault(-1)
    }

    fun cleanup() {
        stopFlag.set(true)
        procRef.get()?.let { p ->
            runCatching { p.destroy() }
            runCatching { p.destroyForcibly() }
        }
        XvfbRunner.stop()
        WindowsInput.reset()
        val app = c.applicationContext
        val path = prefixPath
        Thread { WindowsEngine.stopProcesses(app, path, 1500L) }.apply { isDaemon = true; start() }
    }

    fun stopSession() {
        cleanup()
        main.post {
            running = false
            ended = true
            progress = null
            status = if (fr) "Programme arrêté." else "Program stopped."
        }
    }

    val activity = c as? Activity
    DisposableEffect(Unit) {
        runCatching { activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
        onDispose {
            runCatching { activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
            cleanup()
        }
    }

    LaunchedEffect(exe.absolutePath, attempt) {
        stopFlag.set(false)
        withContext(Dispatchers.IO) {
            WindowsInput.reset()
            synchronized(logBuf) { logBuf.setLength(0) }
            main.post {
                running = true
                ended = false
                error = null
                log = ""
                frame = null
                progress = 0.02f
                status = if (fr) "Démarrage de l'affichage X11…" else "Starting the X11 display…"
            }

            val missing = WindowsEngine.missingPaths(c)
            if (missing.isNotEmpty()) {
                main.post {
                    error = (if (fr) "Rootfs incomplet, chemins manquants : " else "Incomplete rootfs, missing paths: ") + missing.joinToString(", ")
                    running = false
                    progress = null
                }
                return@withContext
            }

            // 1. Real X11 display: Xvfb in the glibc rootfs, through proot.
            XvfbRunner.start(c, container.width, container.height) { line -> append("[X11] $line") }
            val fb = WindowsEngine.framebuffer(c)
            val start = System.currentTimeMillis()
            var ready = false
            while (System.currentTimeMillis() - start < 30000) {
                if (!XvfbRunner.running()) break
                if (fb.exists() && fb.length() > 100) {
                    ready = true
                    break
                }
                Thread.sleep(200)
            }
            if (stopFlag.get()) return@withContext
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
                    progress = null
                }
                XvfbRunner.stop()
                return@withContext
            }
            main.post {
                progress = 0.3f
                status = if (fr) "Affichage X11 prêt (${container.resolution})." else "X11 display ready (${container.resolution})."
            }

            val env = WindowsEngine.wineEnv(c, container)

            // 2. Real bottle: Wine creates the prefix once.
            if (!WindowsEngine.bottleReady(c, container)) {
                main.post {
                    progress = 0.5f
                    status = if (fr) "Création de la bottle Windows (wineboot)…" else "Creating the Windows bottle (wineboot)…"
                }
                append("[Multi-Android] " + (if (fr) "wineboot -u (première initialisation de la bottle « ${container.name} »)" else "wineboot -u (first initialization of the bottle “${container.name}”)"))
                val bootCode = runProcess(WindowsEngine.winebootCommand(c), env, 240_000L)
                if (stopFlag.get()) return@withContext
                if (bootCode != 0 || !WindowsEngine.bottleReady(c, container)) {
                    val tail = synchronized(logBuf) { logBuf.toString().trim().takeLast(1800) }
                    main.post {
                        error = (if (fr) "Wine n'a pas pu créer la bottle (code $bootCode)." else "Wine could not create the bottle (code $bootCode).") +
                            if (tail.isBlank()) "" else "\n\n$tail"
                        running = false
                        progress = null
                    }
                    XvfbRunner.stop()
                    return@withContext
                }
            }

            // 3. Apply the container resolution and the virtual desktop setting.
            main.post {
                progress = 0.8f
                status = if (fr) "Configuration du conteneur…" else "Configuring the container…"
            }
            runProcess(WindowsEngine.configureResolutionCommand(c, container), env, 40_000L)
            if (stopFlag.get()) return@withContext
            runProcess(WindowsEngine.configureCommand(c, container), env, 40_000L)
            if (stopFlag.get()) return@withContext

            // 4. The Windows program itself.
            main.post {
                progress = 0.95f
                status = if (fr) "Lancement de ${exe.name}…" else "Starting ${exe.name}…"
            }
            append("[Multi-Android] " + (if (fr) "Commande : " else "Command: ") + WindowsEngine.launchCommand(c, exe).joinToString(" "))
            val code = try {
                runProcess(WindowsEngine.launchCommand(c, exe), env, 0L)
            } catch (e: Throwable) {
                if (stopFlag.get()) return@withContext
                val tail = synchronized(logBuf) { logBuf.toString().trim().takeLast(1500) }
                val msg = (e.message ?: e.javaClass.simpleName + " (errno)") + "\n" + (if (fr) "Wine n'a pas pu être lancé par Box64." else "Wine could not be started by Box64.")
                main.post {
                    error = msg + if (tail.isBlank()) "" else "\n\n$tail"
                    running = false
                    progress = null
                }
                XvfbRunner.stop()
                return@withContext
            }
            if (stopFlag.get()) return@withContext
            append("[Multi-Android] " + (if (fr) "Le programme s'est terminé avec le code $code." else "The program ended with code $code."))
            main.post {
                ended = true
                running = false
                progress = null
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
        var lastMod = 0L
        var lastLen = 0L
        while (running) {
            val f = WindowsEngine.framebuffer(c)
            val mod = f.lastModified()
            val len = f.length()
            if (mod != lastMod || len != lastLen) {
                val bmp = withContext(Dispatchers.IO) { readXwd(f) }
                if (bmp != null) {
                    frame = bmp
                    lastMod = mod
                    lastLen = len
                }
            }
            delay(60)
        }
    }

    fun sendText(new: String) {
        val old = typed
        when {
            new.length >= old.length && new.startsWith(old) -> {
                val add = new.substring(old.length)
                if (add.isNotEmpty()) WindowsInput.typeText(c, add.take(400))
            }
            new.length < old.length && old.startsWith(new) -> {
                repeat(old.length - new.length) { WindowsInput.key(c, "BackSpace") }
            }
            else -> {
                if (old.isNotEmpty()) repeat(old.length) { WindowsInput.key(c, "BackSpace") }
                if (new.isNotEmpty()) WindowsInput.typeText(c, new.take(400))
            }
        }
        typed = new.take(200)
    }

    fun toggleMod(name: String, held: Boolean, set: (Boolean) -> Unit) {
        if (held) WindowsInput.keyUp(c, name) else WindowsInput.keyDown(c, name)
        set(!held)
    }

    Column(
        Modifier.fillMaxSize().background(Color(0xFF070B18))
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = { cleanup(); onClose() }, contentPadding = PaddingValues(4.dp)) {
                Text("← " + (if (fr) "Module Windows" else "Windows module"), fontSize = 14.sp)
            }
            Column(Modifier.weight(1f)) {
                Text(exe.name + " · " + container.name, color = Color(0xFFE8EEF9), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace, maxLines = 1)
                Text(status, color = Color(0xFF9AA8C7), fontSize = 11.sp, maxLines = 1)
            }
            if (running) {
                TextButton(onClick = { stopSession() }, contentPadding = PaddingValues(4.dp)) {
                    Text(if (fr) "Arrêter" else "Stop", color = Color(0xFFF87171), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            TextButton(onClick = { showLog = !showLog }, contentPadding = PaddingValues(4.dp)) {
                Text(if (fr) (if (showLog) "Écran" else "Console") else (if (showLog) "Screen" else "Console"), fontSize = 13.sp)
            }
        }
        val p = progress
        if (p != null && running) {
            LinearProgressIndicator(progress = { p.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().height(3.dp))
        }
        val err = error
        if (err != null && !ended) {
            Column(
                Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(if (fr) "Le programme n'a pas pu démarrer" else "The program could not start", color = Color(0xFFF87171), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF121A30))) {
                    Text(err, color = Color(0xFFE8EEF9), fontSize = 12.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.padding(12.dp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        error = null
                        attempt++
                    }) { Text(if (fr) "Réessayer" else "Try again") }
                    TextButton(onClick = { cleanup(); onClose() }) { Text(if (fr) "Retour" else "Back") }
                }
            }
        } else {
            Box(Modifier.weight(1f).fillMaxWidth().background(Color.Black)) {
                val f = frame
                if (f != null && !showLog) {
                    Image(
                        bitmap = f.asImageBitmap(),
                        contentDescription = "Windows",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize().pointerInput(f, c) {
                            fun map(p: Offset): Pair<Int, Int>? {
                                val vw = size.width.toFloat()
                                val vh = size.height.toFloat()
                                val bw = f.width.toFloat()
                                val bh = f.height.toFloat()
                                if (vw <= 0f || vh <= 0f || bw <= 0f || bh <= 0f) return null
                                val scale = minOf(vw / bw, vh / bh)
                                val ox = (vw - bw * scale) / 2f
                                val oy = (vh - bh * scale) / 2f
                                val sx = ((p.x - ox) / scale).toInt().coerceIn(0, f.width - 1)
                                val sy = ((p.y - oy) / scale).toInt().coerceIn(0, f.height - 1)
                                return sx to sy
                            }
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val start = down.position
                                val startMapped = map(start) ?: return@awaitEachGesture
                                val downAt = System.currentTimeMillis()
                                var dragged = false
                                var longPressed = false
                                var lastMove = start
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    val pos = change.position
                                    if (!change.pressed) {
                                        val m = map(pos) ?: startMapped
                                        if (dragged) {
                                            WindowsInput.mouseMove(c, m.first, m.second)
                                            WindowsInput.mouseUp(c, 1)
                                        } else if (!longPressed) {
                                            WindowsInput.click(c, m.first, m.second, 1, 1)
                                        }
                                        break
                                    }
                                    val dist = (pos - start).getDistance()
                                    if (!dragged && dist > viewConfiguration.touchSlop) {
                                        dragged = true
                                        WindowsInput.mouseDown(c, startMapped.first, startMapped.second, 1)
                                        val m = map(pos) ?: startMapped
                                        WindowsInput.mouseMove(c, m.first, m.second)
                                        lastMove = pos
                                    } else if (dragged) {
                                        if ((pos - lastMove).getDistance() > 4f) {
                                            val m = map(pos) ?: startMapped
                                            WindowsInput.mouseMove(c, m.first, m.second)
                                            lastMove = pos
                                        }
                                    } else if (!longPressed && System.currentTimeMillis() - downAt > 500) {
                                        longPressed = true
                                        WindowsInput.rightClick(c, startMapped.first, startMapped.second)
                                    }
                                    change.consume()
                                }
                            }
                        },
                    )
                } else {
                    Column(
                        Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (running) LinearProgressIndicator(Modifier.weight(1f))
                            Text(status, color = Color(0xFF9AA8C7), fontSize = 12.sp)
                        }
                        if (ended) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = {
                                    error = null
                                    attempt++
                                }) { Text(if (fr) "Relancer" else "Run again") }
                                TextButton(onClick = { cleanup(); onClose() }) { Text(if (fr) "Retour" else "Back") }
                            }
                        }
                        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF121A30))) {
                            Text(
                                if (log.isBlank()) (if (fr) "En attente de la sortie de Wine…" else "Waiting for Wine output…") else log,
                                color = Color(0xFFE8EEF9), fontSize = 11.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.padding(12.dp),
                            )
                        }
                    }
                }
            }
            if (showLog && frame != null) {
                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF070B18)), shape = RoundedCornerShape(0.dp), modifier = Modifier.fillMaxWidth().height(200.dp)) {
                    Text(
                        if (log.isBlank()) (if (fr) "Aucune sortie de Wine." else "No Wine output.") else log,
                        color = Color(0xFF9AA8C7), fontSize = 11.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp),
                    )
                }
            }
            if (showKeyboard) {
                Column(
                    Modifier.fillMaxWidth().background(Color(0xFF0B1224)).padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = typed,
                            onValueChange = { sendText(it) },
                            modifier = Modifier.weight(1f),
                            placeholder = { Text(if (fr) "Taper du texte pour l'application…" else "Type text for the application…", fontSize = 12.sp) },
                            singleLine = true,
                            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions {
                                WindowsInput.key(c, "Return")
                                typed = ""
                            },
                        )
                        TextButton(onClick = {
                            repeat(typed.length) { WindowsInput.key(c, "BackSpace") }
                            typed = ""
                        }, enabled = typed.isNotEmpty()) { Text(if (fr) "Effacer" else "Clear", fontSize = 12.sp) }
                    }
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        for ((label, key) in listOf("Esc" to "Escape", "Tab" to "Tab", "Entrée" to "Return", "Retour" to "BackSpace", "Suppr" to "Delete", "↑" to "Up", "↓" to "Down", "←" to "Left", "→" to "Right")) {
                            TextButton(onClick = { WindowsInput.key(c, key) }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) {
                                Text(label, fontSize = 12.sp, color = Color(0xFFE8EEF9))
                            }
                        }
                        if (ctrlHeld) {
                            Button(onClick = { toggleMod("ctrl", ctrlHeld) { ctrlHeld = it } }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) { Text("Ctrl", fontSize = 12.sp) }
                        } else {
                            OutlinedButton(onClick = { toggleMod("ctrl", ctrlHeld) { ctrlHeld = it } }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) { Text("Ctrl", fontSize = 12.sp) }
                        }
                        if (altHeld) {
                            Button(onClick = { toggleMod("alt", altHeld) { altHeld = it } }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) { Text("Alt", fontSize = 12.sp) }
                        } else {
                            OutlinedButton(onClick = { toggleMod("alt", altHeld) { altHeld = it } }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) { Text("Alt", fontSize = 12.sp) }
                        }
                        if (shiftHeld) {
                            Button(onClick = { toggleMod("shift", shiftHeld) { shiftHeld = it } }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) { Text("Maj", fontSize = 12.sp) }
                        } else {
                            OutlinedButton(onClick = { toggleMod("shift", shiftHeld) { shiftHeld = it } }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) { Text("Maj", fontSize = 12.sp) }
                        }
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val kb = showKeyboard
                if (kb) {
                    Button(onClick = { showKeyboard = false }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) { Text(if (fr) "Masquer le clavier" else "Hide keyboard", fontSize = 12.sp) }
                } else {
                    OutlinedButton(onClick = { showKeyboard = true }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) { Text(if (fr) "Clavier" else "Keyboard", fontSize = 12.sp) }
                }
                OutlinedButton(onClick = { WindowsInput.scroll(c, true) }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) { Text("▲", fontSize = 12.sp) }
                OutlinedButton(onClick = { WindowsInput.scroll(c, false) }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) { Text("▼", fontSize = 12.sp) }
                Text(
                    if (fr) "Toucher = clic gauche · appui long = clic droit · glisser = déplacer avec bouton gauche."
                    else "Tap = left click · long press = right click · drag = move with left button held.",
                    color = Color(0xFF6B7280), fontSize = 10.sp, modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { if (running) stopSession() else { cleanup(); onClose() } }) {
                    Text(if (running) (if (fr) "Arrêter" else "Stop") else (if (fr) "Fermer" else "Close"), fontSize = 12.sp)
                }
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
