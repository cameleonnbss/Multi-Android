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
import androidx.compose.foundation.layout.size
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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cameleonnbss.multiandroid.R
import com.cameleonnbss.multiandroid.Store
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
import com.cameleonnbss.multiandroid.emulator.openBrowser
import com.cameleonnbss.multiandroid.emulator.progressPercent
import com.cameleonnbss.multiandroid.shared.Release
import com.cameleonnbss.multiandroid.shared.Settings as AppSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/** Single entry point of Multi-Android: onboarding, platform home, platform pages, in-app engines and downloads. */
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
    val icon: Int,
    val descFr: String,
    val descEn: String,
    val categories: List<String>,
    val accent: Color,
)

private val PLATFORMS = listOf(
    PlatformInfo(
        "harmony", "HarmonyOS", "H", R.drawable.ic_layers,
        "Moteur HarmonyOS intégré et firmware depuis les serveurs HUAWEI.",
        "Built-in HarmonyOS engine and firmware from HUAWEI servers.",
        listOf("harmonyos"), Brand.Accent,
    ),
    PlatformInfo(
        "ios", "iOS", "i", R.drawable.ic_phone_android,
        "Moteur iDroid intégré : importez un firmware IPSW puis démarrez iOS dans l'application, sans APK externe.",
        "Built-in iDroid engine: import an IPSW firmware then start iOS inside the app, with no external APK.",
        emptyList(), Brand.Accent,
    ),
    PlatformInfo(
        "android", "Android", "A", R.drawable.ic_apps,
        "Module Android (AEmulator), ROMs personnalisées, GSI AOSP et firmwares constructeur.",
        "Android module (AEmulator), custom ROMs, AOSP GSI and OEM firmware.",
        listOf("custom_roms", "stock"), Brand.Accent,
    ),
    PlatformInfo(
        "linux", "Linux", "L", R.drawable.ic_terminal,
        "Module Linux (proot) : Alpine, Debian, Ubuntu Base, Arch Linux ARM et Kali téléchargeables, terminal intégré.",
        "Linux module (proot): Alpine, Debian, Ubuntu Base, Arch Linux ARM and Kali downloadable, built-in terminal.",
        listOf("linux"), Brand.Accent,
    ),
    PlatformInfo(
        "windows", "Windows", "W", R.drawable.ic_laptop_mac,
        "Module Windows (Wine / Box64) : applications et jeux Windows dans l'app. Windows complet : Incompatible.",
        "Windows module (Wine / Box64): Windows applications and games in the app. Full Windows: Incompatible.",
        emptyList(), Brand.Accent,
    ),
)

private data class Entry(val source: Source, val item: FirmwareItem)

private sealed interface Screen {
    data object Home : Screen
    data class Platform(val id: String) : Screen
    data class Source(val id: String) : Screen
    data object Downloads : Screen
    data object About : Screen
    data object Licenses : Screen
    data class Engine(val platformId: String, val taskId: String? = null) : Screen
}

private const val PREFS = "multiandroid_hub"
private const val KEY_ONBOARDED = "onboarded_v2"

private fun notifGranted(c: Context): Boolean =
    Build.VERSION.SDK_INT < 33 || c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

