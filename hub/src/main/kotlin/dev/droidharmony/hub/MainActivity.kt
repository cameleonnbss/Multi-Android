package dev.droidharmony.hub

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { val c = LocalContext.current; App(c) }
    }
}

private data class Progress(val pct: Int?)

@Composable
private fun App(c: Context) {
    val scope = rememberCoroutineScope()
    val fr = remember { Locale.getDefault().language == "fr" }
    val phone = remember { Phone.of(c) }
    val ctx = c.applicationContext
    val progress = remember { mutableStateMapOf<String, Progress>() }
    val messages = remember { mutableStateMapOf<String, String>() }
    val installed = remember { mutableStateMapOf<String, Boolean>() }
    fun refresh(id: String, pkg: String?) { installed[id] = pkg != null && installedApps(ctx).contains(pkg) }
    fun installed(app: StoreApp) = app.pkg != null && installedApps(ctx).contains(app.pkg)

    LaunchedEffect(phone) { for (a in Catalog.engines + Catalog.linux + Catalog.windowsApps + Catalog.androidApps + Catalog.androidLinks) refresh(a.id, a.pkg) }
    fun say(app: StoreApp, en: String, frText: String) { messages[app.id] = if (fr) frText else en }
    fun openApp(app: StoreApp): Boolean {
        val pkg = app.pkg ?: return false
        if (!installed(app)) return false
        return Installer.open(c, pkg, app.activity)
    }
    fun grab(app: StoreApp, verdict: Verdict) {
        if (verdict.support == Support.UNSUPPORTED) {
            messages[app.id] = if (fr) "Téléchargement bloqué : ${verdict.lineFr}" else "Download blocked: ${verdict.lineEn}"
            return
        }
        if (app.mode == Mode.DEVELOPMENT) return
        val owner = app.owner; val repo = app.repo
        if (app.mode == Mode.LINK || owner == null || repo == null) { Installer.openUrl(c, app.page); return }
        if (progress[app.id] != null) return
        scope.launch {
            progress[app.id] = Progress(null); messages[app.id] = ""
            try {
                val asset = withContext(Dispatchers.IO) { GitHub.latestApk(owner, repo, app.match, app.prefer, app.exclude) }
                val dir = File(c.cacheDir, "apk").apply { mkdirs() }
                val file = File(dir, asset.name)
                val sha = withContext(Dispatchers.IO) {
                    GitHub.download(asset, file) { p -> progress[app.id] = Progress((p * 100).toInt()) }
                }
                progress[app.id] = null
                messages[app.id] = (if (fr) "${asset.name} · SHA-256 $sha" else "${asset.name} · SHA-256 $sha")
                installed[app.id] = Installer.install(c, file)
            } catch (e: Throwable) {
                progress[app.id] = null
                messages[app.id] = (if (fr) "Échec du téléchargement : " else "Download failed: ") + (e.message ?: "?")
            }
        }
    }

    MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFF6FA8FF))) {
        Surface(color = Color(0xFF0E1117)) {
            LazyColumn(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).windowInsetsPadding(WindowInsets.navigationBars).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                item {
                    Column {
                        Text("Multi-Android", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Color(0xFF6FA8FF))
                        Text(if (fr) "Plusieurs systèmes sur votre téléphone Android, avec un seul interphone." else "Several systems on your Android phone, behind one front door.", color = Color(0xFFA9B4C4))
                    }
                }
                item { PhoneCard(phone, fr) }
                item { SetupCard(phone, fr) }

                item { SectionTitle(if (fr) "HarmonyOS" else "HarmonyOS") }
                val hv = Compat.harmony(phone)
                items(Catalog.engines.filter { it.id == "harmony" }) { EngineCard(it, hv, phone, fr, progress[it.id], messages[it.id], installed[it.id] == true || installed(it)) { grab(it, hv) } }

                item { SectionTitle(if (fr) "iOS" else "iOS", Compat.idroid(phone)) }
                items(Catalog.engines.filter { it.id == "idroid" }) { app -> val v = Compat.idroid(phone); AppRow(app, v, phone, fr, progress[app.id], messages[app.id], installed[app.id] == true || installed(app), downloading = progress[app.id] != null, onDownload = { grab(app, v) }, onOpen = { openApp(app) }, onPage = { Installer.openUrl(c, it) }) }

                item { SectionTitle(if (fr) "Android" else "Android", Compat.aemulator(phone)) }
                val av = Compat.aemulator(phone)
                items(Catalog.androidApps) { app ->
                    val v = if (app.id == "emulator") Compat.firmwareCatalogue(phone) else av
                    AppRow(app, v, phone, fr, progress[app.id], messages[app.id], installed[app.id] == true || installed(app), downloading = progress[app.id] != null, onDownload = { grab(app, v) }, onOpen = { openApp(app) }, onPage = { Installer.openUrl(c, it) })
                }
                items(Catalog.androidLinks) { app -> val v = Compat.androidImages(phone, app.id == "lineage"); AppRow(app, v, phone, fr, progress[app.id], messages[app.id], installed[app.id] == true || installed(app), downloading = progress[app.id] != null, onDownload = { grab(app, v) }, onOpen = { openApp(app) }, onPage = { Installer.openUrl(c, it) }) }

                item { SectionTitle(if (fr) "Linux" else "Linux", Compat.linux(phone)) }
                item { SystemSection(Catalog.linux, Compat.linux(phone), phone, fr, progress, messages, installed, onDownload = { app, v -> grab(app, v) }, onOpen = { openApp(it) }, onPage = { Installer.openUrl(c, it) }) }

                item { SectionTitle(if (fr) "Windows" else "Windows") }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        val wv = Compat.windowsApps(phone)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(if (fr) "Applications et jeux Windows" else "Windows apps and games", fontWeight = FontWeight.SemiBold, color = Color(0xFFE6EDF3), modifier = Modifier.weight(1f))
                            Badge(wv.label)
                        }
                        Text(if (fr) "Winlator et Mobox : utilisables avec des limites (Wine + Box64, sans root)." else "Winlator and Mobox: usable with limits (Wine + Box64, no root).", color = Color(0xFFA9B4C4), fontSize = 12.sp)
                        AppList(Catalog.windowsApps, wv, phone, fr, progress, messages, installed, onDownload = { app, v -> grab(app, v) }, onOpen = { openApp(it) }, onPage = { Installer.openUrl(c, it) })
                        SpecialSection(Catalog.windowsFull, Compat.windowsFull(), fr, onDownload = { }, onPage = { Installer.openUrl(c, it) })
                    }
                }

                item {
                    Column(Modifier.padding(top = 8.dp)) {
                        Text(if (fr) "Règles" else "Rules", fontWeight = FontWeight.SemiBold, color = Color(0xFFE6EDF3))
                        Text(if (fr) "Le hub n'installe que des APK publiés dans les versions GitHub officielles des projets, jamais une copie. Les firmwares (HarmonyOS, iOS) sont téléchargés par les apps elles-mêmes depuis les serveurs des éditeurs. Une étiquette Incompatible désactive le bouton et aucun téléchargement ne démarre."
                        else "The hub only installs APKs published in projects' official GitHub releases, never a copy. Firmwares (HarmonyOS, iOS) are downloaded by the apps themselves from vendors' servers. An Incompatible label disables the button and no download starts.", color = Color(0xFFA9B4C4), fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun PhoneCard(p: Phone, fr: Boolean) {
    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF161B22))) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(if (fr) "Votre téléphone" else "Your phone", fontWeight = FontWeight.SemiBold, color = Color(0xFFE6EDF3))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Badge(p.socVendor.ifEmpty { "?" }, Color(0xFF6FA8FF))
                Badge("Android ${p.release} · SDK ${p.sdk}", Color(0xFFB7A6FF))
                Badge(if (p.arm64) "arm64" else "32 bits", if (p.arm64) Color(0xFF7BD88F) else Color(0xFFFF6B6B))
            }
            Text("${p.maker} ${p.model} · ${p.socText}", color = Color(0xFFA9B4C4), fontSize = 12.sp)
            Text(p.driver, color = Color(0xFFA9B4C4), fontSize = 12.sp)
            Text(if (fr) "Noyau ${p.kernel} · %.1f Go de RAM · %.1f Go libres".format(p.ramGb, p.freeGb) else "Kernel ${p.kernel} · %.1f GB RAM · %.1f GB free".format(p.ramGb, p.freeGb), color = Color(0xFFA9B4C4), fontSize = 12.sp)
        }
    }
}

