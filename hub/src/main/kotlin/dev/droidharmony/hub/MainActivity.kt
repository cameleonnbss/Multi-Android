package dev.droidharmony.hub

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

private const val WATCH = "settings_enable_monitor_phantom_procs"
private const val ADB = "adb shell \"settings put global $WATCH false; device_config set_sync_disabled_for_tests persistent; device_config put activity_manager max_phantom_processes 2147483647\""

private fun batteryOk(c: Context) = c.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName)

private fun processesOk(c: Context): Boolean {
    val v = try { Settings.Global.getString(c.contentResolver, WATCH) } catch (_: SecurityException) { null }
    val p = try { val cl = Class.forName("android.os.SystemProperties"); cl.getMethod("get", String::class.java).invoke(null, "persist.sys.fflag.override.$WATCH") as? String ?: "" } catch (_: Throwable) { "" }
    val x = v?.ifEmpty { null } ?: p
    return x.isNotEmpty() && !x.toBoolean()
}

private fun allowed(c: Context, p: String) = c.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED
private fun openBattery(c: Context) {
    val ways = listOf(
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + c.packageName)),
        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + c.packageName)),
    )
    for (i in ways) try { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return } catch (_: Throwable) { }
}
private fun openDeveloper(c: Context) {
    val ways = listOf(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS), Intent(Settings.ACTION_SETTINGS))
    for (i in ways) try { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return } catch (_: Throwable) { }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(saved: Bundle?) {
        super.onCreate(saved)
        setContent { MaterialTheme(colorScheme = darkColorScheme()) { HubApp() } }
    }
}