private fun storageGranted(c: Context): Boolean =
    Build.VERSION.SDK_INT < 30 || Environment.isExternalStorageManager()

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

    // ---- updates of the app (UpdateCenter.kt) ----
    var startupUpdate by remember { mutableStateOf<List<Release>?>(null) }
    var allowInstall by remember { mutableStateOf(false) }
    val unknownSourcesLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        val f = UpdateCenter.ready
        if (f != null && UpdateCenter.canInstall(c)) {
            if (UpdateCenter.install(c, f)) { UpdateCenter.consume(); startupUpdate = null } else UpdateCenter.failInstall()
        }
        allowInstall = false
    }
    fun installReady() {
        val f = UpdateCenter.ready ?: return
        if (UpdateCenter.canInstall(c)) {
            if (UpdateCenter.install(c, f)) { UpdateCenter.consume(); startupUpdate = null } else UpdateCenter.failInstall()
        } else allowInstall = true
    }
    fun askUnknownSources() {
        try { unknownSourcesLauncher.launch(UpdateCenter.unknownSourcesIntent(c)) }
        catch (_: Throwable) { openSettings(Settings.ACTION_APPLICATION_DETAILS_SETTINGS) }
    }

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

    fun startDownload(item: FirmwareItem) {
        val source = catalogue.source(item.sourceId)
        val verdict = if (source != null) ECompat.firmware(item, source, emuPhone, null) else com.cameleonnbss.multiandroid.emulator.CompatVerdict.ok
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

    LaunchedEffect(onboarded) {
        if (!onboarded) return@LaunchedEffect
        if (!Store.app(c).on(AppSettings.CHECK)) return@LaunchedEffect
        val list = UpdateCenter.check(c)
        val r = list.firstOrNull()
        if (r != null && Store.app(c)[AppSettings.LATER] != "${r.version}") startupUpdate = list
    }

    LaunchedEffect(UpdateCenter.ready) {
        if (UpdateCenter.ready != null) installReady()
    }

    LaunchedEffect(Unit) {
        refreshCatalogue@ run {
            val res = withContext(Dispatchers.IO) { runCatching { CatalogueStore.refresh(c) } }
            res.onSuccess { catalogue = it }
        }
    }

    LaunchedEffect(toast) {
        if (toast != null) {
            kotlinx.coroutines.delay(4500)
            toast = null
        }
    }

    MaterialTheme(colorScheme = Brand.darkScheme()) {
        Surface(color = Brand.Bg) {
            if (!onboarded || forcePermissions) {
                PermissionScreen(
                    fr = fr,
                    tick = permTick,
                    onAskNotifications = { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                    onAskStorage = { askStorage() },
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
                        onLicenses = { push(Screen.Licenses) },
                        onAbout = { push(Screen.About) },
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
                                onLaunchTask = { _, task -> push(Screen.Engine(info.id, task.id)) },
                                onOpenEngine = { push(Screen.Engine(info.id)) },
                                onOpenHarmony = { Installer.open(c, c.packageName, Catalog.OWN_ENGINE_ACTIVITY) },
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
                    is Screen.Licenses -> LicensesScreen(c = c, fr = fr, onBack = { pop() })
                    is Screen.About -> AboutScreen(
                        c = c, fr = fr, onBack = { pop() },
                        onPermissions = { forcePermissions = true },
                        onLicenses = { push(Screen.Licenses) },
                        onInstall = { installReady() },
                    )
                    is Screen.Engine -> {
                        val info = PLATFORMS.firstOrNull { it.id == screen.platformId }
                        if (info == null) {
                            LaunchedEffect(Unit) { pop() }
                        } else {
                            val task = screen.taskId?.let { id -> tasks.firstOrNull { it.id == id } }
                            EngineScreen(
                                platformId = info.id, fr = fr, accent = info.accent,
                                blocked = platformVerdict(info, phone).support == Support.UNSUPPORTED,
                                autoImportUri = task?.savedUri, autoImportName = task?.fileName,
                                autoImportKey = screen.taskId ?: "",
                                onBack = { pop() },
                                onOpenHarmony = { Installer.open(c, c.packageName, Catalog.OWN_ENGINE_ACTIVITY) },
                                onToast = { toast = it },
                            )
                        }
                    }
                }
            }

            val message = toast
            if (message != null && !message.isBlank()) {
                BoxedToast(message)
            }

            val update = startupUpdate
            if (update != null && update.isNotEmpty() && onboarded && !forcePermissions) {
                AppUpdateDialog(update, fr, onInstall = { installReady() }) { startupUpdate = null }
            }

            if (allowInstall) {
                AlertDialog(
                    onDismissRequest = { allowInstall = false },
                    title = { Text(if (fr) "Installer la mise à jour" else "Install the update") },
                    text = {
                        Text(
                            if (fr) "Pour installer la nouvelle version, autorisez Multi-Android à installer des applications. Android ouvre ensuite son installateur : la mise à jour remplace l'application existante et conserve vos réglages."
                            else "To install the new version, allow Multi-Android to install apps. Android then opens its installer: the update replaces the current app and keeps your settings."
                        )
                    },
                    confirmButton = { Button(onClick = { askUnknownSources() }) { Text(if (fr) "Autoriser" else "Allow") } },
                    dismissButton = { TextButton(onClick = { allowInstall = false }) { Text(if (fr) "Annuler" else "Cancel") } },
                )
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
        }
    }
}

@Composable
private fun BoxedToast(message: String) {
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.navigationBars), verticalArrangement = Arrangement.Bottom) {
        Surface(
            color = Color(0xFF1E293B), shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth().padding(16.dp),
        ) {
            Text(message, color = Color(0xFFE8EEF9), modifier = Modifier.padding(12.dp), fontSize = 13.sp)
        }
    }
}

