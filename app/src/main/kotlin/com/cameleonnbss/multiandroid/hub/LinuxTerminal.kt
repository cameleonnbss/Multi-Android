package com.cameleonnbss.multiandroid.hub

import android.content.ClipData
import android.content.ClipboardManager
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.cameleonnbss.multiandroid.Session
import com.cameleonnbss.multiandroid.ui.TermView

/** Real Linux shell: proot runs inside Multi-Android on a PTY of the app (native/pty.cc). */
@Composable
fun LinuxTerminalScreen(fr: Boolean, initialCommand: String? = null, onToast: (String) -> Unit = {}, onClose: () -> Unit) {
    val c = LocalContext.current
    val hand = remember { Handler(Looper.getMainLooper()) }
    val prefs = remember { c.getSharedPreferences("linux_terminal", android.content.Context.MODE_PRIVATE) }
    var session by remember { mutableStateOf<Session?>(null) }
    var view by remember { mutableStateOf<TermView?>(null) }
    var alive by remember { mutableStateOf(true) }
    var wrong by remember { mutableStateOf<String?>(null) }
    var ctrl by remember { mutableStateOf(false) }
    var alt by remember { mutableStateOf(false) }
    var fontSize by remember { mutableFloatStateOf(13f) }
    var sentInitial by remember { mutableStateOf(false) }
    var history by remember {
        mutableStateOf(prefs.getString("history", "").orEmpty().split('\n').map { it.trim() }.filter { it.isNotEmpty() })
    }

    fun saveHistory(list: List<String>) {
        history = list
        prefs.edit().putString("history", list.joinToString("\n")).apply()
    }

    fun rememberLine(line: String) {
        val cmd = line.trim()
        if (cmd.isEmpty()) return
        val next = (listOf(cmd) + history.filter { it != cmd }).take(30)
        if (next != history) saveHistory(next)
    }

    fun start() {
        wrong = null
        session?.close()
        session = null
        alive = true
        if (!LinuxEngine.hasBinaries(c)) {
            wrong = LinuxErrors.describe(fr, LinuxError("engine"))
            return
        }
        if (!LinuxEngine.hasRootfs(c)) {
            wrong = LinuxErrors.describe(fr, LinuxError("no_rootfs"))
            return
        }
        val res = runCatching {
            var n: Session? = null
            n = Session(LinuxEngine.command(c), LinuxEngine.environment(c), 80, 24) {
                hand.post {
                    view?.invalidate()
                    if (n?.alive == false) alive = false
                }
            }
            n
        }
        res.onSuccess {
            session = it
            alive = true
            val cmd = initialCommand
            if (!cmd.isNullOrBlank() && !sentInitial) {
                sentInitial = true
                hand.postDelayed({ view?.let { v -> v.send(cmd + "\r") } }, 1000)
            }
        }
        res.onFailure {
            wrong = LinuxErrors.describe(fr, it)
        }
    }

    LaunchedEffect(Unit) { start() }
    DisposableEffect(Unit) { onDispose { session?.close() } }

    Column(
        Modifier.fillMaxSize().background(Color(0xFF070B18))
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .imePadding(),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = { session?.close(); onClose() }, contentPadding = PaddingValues(4.dp)) {
                Text("← " + (if (fr) "Module Linux" else "Linux module"), fontSize = 15.sp)
            }
            Text(
                (if (fr) "Terminal Linux (proot · " else "Linux terminal (proot · ") + LinuxEngine.distroName(c).ifBlank { "Alpine" } + ")",
                color = Color(0xFF9AA8C7), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = {
                    fontSize = when {
                        fontSize < 14f -> 15f
                        fontSize < 16f -> 17f
                        else -> 12f
                    }
                    view?.size(fontSize)
                },
                contentPadding = PaddingValues(4.dp),
            ) { Text("Aa", fontSize = 13.sp) }
            TextButton(onClick = { start() }, contentPadding = PaddingValues(4.dp)) {
                Text(if (fr) "Redémarrer" else "Restart", fontSize = 13.sp)
            }
        }
        val err = wrong
        if (err != null) {
            Text(
                err,
                color = Color(0xFFF87171), modifier = Modifier.padding(12.dp), fontSize = 13.sp,
            )
            Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (LinuxEngine.hasRootfs(c)) {
                    Button(onClick = { start() }, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)) {
                        Text(if (fr) "Réessayer" else "Try again")
                    }
                }
                Button(onClick = { onClose() }, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)) {
                    Text(if (fr) "Retour à la page Linux" else "Back to the Linux page")
                }
            }
        } else {
            val s = session
            if (s != null) {
                Surface(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 8.dp), MaterialTheme.shapes.extraLarge, Color(TermView.BACK)) {
                    AndroidView(
                        { TermView(it).also { v ->
                            view = v
                            v.size(fontSize)
                            v.used = { ctrl = false; alt = false }
                            v.onLine = { line -> rememberLine(line) }
                            v.keyboard()
                        } },
                        Modifier.fillMaxSize(),
                        update = { it.ctrl = ctrl; it.alt = alt; it.use(s) },
                    )
                }
                if (!alive) {
                    TextButton(onClick = { start() }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                        Text(if (fr) "La session est terminée. Redémarrer" else "The session has ended. Restart")
                    }
                }
                androidx.compose.runtime.CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    if (history.isNotEmpty()) {
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(if (fr) "Historique" else "History", color = Color(0xFF6B7280), fontSize = 11.sp)
                            history.forEach { h ->
                                Surface(
                                    color = Color(0xFF1E293B),
                                    shape = RoundedCornerShape(6.dp),
                                    modifier = Modifier.clickable { view?.send(h + "\r") },
                                ) {
                                    Text(
                                        h, color = Color(0xFFCBD5E1), fontSize = 12.sp, fontFamily = FontFamily.Monospace,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.widthIn(max = 180.dp).padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                            }
                            TextButton(onClick = { saveHistory(emptyList()) }, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)) {
                                Text(if (fr) "Effacer" else "Clear", fontSize = 11.sp)
                            }
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        @Composable fun key(n: String, on: Boolean = false, f: (TermView) -> Unit) =
                            ToggleButton(on, { view?.let(f) }, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)) { Text(n) }
                        key("Esc") { it.send("\u001b") }
                        key("Tab") { it.send("\t") }
                        key("Ctrl", ctrl) { ctrl = !ctrl; it.ctrl = ctrl; it.keyboard() }
                        key("Alt", alt) { alt = !alt; it.alt = alt; it.keyboard() }
                        key("↑") { it.arrow('A') }
                        key("↓") { it.arrow('B') }
                        key("←") { it.arrow('D') }
                        key("→") { it.arrow('C') }
                        key("^C") { it.send("\u0003") }
                        key("^D") { it.send("\u0004") }
                        key("|") { it.send("|") }
                        key("/") { it.send("/") }
                        key("-") { it.send("-") }
                        key("~") { it.send("~") }
                        key(if (fr) "Coller" else "Paste") { v ->
                            c.getSystemService(ClipboardManager::class.java).primaryClip?.getItemAt(0)?.coerceToText(c)?.let {
                                v.send(it.toString().replace("\n", "\r"))
                            }
                        }
                        key(if (fr) "Copier" else "Copy") { v ->
                            val text = synchronized(s.term) { s.term.text() }
                            c.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("terminal", text))
                            onToast(if (fr) "Sortie du terminal copiée." else "Terminal output copied.")
                        }
                        key(if (fr) "Clavier" else "Keyboard") { it.keyboard() }
                        key(if (fr) "MàJ" else "Update") { v -> v.send(LinuxEngine.shellLine(LinuxEngine.updateCommand(c)) + "\r") }
                        key("nano+curl") { v -> v.send(LinuxEngine.shellLine(LinuxEngine.installCommand(c, listOf("nano", "curl"))) + "\r") }
                        key("git") { v -> v.send(LinuxEngine.shellLine(LinuxEngine.installCommand(c, listOf("git"))) + "\r") }
                    }
                }
            } else {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LinearProgressIndicator(Modifier.weight(1f))
                    Text(if (fr) "Démarrage…" else "Starting…", color = Color(0xFF9AA8C7), fontSize = 12.sp)
                }
            }
        }
    }
}
