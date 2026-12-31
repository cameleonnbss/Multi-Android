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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cameleonnbss.multiandroid.R
import com.cameleonnbss.multiandroid.Store
import com.cameleonnbss.multiandroid.emulator.CatalogueStore
import com.cameleonnbss.multiandroid.emulator.Compat as ECompat
import com.cameleonnbss.multiandroid.emulator.CompatLevel
import com.cameleonnbss.multiandroid.emulator.Device
import com.cameleonnbss.multiandroid.emulator.DownloadCenter
import com.cameleonnbss.multiandroid.emulator.DownloadService
import com.cameleonnbss.multiandroid.emulator.DownloadsScreen
import com.cameleonnbss.multiandroid.emulator.FirmwareItem
import com.cameleonnbss.multiandroid.emulator.Source
import com.cameleonnbss.multiandroid.emulator.SourceScreen
import com.cameleonnbss.multiandroid.emulator.TaskStatus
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
        try {
            enableEdgeToEdge()
            setContent { App(applicationContext) }
        } catch (e: Throwable) {
            // A broken engine, theme or resource must never keep the app closed.
            android.util.Log.e("MultiAndroid", "startup", e)
            startupFallback()
        }
    }

    /** Last resort when the Compose screen cannot start. */
    private fun startupFallback() {
        try {
            setContentView(android.widget.TextView(this).apply {
                text = "Multi-Android"
                textSize = 20f
                setTextColor(0xFFE8EEF9.toInt())
                setBackgroundColor(0xFF070B18.toInt())
                setPadding(64, 160, 64, 64)
            })
        } catch (_: Throwable) {
        }
    }
}

internal data class PlatformInfo(
    val id: String,
    val title: String,
    val glyph: String,
    val icon: Int,
    val descFr: String,
    val descEn: String,
    val categories: List<String>,
    val accent: Color,
)

internal val PLATFORMS = listOf(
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
        "Module Android (AEmulator) : appareils virtuels, images système, ROMs personnalisées et firmwares constructeur.",
        "Android module (AEmulator): virtual devices, system images, custom ROMs and OEM firmware.",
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
        "Module Windows (Wine / Box64) : applications et jeux Windows dans l'app. Windows complet : en développement.",
        "Windows module (Wine / Box64): Windows applications and games in the app. Full Windows: in development.",
        emptyList(), Brand.Accent,
    ),
)

internal data class Entry(val source: Source, val item: FirmwareItem)

private sealed interface Screen {
    data object Home : Screen
    data object Aemu : Screen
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
    val phone = remember { runCatching { Phone.of(c) }.getOrElse { Phone.fallback() } }
    val emuPhone = remember { runCatching { Device.detect() }.getOrElse { Device.fallback() } }
    var catalogue by remember { mutableStateOf(runCatching { CatalogueStore.load(c) }.getOrElse { CatalogueStore.empty() }) }
    var onboarded by remember { mutableStateOf(runCatching { prefs.getBoolean(KEY_ONBOARDED, false) }.getOrDefault(false)) }
    var forcePermissions by remember { mutableStateOf(false) }
    var toast by remember { mutableStateOf<String?>(null) }
    var pendingStorage by remember { mutableStateOf<FirmwareItem?>(null) }
    var pendingAfterAsk by remember { mutableStateOf<FirmwareItem?>(null) }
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
    val storageLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        permTick++
        val waiting = pendingAfterAsk
        pendingAfterAsk = null
        if (waiting != null && storageGranted(c)) {
            DownloadService.start(c, waiting)
            toast = if (fr) "Téléchargement démarré." else "Download started."
        }
    }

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
        val platform = PLATFORMS.firstOrNull { p ->
            p.categories.any { catId -> catalogue.category(catId)?.sources?.any { it.id == item.sourceId } == true }
        }
        val platformCheck = platform?.let { platformVerdict(it, phone) }
        if (platformCheck != null && platformCheck.support == Support.UNSUPPORTED) {
            toast = (if (fr) platformCheck.lineFr else platformCheck.lineEn)
                .ifBlank { if (fr) "Téléchargement bloqué : Incompatible." else "Download blocked: Incompatible." }
            return
        }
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
                        onOpen = { id -> if (id == "android") push(Screen.Aemu) else push(Screen.Platform(id)) },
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
                    is Screen.Aemu -> AemuPageScreen(
                        fr = fr, lang = lang, phone = phone, catalogue = catalogue,
                        onBack = { pop() },
                        onOpenCatalogue = { push(Screen.Platform("android")) },
                        onToast = { toast = it },
                    )
                    is Screen.Platform -> {
                        val info = PLATFORMS.firstOrNull { it.id == screen.id }
                        if (info == null) {
                            LaunchedEffect(Unit) { pop() }
                        } else if (info.id == "ios") {
                            IosScreen(
                                fr = fr, accent = info.accent,
                                autoImportUri = null, autoImportName = null, autoImportKey = "",
                                onBack = { pop() }, onToast = { toast = it },
                            )
                        } else {
                            PlatformScreen(
                                info = info, c = c, fr = fr, lang = lang, phone = phone, emuPhone = emuPhone,
                                catalogue = catalogue, tasks = tasks, activeDownloads = activeCount,
                                onBack = { pop() },
                                onSource = { push(Screen.Source(it)) },
                                onDownloads = { push(Screen.Downloads) },
                                onDownload = { startDownload(it) },
                                onToast = { toast = it },
                                onLaunchTask = { _, task -> push(Screen.Engine(info.id, task.id)) },
                                onOpenEngine = { if (info.id == "android") push(Screen.Aemu) else push(Screen.Engine(info.id)) },
                                onOpenHarmony = { Launcher.open(c, c.packageName, Catalog.OWN_ENGINE_ACTIVITY) },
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
                            if (info.id == "harmony") {
                                HarmonyModuleScreen(fr = fr, accent = info.accent, onBack = { pop() }, onToast = { toast = it })
                            } else {
                                val task = screen.taskId?.let { id -> tasks.firstOrNull { it.id == id } }
                                EngineScreen(
                                    platformId = info.id, fr = fr, accent = info.accent,
                                    blocked = platformVerdict(info, phone).support == Support.UNSUPPORTED,
                                    autoImportUri = task?.savedUri, autoImportName = task?.fileName,
                                    autoImportKey = screen.taskId ?: "",
                                    onBack = { pop() },
                                    onOpenHarmony = { Launcher.open(c, c.packageName, Catalog.OWN_ENGINE_ACTIVITY) },
                                    onToast = { toast = it },
                                )
                            }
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
                        Button(onClick = { pendingAfterAsk = pendingStorage; pendingStorage = null; askStorage() }) { Text(if (fr) "Autoriser" else "Allow") }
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
                if (fr) "Bienvenue. Tout se passe dans Multi-Android. Autorisez les notifications et le stockage maintenant, ou plus tard au moment où ils servent."
                else "Welcome. Everything happens inside Multi-Android. Allow notifications and storage now, or later when they are needed.",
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
            Button(onClick = onDone, modifier = Modifier.fillMaxWidth()) {
                Text(if (fr) "Commencer" else "Get started")
            }
            if (!canStart) {
                Text(
                    if (fr) "Vous pouvez continuer et autoriser ces accès plus tard, quand un téléchargement les demande."
                    else "You can continue and allow these later, when a download asks for them.",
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