@Composable
private fun PermissionScreen(
    fr: Boolean,
    tick: Int,
    onAskNotifications: () -> Unit,
    onAskStorage: () -> Unit,
    onDone: () -> Unit,
) {
    val c = LocalContext.current
    val notif = remember(tick) { notifGranted(c) }
    val storage = remember(tick) { storageGranted(c) }
    val canStart = notif && storage

    Surface(color = Brand.Bg) {
        Column(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).windowInsetsPadding(WindowInsets.navigationBars)
                .verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("Multi-Android", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Brand.Accent)
            Text(
                if (fr) "Bienvenue. Tout se passe dans Multi-Android. Deux autorisations suffisent pour télécharger et importer les firmwares dans les modules intégrés."
                else "Welcome. Everything happens inside Multi-Android. Two permissions are enough to download firmwares and import them into the built-in modules.",
                color = Brand.Muted, fontSize = 14.sp,
            )
            PermissionCard(
                title = "Notifications",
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
            Spacer(Modifier.height(4.dp))
            Button(onClick = onDone, enabled = canStart, modifier = Modifier.fillMaxWidth()) {
                Text(if (fr) "Commencer" else "Get started")
            }
            if (!canStart) {
                Text(
                    if (fr) "Autorisez les notifications et le stockage pour continuer."
                    else "Allow notifications and storage to continue.",
                    color = Brand.Muted, fontSize = 12.sp,
                )
            }
        }
    }
}

