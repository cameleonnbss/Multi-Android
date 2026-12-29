package com.cameleonnbss.multiandroid.hub

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cameleonnbss.multiandroid.emulator.Catalogue
import com.cameleonnbss.multiandroid.emulator.CatalogueStore
import com.cameleonnbss.multiandroid.emulator.Compat as ECompat
import com.cameleonnbss.multiandroid.emulator.CompatLevel
import com.cameleonnbss.multiandroid.emulator.Device
import com.cameleonnbss.multiandroid.emulator.DownloadCenter
import com.cameleonnbss.multiandroid.emulator.DownloadService
import com.cameleonnbss.multiandroid.emulator.DownloadTask
import com.cameleonnbss.multiandroid.emulator.DownloadsScreen
import com.cameleonnbss.multiandroid.emulator.FirmwareItem
import com.cameleonnbss.multiandroid.emulator.Source
import com.cameleonnbss.multiandroid.emulator.SourceScreen
import com.cameleonnbss.multiandroid.emulator.Sources
import com.cameleonnbss.multiandroid.emulator.TaskStatus
import com.cameleonnbss.multiandroid.emulator.formatBytes
import com.cameleonnbss.multiandroid.emulator.installApk
import com.cameleonnbss.multiandroid.emulator.isPackageInstalled
import com.cameleonnbss.multiandroid.emulator.openBrowser
import com.cameleonnbss.multiandroid.emulator.openInAEmulator
import com.cameleonnbss.multiandroid.emulator.progressPercent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

/** Single entry point of Multi-Android: onboarding, platform home, platform pages and downloads. */
class HubActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { App(applicationContext) }
    }
}

private data class PlatformInfo(
    val id: String,
    val title: String,
    val glyph: String,
    val descFr: String,
    val descEn: String,
    val categories: List<String>,
    val accent: Color,
)

private val PLATFORMS = listOf(
    PlatformInfo(
        "harmony", "HarmonyOS", "H",
        "Moteur intégré et firmware HarmonyOS depuis les serveurs HUAWEI.",
        "Built-in engine and HarmonyOS firmware from HUAWEI servers.",
        listOf("harmonyos"), Color(0xFF6FA8FF),
    ),
    PlatformInfo(
        "ios", "iOS", "i",
        "iDroid installé en un tap, puis firmware iOS téléchargé par iDroid.",
        "iDroid installed in one tap, then iOS firmware downloaded by iDroid.",
        listOf("ios"), Color(0xFFB7A6FF),
    ),
    PlatformInfo(
        "android", "Android", "A",
        "AEmulator, ROMs personnalisées, GSI AOSP et firmwares constructeur.",
        "AEmulator, custom ROMs, AOSP GSI and OEM firmware.",
        listOf("emulator", "custom_roms", "stock"), Color(0xFF7BD88F),
    ),
    PlatformInfo(
        "linux", "Linux", "L",
        "Distributions et outils Linux sans root : DroidLux, Termux, Andronix.",
        "Linux distributions and tools without root: DroidLux, Termux, Andronix.",
        listOf("linux"), Color(0xFFFFC857),
    ),
    PlatformInfo(
        "windows", "Windows", "W",
        "Applications et jeux Windows avec Winlator et Mobox. Windows complet : En développement.",
        "Windows apps and games with Winlator and Mobox. Full Windows: En développement.",
        listOf("windows"), Color(0xFF4DD0E1),
    ),
)

private data class Entry(val source: Source, val item: FirmwareItem)

private sealed interface Screen {
    data object Home : Screen
    data class Platform(val id: String) : Screen
    data class Source(val id: String) : Screen
    data object Downloads : Screen
}

private const val PREFS = "multiandroid_hub"
private const val KEY_ONBOARDED = "onboarded_v2"

private fun notifGranted(c: Context): Boolean =
    Build.VERSION.SDK_INT < 33 || c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

private fun storageGranted(c: Context): Boolean =
    Build.VERSION.SDK_INT < 30 || Environment.isExternalStorageManager()

private fun installGranted(c: Context): Boolean = c.packageManager.canRequestPackageInstalls()

private fun launchSource(id: String): String? = when (id) {
    "harmony", "multiandroid_engine" -> "com.cameleonnbss.multiandroid.Home"
    "ios", "idroid" -> "dev.idroid.panel"
    "aemulator" -> "app.aemu"
    else -> null
}

private fun packageForSource(id: String): String? = when (id) {
    "idroid" -> "dev.idroid.panel"
    "aemulator" -> "app.aemu"
    "termux" -> "com.termux"
    "winlator" -> "com.winlator"
    else -> null
}