@Composable
private fun SetupCard(p: Phone, fr: Boolean) {
    var done by remember { mutableStateOf<Map<String, Boolean>>(emptyMap()) }
    var status by remember { mutableStateOf(if (fr) "Préparation du téléphone…" else "Preparing the phone…") }
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF161B22))) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(if (fr) "Configuration unique" else "One-time setup", fontWeight = FontWeight.SemiBold, color = Color(0xFFE6EDF3))
            Text(status, color = Color(0xFFA9B4C4), fontSize = 12.sp)
        }
    }
    LaunchedEffect(Unit) {
        val r = withContext(Dispatchers.IO) { Setup.run(c, p, fr) }
        done = r.first; status = r.second
    }
}

@Composable
private fun SectionTitle(text: String, verdict: Verdict? = null) {
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(text, fontSize = 21.sp, fontWeight = FontWeight.Bold, color = Color(0xFFE6EDF3), modifier = Modifier.weight(1f))
        if (verdict != null) Badge(verdict.label)
    }
}

@Composable
private fun Badge(text: String, tone: Color? = null) {
    val c = tone ?: when (text) {
        "Compatible" -> Color(0xFF7BD88F)
        "Peut fonctionner" -> Color(0xFFFFC857)
        "Incompatible" -> Color(0xFFFF6B6B)
        "En développement" -> Color(0xFFB7A6FF)
        else -> Color(0xFF6FA8FF)
    }
    Surface(color = c.copy(alpha = 0.16f), shape = RoundedCornerShape(6.dp)) {
        Text(text, color = c, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp))
    }
}