@Composable
private fun PermissionCard(title: String, desc: String, granted: Boolean, fr: Boolean, onAsk: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = Brand.Card)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(title, fontWeight = FontWeight.SemiBold, color = Brand.Text, modifier = Modifier.weight(1f))
                Badge(if (granted) (if (fr) "Autorisée" else "Allowed") else (if (fr) "À autoriser" else "To allow"), if (granted) Brand.Ok else Brand.May)
            }
            Text(desc, color = Brand.Muted, fontSize = 12.sp)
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
    onLicenses: () -> Unit,
    onAbout: () -> Unit,
    onRefresh: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    LazyColumn(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).windowInsetsPadding(WindowInsets.navigationBars).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("Multi-Android", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Brand.Accent)
                    Text(
                        if (fr) "Toutes les plateformes dans une seule application. Tout se passe dans l'app." else "Every platform in one single app. Everything happens inside the app.",
                        color = Brand.Muted, fontSize = 14.sp,
                    )
                }
                Box {
                    IconButton(onClick = { menu = true }) {
                        Icon(painterResource(R.drawable.ic_more_vert), contentDescription = if (fr) "Menu" else "Menu", tint = Brand.Text)
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = Brand.Card) {
                        DropdownMenuItem(
                            text = { Text(if (fr) "Autorisations" else "Permissions", color = Brand.Text) },
                            leadingIcon = { Icon(painterResource(R.drawable.ic_lock), null, tint = Brand.Accent) },
                            onClick = { menu = false; onPermissions() },
                        )
                        DropdownMenuItem(
                            text = { Text(if (fr) "Licences" else "Licenses", color = Brand.Text) },
                            leadingIcon = { Icon(painterResource(R.drawable.ic_license), null, tint = Brand.Accent) },
                            onClick = { menu = false; onLicenses() },
                        )
                        DropdownMenuItem(
                            text = { Text(if (fr) "À propos" else "About", color = Brand.Text) },
                            leadingIcon = { Icon(painterResource(R.drawable.ic_info), null, tint = Brand.Accent) },
                            onClick = { menu = false; onAbout() },
                        )
                        DropdownMenuItem(
                            text = { Text(if (fr) "Actualiser le catalogue" else "Refresh catalogue", color = Brand.Text) },
                            leadingIcon = { Icon(painterResource(R.drawable.ic_refresh), null, tint = Brand.Accent) },
                            onClick = { menu = false; onRefresh() },
                        )
                    }
                }
            }
        }
        item { PhoneCard(phone, fr) }
        item {
            Text(if (fr) "Plateformes" else "Platforms", fontSize = 21.sp, fontWeight = FontWeight.Bold, color = Brand.Text)
        }
        items(PLATFORMS, key = { it.id }) { p ->
            val verdict = platformVerdict(p, phone)
            Card(
                colors = CardDefaults.cardColors(containerColor = Brand.Card),
                modifier = Modifier.fillMaxWidth().clickable { onOpen(p.id) },
            ) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Surface(color = Brand.Accent.copy(alpha = 0.16f), shape = RoundedCornerShape(14.dp)) {
                            Icon(painterResource(p.icon), contentDescription = null, tint = Brand.Accent, modifier = Modifier.padding(12.dp).size(26.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            Text(p.title, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = Brand.Text)
                            Text(if (fr) p.descFr else p.descEn, color = Brand.Muted, fontSize = 12.sp)
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Badge(verdict.label)
                        Text(if (fr) verdict.lineFr else verdict.lineEn, color = Brand.Muted, fontSize = 12.sp, modifier = Modifier.weight(1f))
                        Text("→", color = Brand.Accent, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                    }
                }
            }
        }
        item {
            Text(
                if (fr) "Catalogue : ${catalogue.allSources.size} sources officielles." else "Catalogue: ${catalogue.allSources.size} official sources.",
                color = Brand.Muted.copy(alpha = 0.7f), fontSize = 11.sp,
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
    Card(colors = CardDefaults.cardColors(containerColor = Brand.Card)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(if (fr) "Votre téléphone" else "Your phone", fontWeight = FontWeight.SemiBold, color = Brand.Text)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Badge(p.socVendor.ifEmpty { "?" }, Brand.Accent)
                Badge("Android ${p.release} · SDK ${p.sdk}", Brand.AccentSoft)
                Badge(if (p.arm64) "arm64" else "32 bits", if (p.arm64) Brand.Ok else Brand.No)
            }
            Text("${p.maker} ${p.model} · ${p.socText}", color = Brand.Muted, fontSize = 12.sp)
            Text(p.driver, color = Brand.Muted, fontSize = 12.sp)
            Text(
                if (fr) "Noyau ${p.kernel} · %.1f Go de RAM · %.1f Go libres".format(p.ramGb, p.freeGb)
                else "Kernel ${p.kernel} · %.1f GB RAM · %.1f GB free".format(p.ramGb, p.freeGb),
                color = Brand.Muted, fontSize = 12.sp,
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
    onOpenEngine: () -> Unit,
    onOpenHarmony: () -> Boolean,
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
                                    ),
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
                        Text(info.title, fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Color(0xFFE8EEF9))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Badge(verdict.label)
                            Text(if (fr) info.descFr else info.descEn, color = Color(0xFF9AA8C7), fontSize = 12.sp)
                        }
                    }
                }
                Text(
                    if (fr) verdict.lineFr else verdict.lineEn,
                    color = when (verdict.support) {
                        Support.WORKS -> Color(0xFF4ADE80)
                        Support.MAY_WORK -> Color(0xFFFBBF24)
                        Support.UNSUPPORTED -> Color(0xFFF87171)
                    }, fontSize = 13.sp,
                )
                if (verdict.needsFr.isNotEmpty()) {
                    Text(if (fr) verdict.needsFr else verdict.needsEn, color = Color(0xFF6B7280), fontSize = 11.sp)
                }
            }
        }

        item {
            val eng = Engines.of(info.id)
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF121A30))) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val engLabel = when (info.id) {
                        "windows" -> verdict.label
                        "linux" -> Compat.linux(phone).label
                        else -> if (eng.ready) "Compatible" else "En développement"
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(eng.name(fr), fontWeight = FontWeight.SemiBold, color = Color(0xFFE8EEF9), modifier = Modifier.weight(1f))
                        Badge(engLabel)
                    }
                    Text(eng.origin, color = Color(0xFF6B7280), fontSize = 11.sp)
                    Text(eng.state(fr), color = Color(0xFF9AA8C7), fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Button(onClick = onOpenEngine) { Text(if (fr) "Ouvrir le module" else "Open module") }
                        if (info.id == "harmony") {
                            OutlinedButton(onClick = { onOpenHarmony() }, enabled = !blocked) { Text(if (fr) "Lancer le moteur" else "Launch engine") }
                        }
                        if (info.id == "android") {
                            OutlinedButton(onClick = { runCatching { AemuLaunch.open(c) } }, enabled = !blocked) { Text(if (fr) "Démarrer" else "Start") }
                        }
                        if (info.id == "ios") {
                            OutlinedButton(onClick = { runCatching { IdroidLaunch.open(c) } }, enabled = !blocked) { Text(if (fr) "Démarrer" else "Start") }
                        }
                    }
                    if (blocked) {
                        Text(if (fr) "Téléchargement bloqué : Incompatible." else "Download blocked: Incompatible.", color = Color(0xFFF87171), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        if (info.id == "windows") {
            item {
                val wf = Catalog.windowsFull
                val wv = Compat.windowsFull()
                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF121A30))) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(if (fr) "Windows complet" else "Full Windows", fontWeight = FontWeight.SemiBold, color = Color(0xFFE8EEF9), modifier = Modifier.weight(1f))
                            Badge(wv.label)
                        }
                        Text(if (fr) wf.descFr else wf.descEn, color = Color(0xFF9AA8C7), fontSize = 12.sp)
                        Text(
                            if (fr) "Les applications et jeux Windows se lancent vraiment dans le module Windows ci-dessus (Wine + Box64). Windows complet (noyau, bureau, services) demande un noyau Windows et reste Incompatible sur un téléphone Android non modifié."
                            else "Windows applications and games really start in the Windows module above (Wine + Box64). Full Windows (kernel, desktop, services) needs a Windows kernel and stays Incompatible on a stock Android phone.",
                            color = Color(0xFF9AA8C7), fontSize = 12.sp,
                        )
                        Button(onClick = { }, enabled = false) { Text("Incompatible") }
                    }
                }
            }
        }

        if (blocked) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF2A1215))) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(if (fr) "Téléchargement bloqué" else "Download blocked", fontWeight = FontWeight.SemiBold, color = Color(0xFFF87171))
                        Text(
                            if (fr) "Cette plateforme est Incompatible avec ce téléphone. Les téléchargements et le lancement sont désactivés."
                            else "This platform is Incompatible with this phone. Downloads and launching are disabled.",
                            color = Color(0xFF9AA8C7), fontSize = 12.sp,
                        )
                    }
                }
            }
        }

        if (sources.any { it.items.isNotEmpty() } || entries?.isNotEmpty() == true) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (fr) "Firmwares téléchargeables" else "Downloadable firmwares", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Color(0xFFE8EEF9), modifier = Modifier.weight(1f))
                    TextButton(onClick = { tick++ }) { Text(if (fr) "Recharger" else "Reload") }
                }
            }
            val error = loadError
            val list = entries
            when {
                error != null -> item {
                    Text(
                        (if (fr) "Impossible de charger la liste : " else "Cannot load the list: ") + error,
                        color = Color(0xFFF87171), fontSize = 12.sp,
                    )
                }
                list == null -> item {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        LinearProgressIndicator(Modifier.weight(1f))
                        Text(if (fr) "Chargement…" else "Loading…", color = Color(0xFF9AA8C7), fontSize = 12.sp)
                    }
                }
                list.isEmpty() -> item {
                    Text(
                        if (fr) "Aucun fichier direct pour cette plateforme. Ouvrez une source officielle ci-dessous pour voir ses firmwares."
                        else "No direct file for this platform. Open an official source below to see its firmwares.",
                        color = Color(0xFF9AA8C7), fontSize = 12.sp,
                    )
                }
                else -> items(list, key = { it.item.id + "|" + it.source.id }) { e ->
                    FirmwareRow(
                        entry = e, fr = fr, lang = lang, emuPhone = emuPhone, tasks = tasks,
                        onDownload = { onDownload(e.item) },
                        onLaunch = { item, task -> onLaunchTask(item, task) },
                    )
                }
            }
        }

        if (sources.isNotEmpty()) {
            item {
                Text(if (fr) "Sources officielles" else "Official sources", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Color(0xFFE8EEF9))
            }
            items(sources, key = { "src-" + it.id }) { s ->
                val sv = ECompat.source(s, emuPhone)
                SourceRow(
                    s = s, fr = fr, lang = lang, verdict = sv,
                    onOpen = { onSource(s.id) },
                    onSite = { openBrowser(c, s.homepage) },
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
    onOpen: () -> Unit,
    onSite: () -> Unit,
) {
    val label = when (verdict.level) {
        CompatLevel.OK -> "Compatible"
        CompatLevel.MAYBE -> "Peut fonctionner"
        CompatLevel.NO -> "Incompatible"
    }
    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF121A30))) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(s.name, fontWeight = FontWeight.SemiBold, color = Color(0xFFE8EEF9), modifier = Modifier.weight(1f))
                Badge(label)
            }
            Text(s.description.get(lang), color = Color(0xFF9AA8C7), fontSize = 12.sp)
            if (verdict.level == CompatLevel.NO) {
                Text(verdict.reason(lang), color = Color(0xFFF87171), fontSize = 12.sp)
                Text(if (fr) "Téléchargement bloqué : Incompatible." else "Download blocked: Incompatible.", color = Color(0xFFF87171), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            } else {
                Text(verdict.reason(lang), color = Color(0xFF9AA8C7), fontSize = 11.sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (verdict.level != CompatLevel.NO) {
                    Button(onClick = onOpen, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
                        Text(if (fr) "Voir les firmwares" else "View firmwares")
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
    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF121A30))) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(item.title, fontWeight = FontWeight.SemiBold, color = Color(0xFFE8EEF9), modifier = Modifier.weight(1f), fontSize = 14.sp)
                Badge(label)
            }
            item.fileName?.let { Text(it, color = Color(0xFF9AA8C7), fontSize = 11.sp, fontFamily = FontFamily.Monospace) }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                item.size?.let { Badge(formatBytes(it), Color(0xFF818CF8)) }
                item.version?.let { Badge("v" + it.removePrefix("v"), Color(0xFFA5B4FC)) }
                Badge(entry.source.name, Color(0xFF6B7280))
            }
            if (verdict.level == CompatLevel.NO) {
                Text(verdict.reason(lang).ifBlank { if (fr) "Incompatible avec ce téléphone." else "Incompatible with this phone." }, color = Color(0xFFF87171), fontSize = 12.sp)
                Text(if (fr) "Téléchargement bloqué." else "Download blocked.", color = Color(0xFFF87171), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            } else {
                if (verdict.reason(lang).isNotBlank()) Text(verdict.reason(lang), color = Color(0xFF9AA8C7), fontSize = 11.sp)
                if (task != null && active) {
                    val fraction = if (task.totalBytes > 0) (task.downloadedBytes.toFloat() / task.totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
                    if (task.totalBytes > 0) LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
                    else LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    val pct = if (task.totalBytes > 0) progressPercent(task.downloadedBytes, task.totalBytes) else 0
                    Text(
                        if (task.status == TaskStatus.PAUSED) (if (fr) "En pause · $pct %" else "Paused · $pct %")
                        else (if (fr) "Téléchargement… $pct % · ${formatBytes(task.downloadedBytes)} / ${formatBytes(task.totalBytes)}" else "Downloading… $pct % · ${formatBytes(task.downloadedBytes)} / ${formatBytes(task.totalBytes)}"),
                        color = Color(0xFF9AA8C7), fontSize = 11.sp,
                    )
                }
                if (task != null && task.status == TaskStatus.FAILED) {
                    Text((if (fr) "Échec : " else "Failed: ") + (task.error ?: "?"), color = Color(0xFFF87171), fontSize = 11.sp)
                }
                if (task != null && task.status == TaskStatus.DONE && task.savedUri != null) {
                    Text((if (fr) "Téléchargé : " else "Saved: ") + (task.savedLabel ?: ""), color = Color(0xFF4ADE80), fontSize = 11.sp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (task == null || task.status == TaskStatus.FAILED || task.status == TaskStatus.CANCELED) {
                        Button(onClick = { onDownload(item) }, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)) {
                            Text(if (fr) "Télécharger" else "Download")
                        }
                    }
                    if (task != null && task.status == TaskStatus.DONE && task.savedUri != null) {
                        Button(onClick = { onLaunch(item, task) }, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)) {
                            Text(if (fr) "Lancer" else "Launch")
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
        "Compatible" -> Brand.Ok
        "Peut fonctionner" -> Brand.May
        "Incompatible" -> Brand.No
        "En développement" -> Brand.AccentSoft
        else -> Brand.Accent
    }
    Surface(color = c.copy(alpha = 0.16f), shape = RoundedCornerShape(6.dp)) {
        Text(text, color = c, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp))
    }
}