private fun activityForSource(id: String): String? =
    if (id == "aemulator") "app.aemu.ui.MainActivity" else if (id == "idroid") "dev.idroid.panel.MainActivity" else null

private fun mimeFor(fileName: String): String {
    val n = fileName.lowercase()
    return when {
        n.endsWith(".apk") -> "application/vnd.android.package-archive"
        n.endsWith(".zip") -> "application/zip"
        n.endsWith(".tgz") || n.endsWith(".tar.gz") -> "application/gzip"
        n.endsWith(".tar.md5") || n.endsWith(".tar") -> "application/x-tar"
        else -> "application/octet-stream"
    }
}

private fun openFirmwareFile(c: Context, uri: String, fileName: String): Boolean = try {
    val i = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(Uri.parse(uri), mimeFor(fileName))
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    c.startActivity(i)
    true
} catch (_: Throwable) {
    false
}

@Composable
private fun App(c: Context) {
    val fr = remember { Locale.getDefault().language == "fr" }
    val lang = if (fr) "fr" else "en"
    val prefs = remember { c.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    val scope = rememberCoroutineScope()
    val phone = remember { Phone.of(c) }
    val emuPhone = remember { Device.detect() }
    var catalogue by remember { mutableStateOf(CatalogueStore.load(c)) }
    var onboarded by remember { mutableStateOf(prefs.getBoolean(KEY_ONBOARDED, false)) }
    var forcePermissions by remember { mutableStateOf(false) }
    var toast by remember { mutableStateOf<String?>(null) }
    var pendingStorage by remember { mutableStateOf<FirmwareItem?>(null) }
    var pendingInstall by remember { mutableStateOf(false) }
    var permTick by remember { mutableStateOf(0) }
    val stack = remember { mutableStateListOf<Screen>(Screen.Home) }
    val tasks by DownloadCenter.tasks.collectAsState()
    val activeCount = tasks.count {
        it.status == TaskStatus.RUNNING || it.status == TaskStatus.QUEUED ||
            it.status == TaskStatus.VERIFYING || it.status == TaskStatus.SAVING
    }

    fun push(s: Screen) { stack.add(s) }
    fun pop() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    BackHandler(enabled = stack.size > 1 && onboarded && !forcePermissions) { pop() }

    fun openSettings(action: String, pkg: Boolean = true) {
        try {
            val i = if (pkg) Intent(action, Uri.parse("package:" + c.packageName)) else Intent(action)
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            c.startActivity(i)
        } catch (_: Throwable) {
            try {
                c.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + c.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (_: Throwable) {
            }
        }
    }

    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { permTick++ }
    val storageLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { permTick++ }
    val installLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { permTick++ }

    fun askStorage() {
        val i = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + c.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            storageLauncher.launch(i)
        } catch (_: Throwable) {
            try {
                storageLauncher.launch(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (_: Throwable) {
                openSettings(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
            }
        }
    }

    fun askInstall() {
        try {
            installLauncher.launch(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + c.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Throwable) {
            openSettings(Settings.ACTION_SECURITY_SETTINGS, pkg = false)
        }
    }

    fun launchInstalledApp(sourceId: String): Boolean {
        val pkg = packageForSource(sourceId) ?: return false
        if (!isPackageInstalled(c, pkg)) return false
        return Installer.open(c, pkg, activityForSource(sourceId))
    }

    fun launchTask(item: FirmwareItem, task: DownloadTask) {
        val uri = task.savedUri ?: return
        val name = item.fileName ?: task.fileName
        if (name.endsWith(".apk", true)) {
            val pkg = packageForSource(item.sourceId)
            if (pkg != null && isPackageInstalled(c, pkg)) {
                Installer.open(c, pkg, activityForSource(item.sourceId))
                return
            }
            if (!installGranted(c)) {
                pendingInstall = true
                return
            }
            installApk(c, uri) { msg -> toast = msg }
            return
        }
        if (isPackageInstalled(c, "app.aemu") && ECompat.aemuUse(name).usable) {
            if (openInAEmulator(c, uri, name)) return
        }
        if (!openFirmwareFile(c, uri, name)) {
            toast = if (fr) "Impossible d'ouvrir ce fichier." else "Cannot open this file."
        }
    }

    fun startDownload(item: FirmwareItem) {
        val verdict = ECompat.firmware(item, catalogue.source(item.sourceId) ?: Source(item.sourceId, item.sourceName, "static", com.cameleonnbss.multiandroid.emulator.LocalizedText(), ""), emuPhone, null)
        if (verdict.level == CompatLevel.NO) {
            toast = verdict.reason(lang).ifBlank { if (fr) "Téléchargement bloqué : Incompatible." else "Download blocked: Incompatible." }
            return
        }
        if (Build.VERSION.SDK_INT >= 30 && !Environment.isExternalStorageManager()) {
            pendingStorage = item
            return
        }
        DownloadService.start(c, item)
        toast = if (fr) "Téléchargement démarré." else "Download started."
    }

    LaunchedEffect(Unit) {
        refreshCatalogue@ run {
            val res = withContext(Dispatchers.IO) { runCatching { CatalogueStore.refresh(c) } }
            res.onSuccess { catalogue = it }
        }
    }

    LaunchedEffect(toast) {
        // The message is shown in a small card at the bottom; clear it after a while.
        if (toast != null) {
            kotlinx.coroutines.delay(4500)
            toast = null
        }
    }

    MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFF6FA8FF))) {
        Surface(color = Color(0xFF0B0F14)) {
            if (!onboarded || forcePermissions) {
                PermissionScreen(
                    fr = fr,
                    tick = permTick,
                    onAskNotifications = { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                    onAskStorage = { askStorage() },
                    onAskInstall = { askInstall() },
                    onDone = {
                        prefs.edit().putBoolean(KEY_ONBOARDED, true).apply()
                        onboarded = true
                        forcePermissions = false
                    },
                )
            } else {
                when (val screen = stack.last()) {
                    is Screen.Home -> HomeScreen(
                        c = c, fr = fr, phone = phone, catalogue = catalogue, tick = permTick,
                        onOpen = { id -> push(Screen.Platform(id)) },
                        onPermissions = { forcePermissions = true },
                        onRefresh = {
                            scope.launch {
                                val res = withContext(Dispatchers.IO) { runCatching { CatalogueStore.refresh(c) } }
                                res.onSuccess { catalogue = it; toast = if (fr) "Catalogue mis à jour." else "Catalogue updated." }
                                res.onFailure { toast = if (fr) "Catalogue local conservé." else "Local catalogue kept." }
                            }
                        },
                    )
                    is Screen.Platform -> {
                        val info = PLATFORMS.firstOrNull { it.id == screen.id }
                        if (info == null) {
                            LaunchedEffect(Unit) { pop() }
                        } else {
                            PlatformScreen(
                                info = info, c = c, fr = fr, lang = lang, phone = phone, emuPhone = emuPhone,
                                catalogue = catalogue, tasks = tasks, activeDownloads = activeCount,
                                onBack = { pop() },
                                onSource = { push(Screen.Source(it)) },
                                onDownloads = { push(Screen.Downloads) },
                                onDownload = { startDownload(it) },
                                onLaunchTask = { item, task -> launchTask(item, task) },
                                onOpenEngine = { Installer.open(c, c.packageName, Catalog.OWN_ENGINE_ACTIVITY) },
                                onOpenInstalled = { launchInstalledApp(it) },
                                onInstallPermission = { pendingInstall = true },
                            )
                        }
                    }
                    is Screen.Source -> {
                        val source = catalogue.source(screen.id)
                        if (source == null) {
                            LaunchedEffect(Unit) { pop() }
                        } else {
                            SourceScreen(
                                source = source, lang = lang, phone = emuPhone, initialCodename = null,
                                activeDownloads = activeCount, onBack = { pop() },
                                onOpenDownloads = { push(Screen.Downloads) }, onToast = { toast = it },
                            )
                        }
                    }
                    is Screen.Downloads -> DownloadsScreen(lang = lang, onBack = { pop() }, onToast = { toast = it })
                }
            }

            val message = toast
            if (message != null && !message.isBlank()) {
                BoxedToast(message)
            }

            val storageItem = pendingStorage
            if (storageItem != null) {
                AlertDialog(
                    onDismissRequest = { pendingStorage = null },
                    title = { Text(if (fr) "Stockage pour les firmwares" else "Storage for firmwares") },
                    text = {
                        Text(
                            if (fr) "Autorisez Multi-Android à enregistrer les firmwares dans Téléchargements/Multi-Android. Sans cette autorisation, le fichier va dans la zone de l'app."
                            else "Allow Multi-Android to save firmwares in Downloads/Multi-Android. Without this permission, the file goes to the app's own folder."
                        )
                    },
                    confirmButton = {
                        Button(onClick = { pendingStorage = null; askStorage() }) { Text(if (fr) "Autoriser" else "Allow") }
                    },
                    dismissButton = {
                        Row {
                            TextButton(onClick = {
                                pendingStorage = null
                                DownloadService.start(c, storageItem)
                                toast = if (fr) "Téléchargement démarré." else "Download started."
                            }) { Text(if (fr) "Télécharger quand même" else "Download anyway") }
                            TextButton(onClick = { pendingStorage = null }) { Text(if (fr) "Annuler" else "Cancel") }
                        }
                    },
                )
            }

            if (pendingInstall) {
                AlertDialog(
                    onDismissRequest = { pendingInstall = false },
                    title = { Text(if (fr) "Installer une application" else "Install an app") },
                    text = {
                        Text(
                            if (fr) "Pour installer AEmulator ou iDroid, autorisez Multi-Android à installer des applications inconnues. Android ouvrira l'écran de réglage."
                            else "To install AEmulator or iDroid, allow Multi-Android to install unknown apps. Android opens the settings screen."
                        )
                    },
                    confirmButton = {
                        Button(onClick = { pendingInstall = false; askInstall() }) { Text(if (fr) "Autoriser" else "Allow") }
                    },
                    dismissButton = { TextButton(onClick = { pendingInstall = false }) { Text(if (fr) "Annuler" else "Cancel") } },
                )
            }
        }
    }
}

@Composable
private fun BoxedToast(message: String) {
    BoxedToastSurface(message)
}

@Composable
private fun BoxedToastSurface(message: String) {
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.navigationBars), verticalArrangement = Arrangement.Bottom) {
        Surface(
            color = Color(0xFF1E293B), shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth().padding(16.dp),
        ) {
            Text(message, color = Color(0xFFE6EDF3), modifier = Modifier.padding(12.dp), fontSize = 13.sp)
        }
    }
}

@Composable
private fun PermissionScreen(
    fr: Boolean,
    tick: Int,
    onAskNotifications: () -> Unit,
    onAskStorage: () -> Unit,
    onAskInstall: () -> Unit,
    onDone: () -> Unit,
) {
    val c = LocalContext.current
    val notif = remember(tick) { notifGranted(c) }
    val storage = remember(tick) { storageGranted(c) }
    val install = remember(tick) { installGranted(c) }
    val canStart = notif && storage

    Surface(color = Color(0xFF0B0F14)) {
        Column(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).windowInsetsPadding(WindowInsets.navigationBars)
                .verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("Multi-Android", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Color(0xFF6FA8FF))
            Text(
                if (fr) "Bienvenue. Multi-Android a besoin de quelques autorisations pour télécharger et lancer des firmwares en toute sécurité."
                else "Welcome. Multi-Android needs a few permissions to download and launch firmwares safely.",
                color = Color(0xFFA9B4C4), fontSize = 14.sp,
            )
            PermissionCard(
                title = if (fr) "Notifications" else "Notifications",
                desc = if (fr) "Pour suivre la progression des téléchargements de firmwares et vous prévenir à la fin."
                else "To show firmware download progress and tell you when a download is done.",
                granted = notif, fr = fr, onAsk = onAskNotifications,
            )
            PermissionCard(
                title = if (fr) "Stockage des firmwares" else "Firmware storage",
                desc = if (fr) "Pour enregistrer les firmwares dans Téléchargements/Multi-Android, avec assez de place pour les archives ZIP et tar."
                else "To save firmwares in Downloads/Multi-Android, with enough room for ZIP and tar archives.",
                granted = storage, fr = fr, onAsk = onAskStorage,
            )
            PermissionCard(
                title = if (fr) "Installation d'applications" else "App installation",
                desc = if (fr) "Pour installer AEmulator et iDroid en un tap depuis leurs versions officielles."
                else "To install AEmulator and iDroid in one tap from their official releases.",
                granted = install, fr = fr, onAsk = onAskInstall,
            )
            Spacer(Modifier.height(4.dp))
            Button(onClick = onDone, enabled = canStart, modifier = Modifier.fillMaxWidth()) {
                Text(if (fr) "Commencer" else "Get started")
            }
            if (!canStart) {
                Text(
                    if (fr) "Autorisez les notifications et le stockage pour continuer. L'installation d'applications reste facultative."
                    else "Allow notifications and storage to continue. App installation stays optional.",
                    color = Color(0xFFA9B4C4), fontSize = 12.sp,
                )
            }
        }
    }
}