/** One card per downloadable item: title, exact label, verdict line, progress, buttons. */
@Composable
private fun AppRow(
    app: StoreApp, v: Verdict, p: Phone, fr: Boolean,
    prog: Progress?, msg: String?, isInstalled: Boolean, downloading: Boolean,
    onDownload: () -> Unit, onOpen: () -> Unit, onPage: (String) -> Unit,
) {
    val blocked = v.support == Support.UNSUPPORTED
    val line = if (fr) v.lineFr else v.lineEn
    val needs = if (fr) v.needsFr else v.needsEn
    var showNeeds by remember { mutableStateOf(false) }
    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF161B22))) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(app.title, fontWeight = FontWeight.SemiBold, color = Color(0xFFE6EDF3), modifier = Modifier.weight(1f))
                Badge(v.label)
            }
            Text(if (fr) app.descFr else app.descEn, color = Color(0xFFA9B4C4), fontSize = 12.sp)
            Text(line, color = when (v.support) { Support.UNSUPPORTED -> Color(0xFFFF6B6B); Support.MAY_WORK -> Color(0xFFFFC857); Support.WORKS -> Color(0xFF7BD88F) }, fontSize = 12.sp)
            if (blocked) Text(if (fr) "Téléchargement bloqué." else "Download blocked.", color = Color(0xFFFF6B6B), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            if (proto != null) {
                if (prog != null) {
                    val pct = prog.pct
                    if (pct == null) LinearProgressIndicator(Modifier.fillMaxWidth()) else LinearProgressIndicator(progress = { pct / 100f }, modifier = Modifier.fillMaxWidth())
                    Text(if (pct == null) (if (fr) "Recherche de la dernière version…" else "Finding the latest release…") else if (fr) "Téléchargement… $pct %" else "Downloading… $pct %", color = Color(0xFFA9B4C4), fontSize = 12.sp)
                }
            }
            if (!msg.isNullOrEmpty()) {
                val mono = msg.contains("SHA-256")
                Text(msg, color = if (msg.contains("Échec") || msg.contains("failed") || msg.contains("bloqué") || msg.contains("blocked")) Color(0xFFFF6B6B) else Color(0xFFA9B4C4), fontSize = 11.sp, fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default)
                if (mono) TextButton(onClick = { copy(c, msg.substringAfter("SHA-256 ").trim()) }) { Text(if (fr) "Copier le SHA-256" else "Copy SHA-256") }
            }
            if (needs.isNotEmpty()) {
                TextButton(onClick = { showNeeds = !showNeeds }, contentPadding = PaddingValues(0.dp)) { Text(if (showNeeds) (if (fr) "Masquer les prérequis" else "Hide requirements") else (if (fr) "Prérequis" else "Requirements"), fontSize = 12.sp) }
                if (showNeeds) Text(needs, color = Color(0xFFA9B4C4), fontSize = 12.sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                when (app.mode) {
                    Mode.DOWNLOAD -> Button(onDownload, enabled = !blocked && !downloading && prog == null, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)) {
                        Text(when {
                            isInstalled -> if (fr) "Réinstaller" else "Reinstall"
                            downloading || prog != null -> if (fr) "Téléchargement…" else "Downloading…"
                            else -> if (fr) "Télécharger" else "Download"
                        })
                    }
                    Mode.LINK -> Button(onDownload, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)) {
                        Text(when { app.id == "limbo" -> if (fr) "Télécharger" else "Download"; blocked -> if (fr) "Lien officiel" else "Official link"; else -> if (fr) "Ouvrir la page" else "Open page" })
                    }
                    Mode.DEVELOPMENT -> Button(onDownload, enabled = false, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)) { Text("En développement") }
                }
                if (isInstalled && app.pkg != null) Button(onOpen, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)) { Text(if (fr) "Ouvrir" else "Open") }
                TextButton({ onPage(app.page) }) { Text("GitHub") }
            }
            if (app.links.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((name, url) in app.links) TextButton({ onPage(url) }) { Text(name) }
                }
            }
        }
    }
}