@Composable
private fun HubApp() {
    val c = LocalContext.current
    val fr = remember { Locale.getDefault().language == "fr" }
    fun s(f: String, e: String) = if (fr) f else e
    val scope = rememberCoroutineScope()
    val prefs = remember { c.getSharedPreferences("hub", Context.MODE_PRIVATE) }
    var onboarding by remember { mutableStateOf(!prefs.getBoolean("done", false)) }
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(1200); tick++ } }
    val phone = remember(tick) { Phone.of(c) }
    val checks = remember(tick) {
        Triple(
            batteryOk(c), processesOk(c),
            listOf(Manifest.permission.POST_NOTIFICATIONS, Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO, Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                .filter { it != Manifest.permission.POST_NOTIFICATIONS || android.os.Build.VERSION.SDK_INT >= 33 }
                .associateWith { allowed(c, it) },
        )
    }
    val unknownOk = remember(tick) { c.packageManager.canRequestPackageInstalls() }
    val status = remember { mutableStateMapOf<String, String>() }
    val progress = remember { mutableStateMapOf<String, Float>() }
    val files = remember { mutableStateMapOf<String, File>() }

    fun grab(app: StoreApp) {
        if (progress[app.id] != null) return
        if (app.owner == null || app.repo == null) { Installer.openUrl(c, app.page); return }
        val cached = files[app.id]
        if (cached != null && cached.exists()) {
            if (!Installer.install(c, cached)) status[app.id] = s("Autorisez l'installation d'applications inconnues, puis appuyez encore.", "Allow install of unknown apps, then tap again.")
            return
        }
        scope.launch {
            progress[app.id] = 0f
            status[app.id] = s("Recherche de la dernière version officielle…", "Looking for the latest official release…")
            try {
                val asset = withContext(Dispatchers.IO) { GitHub.latestApk(app.owner, app.repo, app.exclude) }
                status[app.id] = s("Téléchargement de ${asset.name}…", "Downloading ${asset.name}…")
                val dir = c.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: c.filesDir
                val dest = File(dir, asset.name)
                val digest = withContext(Dispatchers.IO) { GitHub.download(asset, dest) { p -> progress[app.id] = p } }
                files[app.id] = dest
                status[app.id] = s("Téléchargé · SHA-256 ${digest.take(16)}…", "Downloaded · SHA-256 ${digest.take(16)}…")
                if (!Installer.install(c, dest)) status[app.id] = s("Téléchargé. Autorisez les applications inconnues, puis appuyez encore.", "Downloaded. Allow unknown apps, then tap again.")
            } catch (e: Exception) {
                status[app.id] = s("Téléchargement direct impossible (${e.message ?: "erreur"}). Ouverture de la page officielle.", "Direct download failed (${e.message ?: "error"}). Opening the official page.")
                Installer.openUrl(c, app.page)
            } finally { progress.remove(app.id) }
        }
    }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }
    val missing = checks.third.filterValues { !it }.keys.toList()

    if (onboarding) {
        val steps = listOf("welcome", "battery", "autostart", "processes", "permissions", "unknown", "check")
        var step by rememberSaveable { mutableIntStateOf(0) }
        val at = steps[step]
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            Text("Droid Harmony Enhanced", fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text(s("Configuration unique · ${step + 1}/${steps.size}", "One-time setup · ${step + 1}/${steps.size}"), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 12.dp)) {
                when (at) {
                    "welcome" -> {
                        Text(s("Un seul assistant pour tous les systèmes", "One setup for all systems"), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(8.dp))
                        Text(s("Ce réglage est fait une fois et sert à HarmonyOS, iOS (iDroid), Linux, Windows et les outils Android. Vous pourrez le refaire depuis le tableau de bord.", "This setup is done once and serves HarmonyOS, iOS (iDroid), Linux, Windows and Android tools. You can run it again from the dashboard."))
                        Spacer(Modifier.height(12.dp))
                        Text("${phone.maker} ${phone.model}\n${phone.socText} · ${phone.gpu}\n${phone.driver}\nAndroid ${phone.release} (API ${phone.sdk}) · ${phone.kernel} · ${phone.pageKb} Ko", fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                    }
                    "battery" -> {
                        Text(s("Optimisation de la batterie", "Battery optimisation"), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        StatusRow(s("Sans limite", "No limit"), checks.first, if (checks.first) s("Android laisse l'app tourner en arrière-plan.", "Android lets the app run in the background.") else s("Android peut arrêter HarmonyOS ou iOS en arrière-plan.", "Android may stop HarmonyOS or iOS in the background."))
                        Button({ openBattery(c) }, Modifier.fillMaxWidth()) { Text(s("Autoriser en arrière-plan", "Allow in background")) }
                    }
                    "autostart" -> {
                        Text(s("Démarrage automatique / arrière-plan", "Auto-start / background"), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        StatusRow(s("À vérifier à la main", "Check by hand"), null, s("Vivo, Xiaomi, OPPO, Samsung et Huawei cachent ce réglage. Autorisez Droid Harmony Enhanced et le moteur choisi à démarrer en arrière-plan.", "Vivo, Xiaomi, OPPO, Samsung and Huawei hide this setting. Allow Droid Harmony Enhanced and the chosen engine to start in the background."))
                        Button({ AutoStart.open(c) }, Modifier.fillMaxWidth()) { Text(s("Ouvrir les réglages du fabricant", "Open the maker's settings")) }
                    }
                    "processes" -> {
                        Text(s("Limite des processus enfants", "Child-process limit"), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        StatusRow(s("Limite levée", "Limit lifted"), checks.second, if (checks.second) s("Android ne coupe plus les processus de HarmonyOS.", "Android no longer stops HarmonyOS processes.") else s("Android arrête les apps qui ont trop de processus (32 par défaut).", "Android stops apps with too many processes (32 by default)."))
                        Button({ openDeveloper(c) }, Modifier.fillMaxWidth()) { Text(s("Ouvrir les options développeur", "Open Developer options")) }
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton({ c.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("adb", ADB)) }, Modifier.fillMaxWidth()) { Text(s("Copier la commande ADB", "Copy the ADB command")) }
                        Spacer(Modifier.height(8.dp))
                        Text(ADB, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                        Spacer(Modifier.height(8.dp))
                        Text(s("Sans PC : Options développeur, cherchez « Limite des processus enfants » (ou « Restreindre les processus enfants ») et désactivez-la. Sur certains Vivo, le réglage n'existe pas : utilisez la commande ADB depuis un PC.", "Without a PC: in Developer options, find “Disable child process restrictions” and turn it off. On some Vivo phones the switch is missing: use the ADB command from a PC."), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    "permissions" -> {
                        Text(s("Autorisations", "Permissions"), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        val names = listOf(
                            Manifest.permission.POST_NOTIFICATIONS to s("Notifications", "Notifications"),
                            Manifest.permission.CAMERA to s("Caméra", "Camera"),
                            Manifest.permission.RECORD_AUDIO to s("Microphone", "Microphone"),
                            Manifest.permission.ACCESS_FINE_LOCATION to s("Localisation précise", "Fine location"),
                            Manifest.permission.ACCESS_COARSE_LOCATION to s("Localisation approximative", "Coarse location"),
                        )
                        for ((p, n) in names) {
                            val ok = checks.third[p] ?: true
                            StatusRow(n, ok, if (ok) s("Autorisée", "Granted") else s("Non autorisée", "Not granted"))
                        }
                        Button({ if (missing.isNotEmpty()) permLauncher.launch(missing.toTypedArray()) }, Modifier.fillMaxWidth(), enabled = missing.isNotEmpty()) { Text(if (missing.isEmpty()) s("Toutes les autorisations sont données", "All permissions granted") else s("Demander les autorisations manquantes", "Request missing permissions")) }
                        Spacer(Modifier.height(8.dp))
                        Text(s("La localisation sert à lire le nom du Wi-Fi ; la caméra et le micro servent aux apps des systèmes. Aucune donnée n'est envoyée par le hub.", "Location is used to read the Wi-Fi name; camera and microphone are for apps inside the systems. The hub sends no data."), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    "unknown" -> {
                        Text(s("Installer des applications inconnues", "Install unknown apps"), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        StatusRow(s("Autorisé pour le hub", "Allowed for the hub"), unknownOk, if (unknownOk) s("Le hub peut ouvrir l'installateur pour les APK officiels qu'il télécharge.", "The hub can open the installer for the official APKs it downloads.") else s("Sans ce réglage, Android refuse l'installation des APK des moteurs et des apps.", "Without this, Android refuses to install engine and app APKs."))
                        Button({ Installer.openUnknown(c) }, Modifier.fillMaxWidth()) { Text(s("Autoriser les applications inconnues", "Allow unknown apps")) }
                    }
                    "check" -> {
                        Text(s("Vérification de l'appareil", "Phone check"), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        StatusRow(s("Processeur graphique", "GPU"), phone.kind != "none", "${phone.gpu}\n${phone.driver}")
                        StatusRow(s("SoC et système", "SoC and system"), phone.kernelGood && phone.sdk >= 31, "${phone.socText}\nAndroid ${phone.release} · ${phone.kernel} · ${phone.pageKb} Ko\nRAM ${"%.1f".format(phone.ramGb)} Go · libre ${"%.1f".format(phone.freeGb)} Go")
                        val h = Compat.harmony(phone); val i = Compat.idroid(phone)
                        StatusRow("HarmonyOS", h.support == Support.WORKS || h.support == Support.MAY_WORK, if (fr) h.detailFr else h.detailEn)
                        StatusRow("iOS (iDroid)", i.support == Support.WORKS || i.support == Support.MAY_WORK, if (fr) i.detailFr else i.detailEn)
                        Spacer(Modifier.height(8.dp))
                        Text(s("Attention : le premier démarrage d'HarmonyOS sur un téléphone MediaTek Mali peut redémarrer le téléphone. Sauvegardez votre travail.", "Warning: the first start of HarmonyOS on a MediaTek Mali phone can restart the phone. Save your work."), color = Color(0xFFFFD479), fontSize = 13.sp)
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (step > 0) OutlinedButton({ step-- }, Modifier.weight(1f)) { Text(s("Précédent", "Back")) }
                if (step < steps.lastIndex) Button({ step++ }, Modifier.weight(1f)) { Text(s("Suivant", "Next")) }
                else Button({ prefs.edit().putBoolean("done", true).apply(); onboarding = false }, Modifier.weight(1f)) { Text(s("Choisir un système", "Choose a system")) }
            }
        }
    } else {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Droid Harmony Enhanced", Modifier.weight(1f), fontSize = 22.sp, fontWeight = FontWeight.Bold)
                TextButton({ onboarding = true }) { Text(s("Assistant", "Setup")) }
            }
            Text("${phone.maker} ${phone.model} · ${phone.socText} · ${phone.gpu} · RAM ${"%.0f".format(phone.ramGb)} Go · libre ${"%.1f".format(phone.freeGb)} Go", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(s("Choisir un système", "Choose a system"), fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 16.dp, bottom = 8.dp))

            for (app in Catalog.engines) {
                val v = if (app.id == "harmony") Compat.harmony(phone) else Compat.idroid(phone)
                val installed = app.pkg?.let { pkg -> try { c.packageManager.getPackageInfo(pkg, 0); true } catch (_: Throwable) { false } } ?: false
                EngineCard(app, v, fr, installed, status[app.id], progress[app.id],
                    onDownload = { grab(app) },
                    onOpen = { app.pkg?.let { if (!Installer.open(c, it)) status[app.id] = s("Impossible d'ouvrir l'application.", "Could not open the app.") } },
                    onPage = { Installer.openUrl(c, app.page) })
            }

            SystemSection(s("Linux", "Linux"), Compat.linux(phone), fr, Catalog.linux, status, progress, { grab(it) }, { Installer.openUrl(c, it) })
            SystemSection(s("Windows (Wine + Box64)", "Windows (Wine + Box64)"), Compat.windows(phone), fr, Catalog.windows, status, progress, { grab(it) }, { Installer.openUrl(c, it) })

            Text(s("Android et firmwares Android", "Android and Android firmware"), fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 16.dp))
            val av = Compat.android(phone)
            Text(if (fr) av.detailFr else av.detailEn, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            for (app in Catalog.androidLinks) {
                AppRow(app, fr, status[app.id], progress[app.id], { grab(app) }, { Installer.openUrl(c, app.page) })
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun StatusRow(title: String, ok: Boolean?, text: String) {
    Card(Modifier.fillMaxWidth().padding(vertical = 4.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(14.dp)) {
            Text(title, fontWeight = FontWeight.Bold)
            Text(text, color = when (ok) { true -> Color(0xFF7BD88F); false -> Color(0xFFFFB4AB); null -> MaterialTheme.colorScheme.onSurfaceVariant }, fontSize = 13.sp)
        }
    }
}

@Composable
private fun Badge(v: Verdict, fr: Boolean) {
    val txt = if (fr) v.labelFr else v.labelEn
    val col = when (v.support) {
        Support.WORKS -> Color(0xFF7BD88F)
        Support.MAY_WORK -> Color(0xFFFFD479)
        Support.UNSUPPORTED -> Color(0xFFFFB4AB)
        Support.INFO -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(color = col.copy(alpha = 0.16f), shape = RoundedCornerShape(8.dp)) {
        Text(txt, color = col, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
    }
}

@Composable
private fun DownloadLine(status: String?, progress: Float?) {
    if (progress != null) {
        val p = progress.coerceIn(0f, 1f)
        LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
    }
    if (!status.isNullOrEmpty()) Text(status, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
}

@Composable
private fun EngineCard(app: StoreApp, v: Verdict, fr: Boolean, installed: Boolean, status: String?, progress: Float?, onDownload: () -> Unit, onOpen: () -> Unit, onPage: () -> Unit) {
    Card(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(app.title, Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Badge(v, fr)
            }
            Spacer(Modifier.height(6.dp))
            Text(if (fr) v.detailFr else v.detailEn, fontSize = 13.sp)
            Text(if (fr) app.descFr else app.descEn, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
            Text(if (fr) v.needsFr else v.needsEn, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
            if (app.id == "harmony") Text(if (fr) "⚠ Le premier démarrage peut redémarrer le téléphone." else "⚠ The first start can restart the phone.", color = Color(0xFFFFD479), fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
            if (app.id == "idroid") Text(if (fr) "Dans iDroid : firmware « iOS (global) ». iDroid télécharge depuis les serveurs Apple ; le hub n'héberge aucun firmware Apple." else "In iDroid: firmware “iOS (global)”. iDroid downloads from Apple's servers; the hub hosts no Apple firmware.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
            if (installed) Text(if (fr) "Installé sur ce téléphone" else "Installed on this phone", color = Color(0xFF7BD88F), fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
            DownloadLine(status, progress)
            Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (installed) OutlinedButton(onOpen) { Text(if (fr) "Ouvrir" else "Open") }
                Button(onDownload, enabled = progress == null) { Text(if (installed) (if (fr) "Télécharger / réinstaller" else "Download / reinstall") else (if (fr) "Télécharger / installer" else "Download / install")) }
            }
            TextButton(onPage) { Text(if (fr) "Page officielle des versions" else "Official releases page") }
        }
    }
}

@Composable
private fun SystemSection(title: String, v: Verdict, fr: Boolean, apps: List<StoreApp>, status: Map<String, String>, progress: Map<String, Float>, grab: (StoreApp) -> Unit, page: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Badge(v, fr)
    }
    Text(if (fr) v.detailFr else v.detailEn, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
    Text(if (fr) v.needsFr else v.needsEn, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp))
    for (app in apps) AppRow(app, fr, status[app.id], progress[app.id], { grab(app) }, { page(app.page) })
}

@Composable
private fun AppRow(app: StoreApp, fr: Boolean, status: String?, progress: Float?, onDownload: () -> Unit, onPage: () -> Unit) {
    Card(Modifier.fillMaxWidth().padding(vertical = 4.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(14.dp)) {
            Text(app.title, fontWeight = FontWeight.Bold)
            Text(if (fr) app.descFr else app.descEn, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp))
            DownloadLine(status, progress)
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onDownload, enabled = progress == null) { Text(if (fr) (if (app.owner != null) "Télécharger / installer" else "Ouvrir la page") else (if (app.owner != null) "Download / install" else "Open page")) }
                TextButton(onPage) { Text(if (fr) "Site officiel" else "Official site") }
            }
        }
    }
}