@Composable
private fun PermissionCard(title: String, desc: String, granted: Boolean, fr: Boolean, onAsk: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF161B22))) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(title, fontWeight = FontWeight.SemiBold, color = Color(0xFFE6EDF3), modifier = Modifier.weight(1f))
                Badge(if (granted) (if (fr) "Autorisée" else "Allowed") else (if (fr) "À autoriser" else "To allow"), if (granted) Color(0xFF7BD88F) else Color(0xFFFFC857))
            }
            Text(desc, color = Color(0xFFA9B4C4), fontSize = 12.sp)
            if (!granted) {
                Button(onClick = onAsk, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)) {
                    Text(if (fr) "Autoriser" else "Allow")
                }
            }
        }
    }
}

@Composable
private fun HomeScreen(
    c: Context,
    fr: Boolean,
    phone: Phone,
    catalogue: Catalogue,
    tick: Int,
    onOpen: (String) -> Unit,
    onPermissions: () -> Unit,
    onRefresh: () -> Unit,
) {
    val notif = remember(tick) { notifGranted(c) }
    val storage = remember(tick) { storageGranted(c) }
    val install = remember(tick) { installGranted(c) }
    LazyColumn(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).windowInsetsPadding(WindowInsets.navigationBars).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Column {
                Text("Multi-Android", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Color(0xFF6FA8FF))
                Text(
                    if (fr) "Toutes les plateformes dans une seule application." else "Every platform in one single app.",
                    color = Color(0xFFA9B4C4), fontSize = 14.sp,
                )
            }
        }
        item { PhoneCard(phone, fr) }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF161B22))) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(if (fr) "Autorisations" else "Permissions", fontWeight = FontWeight.SemiBold, color = Color(0xFFE6EDF3), modifier = Modifier.weight(1f))
                        TextButton(onClick = onPermissions) { Text(if (fr) "Gérer" else "Manage") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Badge(if (fr) "Notifications" else "Notifications", if (notif) Color(0xFF7BD88F) else Color(0xFFFFC857))
                        Badge(if (fr) "Stockage" else "Storage", if (storage) Color(0xFF7BD88F) else Color(0xFFFFC857))
                        Badge(if (fr) "Installation" else "Install", if (install) Color(0xFF7BD88F) else Color(0xFFFFC857))
                    }
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (fr) "Plateformes" else "Platforms", fontSize = 21.sp, fontWeight = FontWeight.Bold, color = Color(0xFFE6EDF3), modifier = Modifier.weight(1f))
                TextButton(onClick = onRefresh) { Text(if (fr) "Actualiser" else "Refresh") }
            }
        }
        items(PLATFORMS, key = { it.id }) { p ->
            val verdict = platformVerdict(p, phone)
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF161B22)),
                modifier = Modifier.fillMaxWidth().clickable { onOpen(p.id) },
            ) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Surface(color = p.accent.copy(alpha = 0.18f), shape = RoundedCornerShape(12.dp)) {
                            Text(p.glyph, color = p.accent, fontWeight = FontWeight.Bold, fontSize = 22.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            Text(p.title, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = Color(0xFFE6EDF3))
                            Text(if (fr) p.descFr else p.descEn, color = Color(0xFFA9B4C4), fontSize = 12.sp)
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Badge(verdict.label)
                        Text(if (fr) verdict.lineFr else verdict.lineEn, color = Color(0xFFA9B4C4), fontSize = 12.sp, modifier = Modifier.weight(1f))
                        Text("→", color = p.accent, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                    }
                }
            }
        }
        item {
            Text(
                if (fr) "Catalogue : ${catalogue.allSources.size} sources officielles." else "Catalogue: ${catalogue.allSources.size} official sources.",
                color = Color(0xFF6B7280), fontSize = 11.sp,
            )
        }
    }
}