@Composable
private fun EngineCard(app: StoreApp, v: Verdict, p: Phone, fr: Boolean, prog: Progress?, msg: String?, isInstalled: Boolean, onDownload: () -> Unit) {
    val blocked = v.support == Support.UNSUPPORTED
    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF161B22))) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(app.title, fontWeight = FontWeight.SemiBold, color = Color(0xFFE6EDF3), modifier = Modifier.weight(1f))
                Badge(v.label)
            }
            Text(if (fr) app.descFr else app.descEn, color = Color(0xFFA9B4C4), fontSize = 12.sp)
            Text(if (fr) v.lineFr else v.lineEn, color = when (v.support) { Support.UNSUPPORTED -> Color(0xFFFF6B6B); Support.MAY_WORK -> Color(0xFFFFC857); Support.WORKS -> Color(0xFF7BD88F) }, fontSize = 12.sp)
            if (blocked) Text(if (fr) "Téléchargement bloqué." else "Download blocked.", color = Color(0xFFFF6B6B), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            if (prog != null) {
                val pct = prog.pct
                if (pct == null) LinearProgressIndicator(Modifier.fillMaxWidth()) else LinearProgressIndicator(progress = { pct / 100f }, modifier = Modifier.fillMaxWidth())
                Text(if (pct == null) (if (fr) "Recherche de la dernière version…" else "Finding the latest release…") else if (fr) "Téléchargement… $pct %" else "Downloading… $pct %", color = Color(0xFFA9B4C4), fontSize = 12.sp)
            }
            if (!msg.isNullOrEmpty()) {
                val mono = msg.contains("SHA-256")
                Text(msg, color = Color(0xFFA9B4C4), fontSize = 11.sp, fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onDownload, enabled = !blocked && prog == null, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)) {
                    Text(if (fr) "Installer le moteur" else "Install the engine")
                }
                TextButton({ Installer.openUrl(c, app.page) }) { Text("GitHub") }
            }
        }
    }
}

@Composable
private fun SystemSection(
    apps: List<StoreApp>, v: Verdict, p: Phone, fr: Boolean,
    progress: Map<String, Progress>, messages: Map<String, String>, installed: Map<String, Boolean>,
    onDownload: (StoreApp, Verdict) -> Unit, onOpen: (StoreApp) -> Boolean, onPage: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(if (fr) v.lineFr else v.lineEn, color = when (v.support) { Support.UNSUPPORTED -> Color(0xFFFF6B6B); Support.MAY_WORK -> Color(0xFFFFC857); Support.WORKS -> Color(0xFF7BD88F) }, fontSize = 12.sp)
        AppList(apps, v, p, fr, progress, messages, { app -> installed[app.id] == true }, onDownload, onOpen, onPage)
    }
}

@Composable
private fun AppList(
    apps: List<StoreApp>, v: Verdict, p: Phone, fr: Boolean,
    progress: Map<String, Progress>, messages: Map<String, String>, installed: (StoreApp) -> Boolean,
    onDownload: (StoreApp, Verdict) -> Unit, onOpen: (StoreApp) -> Boolean, onPage: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for (app in apps) AppRow(app, v, p, fr, progress[app.id], messages[app.id], installed(app), downloading = progress[app.id] != null, onDownload = { onDownload(app, v) }, onOpen = { onOpen(app) }, onPage = onPage)
    }
}

/** A row that cannot run directly on a stock phone: plain text, "En développement" disabled button, official links. */
@Composable
private fun SpecialSection(app: StoreApp, v: Verdict, fr: Boolean, onDownload: () -> Unit, onPage: (String) -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF161B22))) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(app.title, fontWeight = FontWeight.SemiBold, color = Color(0xFFE6EDF3), modifier = Modifier.weight(1f))
                Badge(v.label)
            }
            Text(if (fr) app.descFr else app.descEn, color = Color(0xFFA9B4C4), fontSize = 12.sp)
            Text(if (fr) v.lineFr else v.lineEn, color = Color(0xFFFF6B6B), fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(onDownload, enabled = false, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)) { Text("En développement") }
                for ((name, url) in app.links) TextButton({ onPage(url) }) { Text(name) }
                TextButton({ onPage(app.page) }) { Text("GitHub") }
            }
        }
    }
}

private fun copy(c: Context, s: String) {
    val cm = c.getSystemService(ClipboardManager::class.java)
    cm.setPrimaryClip(ClipData.newPlainText("sha256", s))
}