private fun platformVerdict(p: PlatformInfo, phone: Phone): Verdict = when (p.id) {
    "harmony" -> Compat.harmony(phone)
    "ios" -> Compat.idroid(phone)
    "android" -> Compat.firmwareCatalogue(phone)
    "linux" -> Compat.linux(phone)
    else -> Compat.windowsApps(phone)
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
            Text(
                if (fr) "Noyau ${p.kernel} · %.1f Go de RAM · %.1f Go libres".format(p.ramGb, p.freeGb)
                else "Kernel ${p.kernel} · %.1f GB RAM · %.1f GB free".format(p.ramGb, p.freeGb),
                color = Color(0xFFA9B4C4), fontSize = 12.sp,
            )
        }
    }
}

@Composable
private fun PlatformScreen(
    info: PlatformInfo,
    c: Context,
    fr: Boolean,
    lang: String,
    phone: Phone,
    emuPhone: com.cameleonnbss.multiandroid.emulator.PhoneInfo,
    catalogue: Catalogue,
    tasks: List<DownloadTask>,
    activeDownloads: Int,
    onBack: () -> Unit,
    onSource: (String) -> Unit,
    onDownloads: () -> Unit,
    onDownload: (FirmwareItem) -> Unit,
    onLaunchTask: (FirmwareItem, DownloadTask) -> Unit,
    onOpenEngine: () -> Boolean,
    onOpenInstalled: (String) -> Boolean,
    onInstallPermission: () -> Unit,
) {
    val verdict = platformVerdict(info, phone)
    val blocked = verdict.support == Support.UNSUPPORTED
    val sources = remember(info.id, catalogue) {
        catalogue.categories.filter { it.id in info.categories }.flatMap { it.sources }
    }
    var entries by remember(info.id, catalogue) { mutableStateOf<List<Entry>?>(null) }
    var loadError by remember(info.id, catalogue) { mutableStateOf<String?>(null) }
    var tick by remember { mutableStateOf(0) }

    LaunchedEffect(info.id, catalogue, tick) {
        entries = null
        loadError = null
        val res = withContext(Dispatchers.IO) {
            runCatching {
                val out = ArrayList<Entry>()
                for (s in sources) {
                    if (s.isStaticSource) {
                        for (p in s.items) {
                            if (!p.portal && p.fileName != null) {
                                out.add(
                                    Entry(
                                        s,
                                        FirmwareItem(
                                            id = Sources.stableId(p.url),
                                            title = p.name.get(lang),
                                            sourceId = s.id,
                                            sourceName = s.name,
                                            fileName = p.fileName,
                                            url = p.url,
                                            size = p.size,
                                            version = p.version,
                                            android = p.android,
                                            date = p.date,
                                            sha256 = p.sha256,
                                            notes = p.notes?.get(lang),
                                            portalOnly = false,
                                            pageUrl = s.homepage,
                                        ),
                                    )
                                )
                            }
                        }
                    } else if (s.isReleaseSource) {
                        runCatching { Sources.loadReleaseItems(s, lang) }.getOrNull()?.forEach { out.add(Entry(s, it)) }
                    }
                }
                out
            }
        }
        res.onSuccess { entries = it }
        res.onFailure { loadError = it.message ?: it.javaClass.simpleName }
    }

    LazyColumn(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).windowInsetsPadding(WindowInsets.navigationBars).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onBack, contentPadding = PaddingValues(0.dp)) { Text("← " + (if (fr) "Accueil" else "Home"), fontSize = 15.sp) }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onDownloads) { Text((if (fr) "Téléchargements" else "Downloads") + if (activeDownloads > 0) " ($activeDownloads)" else "") }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(color = info.accent.copy(alpha = 0.18f), shape = RoundedCornerShape(12.dp)) {
                        Text(info.glyph, color = info.accent, fontWeight = FontWeight.Bold, fontSize = 24.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(info.title, fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Color(0xFFE6EDF3))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Badge(verdict.label)
                            Text(if (fr) info.descFr else info.descEn, color = Color(0xFFA9B4C4), fontSize = 12.sp)
                        }
                    }
                }
                Text(
                    if (fr) verdict.lineFr else verdict.lineEn,
                    color = when (verdict.support) {
                        Support.WORKS -> Color(0xFF7BD88F)
                        Support.MAY_WORK -> Color(0xFFFFC857)
                        Support.UNSUPPORTED -> Color(0xFFFF6B6B)
                    }, fontSize = 13.sp,
                )
                if (verdict.needsFr.isNotEmpty()) {
                    Text(if (fr) verdict.needsFr else verdict.needsEn, color = Color(0xFF6B7280), fontSize = 11.sp)
                }
            }
        }

        if (info.id == "harmony") {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF161B22))) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(if (fr) "Moteur HarmonyOS intégré" else "Built-in HarmonyOS engine", fontWeight = FontWeight.SemiBold, color = Color(0xFFE6EDF3), modifier = Modifier.weight(1f))
                            Badge(verdict.label)
                        }
                        Text(
                            if (fr) "Le moteur est dans Multi-Android. Créez un conteneur : il télécharge le firmware HarmonyOS depuis les serveurs HUAWEI. Aucun APK séparé."
                            else "The engine is inside Multi-Android. Create a container: it downloads HarmonyOS firmware from HUAWEI servers. No separate APK.",
                            color = Color(0xFFA9B4C4), fontSize = 12.sp,
                        )
                        Button(onClick = { onOpenEngine() }, enabled = !blocked) { Text(if (fr) "Lancer le moteur" else "Launch engine") }
                        if (blocked) Text(if (fr) "Téléchargement bloqué : Incompatible." else "Download blocked: Incompatible.", color = Color(0xFFFF6B6B), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        if (info.id == "windows") {
            item {
                val wf = Catalog.windowsFull
                val wv = Compat.windowsFull()
                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF161B22))) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(if (fr) "Windows complet" else "Full Windows", fontWeight = FontWeight.SemiBold, color = Color(0xFFE6EDF3), modifier = Modifier.weight(1f))
                            Badge(wv.label)
                        }
                        Text(if (fr) wf.descFr else wf.descEn, color = Color(0xFFA9B4C4), fontSize = 12.sp)
                        Button(onClick = { }, enabled = false) { Text("En développement") }
                    }
                }
            }
        }

        if (blocked) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF2A1215))) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(if (fr) "Téléchargement bloqué" else "Download blocked", fontWeight = FontWeight.SemiBold, color = Color(0xFFFF6B6B))
                        Text(
                            if (fr) "Cette plateforme est Incompatible avec ce téléphone. Les téléchargements et le lancement sont désactivés."
                            else "This platform is Incompatible with this phone. Downloads and launching are disabled.",
                            color = Color(0xFFA9B4C4), fontSize = 12.sp,
                        )
                    }
                }
            }
        } else {
            item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (fr) "Firmwares téléchargeables" else "Downloadable firmwares", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Color(0xFFE6EDF3), modifier = Modifier.weight(1f))
                    TextButton(onClick = { tick++ }) { Text(if (fr) "Recharger" else "Reload") }
                }
            }
            val error = loadError
            val list = entries
            when {
                error != null -> item {
                    Text(
                        (if (fr) "Impossible de charger la liste : " else "Cannot load the list: ") + error,
                        color = Color(0xFFFF6B6B), fontSize = 12.sp,
                    )
                }
                list == null -> item {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        LinearProgressIndicator(Modifier.weight(1f))
                        Text(if (fr) "Chargement…" else "Loading…", color = Color(0xFFA9B4C4), fontSize = 12.sp)
                    }
                }
                list.isEmpty() -> item {
                    Text(
                        if (fr) "Aucun fichier direct pour cette plateforme. Ouvrez une source officielle ci-dessous pour voir ses firmwares."
                        else "No direct file for this platform. Open an official source below to see its firmwares.",
                        color = Color(0xFFA9B4C4), fontSize = 12.sp,
                    )
                }
                else -> items(list, key = { it.item.id + "|" + it.source.id }) { e ->
                    FirmwareRow(
                        entry = e, fr = fr, lang = lang, emuPhone = emuPhone, tasks = tasks,
                        onDownload = { onDownload(e.item) },
                        onLaunch = { item, task ->
                            if (item.sourceId == "multiandroid_engine" && item.fileName?.endsWith(".apk", true) == true) {
                                if (!onOpenEngine()) onLaunchTask(item, task)
                            } else onLaunchTask(item, task)
                        },
                    )
                }
            }

            item {
                Text(if (fr) "Applications et sources officielles" else "Apps and official sources", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Color(0xFFE6EDF3))
            }
            items(sources, key = { "src-" + it.id }) { s ->
                val sv = ECompat.source(s, emuPhone)
                val installed = remember(tick, s.id) { packageForSource(s.id)?.let { isPackageInstalled(c, it) } == true }
                SourceRow(
                    s = s, fr = fr, lang = lang, verdict = sv, installed = installed,
                    onOpen = { onSource(s.id) },
                    onSite = { openBrowser(c, s.homepage) },
                    onLaunch = { onOpenInstalled(s.id) },
                    onInstallPermission = onInstallPermission,
                )
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun SourceRow(
    s: Source,
    fr: Boolean,
    lang: String,
    verdict: com.cameleonnbss.multiandroid.emulator.CompatVerdict,
    installed: Boolean,
    onOpen: () -> Unit,
    onSite: () -> Unit,
    onLaunch: () -> Boolean,
    onInstallPermission: () -> Unit,
) {
    val label = when (verdict.level) {
        CompatLevel.OK -> "Compatible"
        CompatLevel.MAYBE -> "Peut fonctionner"
        CompatLevel.NO -> "Incompatible"
    }
    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF161B22))) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(s.name, fontWeight = FontWeight.SemiBold, color = Color(0xFFE6EDF3), modifier = Modifier.weight(1f))
                Badge(label)
            }
            Text(s.description.get(lang), color = Color(0xFFA9B4C4), fontSize = 12.sp)
            if (verdict.level == CompatLevel.NO) {
                Text(verdict.reason(lang), color = Color(0xFFFF6B6B), fontSize = 12.sp)
                Text(if (fr) "Téléchargement bloqué : Incompatible." else "Download blocked: Incompatible.", color = Color(0xFFFF6B6B), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            } else {
                Text(verdict.reason(lang), color = Color(0xFFA9B4C4), fontSize = 11.sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (verdict.level != CompatLevel.NO) {
                    Button(onClick = onOpen, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
                        Text(if (fr) "Voir les firmwares" else "View firmwares")
                    }
                    if (installed) {
                        Button(onClick = { if (!onLaunch()) onInstallPermission() }, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
                            Text(if (fr) "Lancer" else "Launch")
                        }
                    }
                }
                OutlinedButton(onClick = onSite, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
                    Text(if (fr) "Site officiel" else "Official site")
                }
            }
        }
    }
}

@Composable
private fun FirmwareRow(
    entry: Entry,
    fr: Boolean,
    lang: String,
    emuPhone: com.cameleonnbss.multiandroid.emulator.PhoneInfo,
    tasks: List<DownloadTask>,
    onDownload: (FirmwareItem) -> Unit,
    onLaunch: (FirmwareItem, DownloadTask) -> Unit,
) {
    val item = entry.item
    val verdict = ECompat.firmware(item, entry.source, emuPhone, null)
    val label = when (verdict.level) {
        CompatLevel.OK -> "Compatible"
        CompatLevel.MAYBE -> "Peut fonctionner"
        CompatLevel.NO -> "Incompatible"
    }
    val task = tasks.firstOrNull { it.id == item.id }
    val active = task != null && (task.status == TaskStatus.RUNNING || task.status == TaskStatus.QUEUED || task.status == TaskStatus.VERIFYING || task.status == TaskStatus.SAVING || task.status == TaskStatus.PAUSED)
    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF161B22))) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(item.title, fontWeight = FontWeight.SemiBold, color = Color(0xFFE6EDF3), modifier = Modifier.weight(1f), fontSize = 14.sp)
                Badge(label)
            }
            item.fileName?.let { Text(it, color = Color(0xFFA9B4C4), fontSize = 11.sp, fontFamily = FontFamily.Monospace) }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                item.size?.let { Badge(formatBytes(it), Color(0xFF6FA8FF)) }
                item.version?.let { Badge("v" + it.removePrefix("v"), Color(0xFFB7A6FF)) }
                Badge(entry.source.name, Color(0xFF6B7280))
            }
            if (verdict.level == CompatLevel.NO) {
                Text(verdict.reason(lang).ifBlank { if (fr) "Incompatible avec ce téléphone." else "Incompatible with this phone." }, color = Color(0xFFFF6B6B), fontSize = 12.sp)
                Text(if (fr) "Téléchargement bloqué." else "Download blocked.", color = Color(0xFFFF6B6B), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            } else {
                if (verdict.reason(lang).isNotBlank()) Text(verdict.reason(lang), color = Color(0xFFA9B4C4), fontSize = 11.sp)
                if (task != null && active) {
                    val fraction = if (task.totalBytes > 0) (task.downloadedBytes.toFloat() / task.totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
                    if (task.totalBytes > 0) LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
                    else LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    val pct = if (task.totalBytes > 0) progressPercent(task.downloadedBytes, task.totalBytes) else 0
                    Text(
                        if (task.status == TaskStatus.PAUSED) (if (fr) "En pause · $pct %" else "Paused · $pct %")
                        else (if (fr) "Téléchargement… $pct % · ${formatBytes(task.downloadedBytes)} / ${formatBytes(task.totalBytes)}" else "Downloading… $pct % · ${formatBytes(task.downloadedBytes)} / ${formatBytes(task.totalBytes)}"),
                        color = Color(0xFFA9B4C4), fontSize = 11.sp,
                    )
                }
                if (task != null && task.status == TaskStatus.FAILED) {
                    Text((if (fr) "Échec : " else "Failed: ") + (task.error ?: "?"), color = Color(0xFFFF6B6B), fontSize = 11.sp)
                }
                if (task != null && task.status == TaskStatus.DONE && task.savedUri != null) {
                    Text((if (fr) "Téléchargé : " else "Saved: ") + (task.savedLabel ?: ""), color = Color(0xFF7BD88F), fontSize = 11.sp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (task == null || task.status == TaskStatus.FAILED || task.status == TaskStatus.CANCELED) {
                        Button(onClick = { onDownload(item) }, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)) {
                            Text(if (fr) "Télécharger" else "Download")
                        }
                    }
                    if (task != null && task.status == TaskStatus.DONE && task.savedUri != null) {
                        Button(onClick = { onLaunch(item, task) }, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)) {
                            Text(when {
                                item.fileName?.endsWith(".apk", true) == true -> if (fr) "Installer / Lancer" else "Install / Launch"
                                else -> if (fr) "Lancer" else "Launch"
                            })
                        }
                    }
                }
            }
        }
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
