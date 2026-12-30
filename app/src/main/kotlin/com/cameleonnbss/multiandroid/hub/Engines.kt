package com.cameleonnbss.multiandroid.hub

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cameleonnbss.multiandroid.emulator.formatBytes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** A platform engine module that lives inside Multi-Android. No external app is needed to open it. */
data class EngineModule(
    val platformId: String,
    val glyph: String,
    val nameFr: String,
    val nameEn: String,
    val origin: String,
    val stateFr: String,
    val stateEn: String,
    /** True when the engine core is inside this APK and can start a firmware. */
    val ready: Boolean,
    val fileKinds: List<String> = emptyList(),
) {
    fun name(fr: Boolean): String = if (fr) nameFr else nameEn
    fun state(fr: Boolean): String = if (fr) stateFr else stateEn
}

object Engines {
    val modules = listOf(
        EngineModule(
            "harmony", "H",
            "Moteur HarmonyOS", "HarmonyOS engine",
            "Multi-Android · AGPL-3.0",
            "Le moteur est dans l'APK. Il crée un conteneur, télécharge le firmware HarmonyOS depuis les serveurs HUAWEI et démarre le système dans l'application.",
            "The engine is inside the APK. It creates a container, downloads HarmonyOS firmware from HUAWEI servers and starts the system inside the app.",
            true, listOf(".zip", ".img", ".app"),
        ),
        EngineModule(
            "android", "A",
            "Module Android · AEmulator", "Android module · AEmulator",
            "uxazu/AEmulator · GPL-3.0",
            "Le moteur est dans l'APK : AEmulator (QEMU patché et moteurs invités arm64) est fusionné dans Multi-Android. Importez ou téléchargez un firmware (ZIP recovery, Odin tar.md5, image d'usine, GSI), puis touchez Démarrer : l'émulateur s'ouvre dans la même application, sans APK externe.",
            "The engine is inside the APK: AEmulator (patched QEMU and arm64 guest engines) is merged into Multi-Android. Import or download a firmware (recovery ZIP, Odin tar.md5, factory image, GSI), then tap Start: the emulator opens inside the same app, with no external APK.",
            true, listOf(".zip", ".tar.md5", ".tgz", ".img", ".br"),
        ),
        EngineModule(
            "ios", "i",
            "Module iOS · iDroid", "iOS module · iDroid",
            "tiann/iDroid · GPL-3.0",
            "Le moteur est dans l'APK : iDroid (runtime natif iOS, noyau, GPU et composants invités) est fusionné dans Multi-Android. Importez un firmware IPSW puis touchez Démarrer : iOS s'ouvre dans la même application et le firmware est transmis directement par le FileProvider interne, sans APK externe.",
            "The engine is inside the APK: iDroid (native iOS runtime, kernel, GPU and guest components) is merged into Multi-Android. Import an IPSW firmware then tap Start: iOS opens inside the same app and the firmware is passed directly through the internal FileProvider, with no external APK.",
            true, listOf(".ipsw", ".zip"),
        ),
        EngineModule(
            "linux", "L",
            "Module Linux · proot", "Linux module · proot",
            "proot (Termux, GPL-2.0) · Alpine Linux · terminal intégré",
            "Le moteur est dans l'APK : proot (Termux, GPL-2.0), Talloc, libandroid-shmem et le rootfs Alpine. Installez le rootfs, puis démarrez un vrai shell Linux dans le terminal intégré à l'application.",
            "The engine is inside the APK: proot (Termux, GPL-2.0), Talloc, libandroid-shmem and the Alpine rootfs. Install the rootfs, then start a real Linux shell in the app's built-in terminal.",
            true, listOf(".tar.gz", ".tar.xz", ".tgz", ".zip"),
        ),
        EngineModule(
            "windows", "W",
            "Module Windows · Wine / Box64", "Windows module · Wine / Box64",
            "Wine (LGPL-2.1) · Box64 (MIT)",
            "Module dans l'app : espace pour les applications et jeux Windows, avec contrôle de l'espace libre. Le runtime Wine et Box64 n'est pas encore fusionné dans l'APK. Windows complet reste En développement.",
            "Module in the app: workspace for Windows applications and games, with free-space checks. The Wine and Box64 runtime is not merged into the APK yet. Full Windows stays En développement.",
            false, listOf(".exe", ".msi", ".zip", ".7z"),
        ),
    )

    fun of(platformId: String): EngineModule = modules.firstOrNull { it.platformId == platformId } ?: modules.first()
}

/** Private per-platform storage for firmware files imported into a module. */
object EngineStore {
    fun dir(c: Context, platformId: String): File =
        File(File(c.filesDir, "engines"), platformId).apply { mkdirs() }

    private fun safeName(name: String): String =
        name.substringAfterLast('/').substringAfterLast('\\').replace("..", "_").ifBlank { "firmware" }

    fun firmwares(c: Context, platformId: String): List<File> =
        File(dir(c, platformId), "firmwares").listFiles()
            ?.filter { it.isFile }
            ?.sortedByDescending { it.lastModified() }
            ?: emptyList()

    fun target(c: Context, platformId: String, name: String): File {
        val d = File(dir(c, platformId), "firmwares").apply { mkdirs() }
        return File(d, safeName(name))
    }

    fun displayName(c: Context, uri: Uri): String? = runCatching {
        c.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cur ->
            if (cur.moveToFirst()) cur.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/')

    suspend fun importUri(c: Context, platformId: String, uri: Uri, preferredName: String? = null): File =
        withContext(Dispatchers.IO) {
            val name = preferredName?.takeIf { it.isNotBlank() } ?: displayName(c, uri) ?: ("firmware-" + System.currentTimeMillis())
            val out = target(c, platformId, name)
            val input = c.contentResolver.openInputStream(uri) ?: throw IllegalStateException("cannot open the file")
            input.use { src -> out.outputStream().use { dst -> src.copyTo(dst, 256 * 1024) } }
            out
        }

    /** Imports the saved file of a finished download (content URI, file URI or path). */
    suspend fun importSaved(c: Context, platformId: String, savedUri: String, preferredName: String): File {
        val uri = Uri.parse(savedUri)
        if (uri.scheme == "file" || uri.scheme == null) {
            return withContext(Dispatchers.IO) {
                val src = File(uri.path ?: savedUri)
                val out = target(c, platformId, preferredName.ifBlank { src.name })
                if (src.canonicalPath != out.canonicalPath) {
                    src.inputStream().use { input -> out.outputStream().use { o -> input.copyTo(o, 256 * 1024) } }
                }
                out
            }
        }
        return importUri(c, platformId, uri, preferredName)
    }

    fun isKnownKind(module: EngineModule, fileName: String): Boolean {
        val n = fileName.lowercase()
        return module.fileKinds.any { n.endsWith(it) }
    }
}

@Composable
fun EngineScreen(
    platformId: String,
    fr: Boolean,
    accent: Color,
    blocked: Boolean,
    autoImportUri: String?,
    autoImportName: String?,
    autoImportKey: String,
    onBack: () -> Unit,
    onOpenHarmony: () -> Boolean,
    onToast: (String) -> Unit,
) {
    val c = LocalContext.current
    val module = remember(platformId) { Engines.of(platformId) }
    val scope = rememberCoroutineScope()
    var files by remember(platformId) { mutableStateOf(EngineStore.firmwares(c, platformId)) }
    var busy by remember { mutableStateOf(false) }
    var linuxReady by remember(platformId) { mutableStateOf(LinuxEngine.ready(c)) }
    var extracting by remember { mutableStateOf(false) }
    var extractError by remember { mutableStateOf<String?>(null) }
    var terminal by remember { mutableStateOf(false) }

    fun refresh() {
        files = EngineStore.firmwares(c, platformId)
    }

    fun installRootfs(file: File?) {
        if (extracting) return
        scope.launch {
            extracting = true
            extractError = null
            val res = runCatching {
                if (file == null) LinuxEngine.extractAsset(c) else LinuxEngine.extractArchive(c, file)
            }
            extracting = false
            linuxReady = LinuxEngine.ready(c)
            res.onSuccess {
                onToast(if (fr) "Rootfs Linux installé. Le terminal est prêt." else "Linux rootfs installed. The terminal is ready.")
            }
            res.onFailure {
                extractError = it.message ?: it.javaClass.simpleName
                onToast((if (fr) "Installation impossible : " else "Install failed: ") + extractError)
            }
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                busy = true
                val res = runCatching { EngineStore.importUri(c, platformId, uri) }
                busy = false
                res.onSuccess {
                    refresh()
                    onToast(if (fr) "Fichier importé dans le module." else "File imported into the module.")
                    if (platformId == "linux") installRootfs(res.getOrNull())
                }
                res.onFailure { onToast((if (fr) "Import impossible : " else "Import failed: ") + (it.message ?: "?")) }
            }
        }
    }

    LaunchedEffect(platformId, autoImportKey, autoImportUri) {
        if (!autoImportUri.isNullOrBlank()) {
            busy = true
            val res = runCatching { EngineStore.importSaved(c, platformId, autoImportUri, autoImportName.orEmpty()) }
            busy = false
            res.onSuccess {
                refresh()
                onToast(if (fr) "Firmware importé dans le module." else "Firmware imported into the module.")
                if (platformId == "linux") installRootfs(res.getOrNull())
            }
            res.onFailure { onToast((if (fr) "Import impossible : " else "Import failed: ") + (it.message ?: "?")) }
        }
    }

    if (platformId == "linux" && terminal) {
        LinuxTerminalScreen(fr = fr, onClose = { terminal = false })
        return
    }

    LazyColumn(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).windowInsetsPadding(WindowInsets.navigationBars).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onBack, contentPadding = PaddingValues(0.dp)) {
                    Text("← " + (if (fr) "Retour" else "Back"), fontSize = 15.sp)
                }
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
                        EngineBadge(if (module.ready) "Compatible" else "En développement")
                    }
                    Text(module.state(fr), color = Color(0xFFA9B4C4), fontSize = 12.sp)
                }
            }
        }
        if (blocked) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF2A1215))) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(if (fr) "Incompatible avec ce téléphone" else "Incompatible with this phone", fontWeight = FontWeight.SemiBold, color = Color(0xFFFF6B6B))
                        Text(
                            if (fr) "Le module ne peut pas démarrer sur ce téléphone. Les téléchargements et le lancement sont désactivés."
                            else "The module cannot start on this phone. Downloads and launching are disabled.",
                            color = Color(0xFFA9B4C4), fontSize = 12.sp,
                        )
                    }
                }
            }
        }
        if (platformId == "linux") {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF161B22))) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                if (linuxReady) (if (fr) "Moteur Linux prêt" else "Linux engine ready")
                                else (if (fr) "Rootfs Alpine non installé" else "Alpine rootfs not installed"),
                                fontWeight = FontWeight.SemiBold, color = Color(0xFFE6EDF3), modifier = Modifier.weight(1f),
                            )
                            EngineBadge(if (linuxReady) "Compatible" else "Peut fonctionner")
                        }
                        Text(
                            if (fr) "proot (Termux, GPL-2.0) est dans l'APK. Le rootfs Alpine est extrait dans l'espace privé de Multi-Android ; le terminal est un vrai shell Linux dans l'application."
                            else "proot (Termux, GPL-2.0) is inside the APK. The Alpine rootfs is extracted into Multi-Android's private storage; the terminal is a real Linux shell inside the app.",
                            color = Color(0xFFA9B4C4), fontSize = 12.sp,
                        )
                        if (extracting) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                LinearProgressIndicator(Modifier.weight(1f))
                                Text(if (fr) "Extraction du rootfs…" else "Extracting the rootfs…", color = Color(0xFFA9B4C4), fontSize = 12.sp)
                            }
                        }
                        extractError?.let { Text(it, color = Color(0xFFFF6B6B), fontSize = 12.sp) }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (linuxReady) {
                                Button(onClick = { terminal = true }, enabled = !blocked) {
                                    Text(if (fr) "Démarrer le terminal" else "Start terminal")
                                }
                            } else {
                                Button(onClick = { installRootfs(null) }, enabled = !extracting && !blocked) {
                                    Text(if (fr) "Installer le rootfs Alpine" else "Install Alpine rootfs")
                                }
                            }
                        }
                        Text(
                            if (fr) "Vous pouvez aussi télécharger Alpine ou Debian sur la page Linux, puis toucher Lancer : le rootfs est importé et extrait ici automatiquement."
                            else "You can also download Alpine or Debian on the Linux page and tap Launch: the rootfs is imported and extracted here automatically.",
                            color = Color(0xFF6B7280), fontSize = 11.sp,
                        )
                    }
                }
            }
        }
        if (platformId == "harmony") {
            item {
                Button(onClick = { if (!onOpenHarmony()) onToast(if (fr) "Impossible d'ouvrir le moteur." else "Cannot open the engine.") }, enabled = !blocked) {
                    Text(if (fr) "Lancer le moteur HarmonyOS" else "Launch HarmonyOS engine")
                }
            }
            item {
                Text(
                    if (fr) "Le moteur ouvre sa propre page de conteneurs : création, téléchargement du firmware HarmonyOS depuis HUAWEI et démarrage. Tout reste dans Multi-Android."
                    else "The engine opens its own container page: creation, HarmonyOS firmware download from HUAWEI and start. Everything stays inside Multi-Android.",
                    color = Color(0xFFA9B4C4), fontSize = 12.sp,
                )
            }
        } else {
            if (platformId == "android") {
                item {
                    Button(onClick = { runCatching { AemuLaunch.open(c) }.onFailure { onToast(if (fr) "Impossible d'ouvrir AEmulator." else "Cannot open AEmulator.") } }, enabled = !blocked) {
                        Text(if (fr) "Démarrer AEmulator" else "Start AEmulator")
                    }
                }
                item {
                    Text(
                        if (fr) "AEmulator s'ouvre dans Multi-Android : ajoutez un firmware, puis touchez Démarrer dans sa bibliothèque. Le bouton Démarrer d'un firmware ci-dessous l'ouvre et l'importe directement."
                        else "AEmulator opens inside Multi-Android: add a firmware, then tap Start in its library. The Start button of a firmware below opens the emulator and imports it directly.",
                        color = Color(0xFFA9B4C4), fontSize = 12.sp,
                    )
                }
            }
            if (platformId == "ios") {
                item {
                    Button(onClick = { runCatching { IdroidLaunch.open(c) }.onFailure { onToast(if (fr) "Impossible d'ouvrir iDroid." else "Cannot open iDroid.") } }, enabled = !blocked) {
                        Text(if (fr) "Démarrer iDroid" else "Start iDroid")
                    }
                }
                item {
                    Text(
                        if (fr) "iDroid s'ouvre dans Multi-Android : le guide intégré télécharge le firmware iOS depuis Apple ou installe l'IPSW importé ci-dessous. Le bouton Démarrer d'un firmware l'ouvre et transmet le fichier directement."
                        else "iDroid opens inside Multi-Android: its built-in guide downloads iOS firmware from Apple or installs the IPSW imported below. The Start button of a firmware opens it and passes the file directly.",
                        color = Color(0xFFA9B4C4), fontSize = 12.sp,
                    )
                }
            }
            item {
                Text(if (fr) "Firmwares du module" else "Module firmwares", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color(0xFFE6EDF3))
            }
            item {
                Text(
                    if (fr) "Téléchargez un firmware sur la page plateforme puis touchez Lancer, ou importez un fichier de votre téléphone. Le fichier reste dans l'espace privé de Multi-Android."
                    else "Download a firmware on the platform page and tap Launch, or import a file from your phone. The file stays in Multi-Android's private storage.",
                    color = Color(0xFFA9B4C4), fontSize = 12.sp,
                )
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(onClick = { picker.launch(arrayOf("*/*")) }, enabled = !busy && !blocked) {
                        Text(if (fr) "Importer un fichier" else "Import a file")
                    }
                    Text((if (fr) "Espace utilisé : " else "Used space: ") + formatBytes(files.sumOf { it.length() }), color = Color(0xFF6B7280), fontSize = 11.sp)
                }
            }
            if (busy) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        LinearProgressIndicator(Modifier.weight(1f))
                        Text(if (fr) "Import…" else "Importing…", color = Color(0xFFA9B4C4), fontSize = 12.sp)
                    }
                }
            }
            if (!module.ready) {
                item {
                    Text(
                        if (fr) "Démarrage : en développement. Le cœur du moteur n'est pas inclus dans cette version."
                        else "Starting: in development. The engine core is not included in this version.",
                        color = Color(0xFFFFC857), fontSize = 12.sp,
                    )
                }
            }
            if (files.isEmpty()) {
                item {
                    Text(
                        if (fr) "Aucun firmware importé pour ce module." else "No firmware imported for this module.",
                        color = Color(0xFFA9B4C4), fontSize = 13.sp,
                    )
                }
            } else {
                items(files, key = { it.absolutePath }) { file ->
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF161B22))) {
                        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(file.name, fontWeight = FontWeight.SemiBold, color = Color(0xFFE6EDF3), fontSize = 13.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.weight(1f))
                                EngineBadge(if (EngineStore.isKnownKind(module, file.name)) "Compatible" else "Peut fonctionner")
                            }
                            Text(formatBytes(file.length()), color = Color(0xFFA9B4C4), fontSize = 11.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (platformId == "linux" && (file.name.endsWith(".tar.gz", true) || file.name.endsWith(".tgz", true)) && !extracting) {
                                    TextButton(onClick = { installRootfs(file) }) { Text(if (fr) "Installer ce rootfs" else "Install this rootfs") }
                                }
                                if (platformId == "linux") {
                                    Button(
                                        onClick = { terminal = true },
                                        enabled = linuxReady && !blocked,
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                    ) { Text(if (fr) "Démarrer" else "Start") }
                                } else if (platformId == "android") {
                                    Button(
                                        onClick = { runCatching { AemuLaunch.open(c, file) }.onFailure { onToast(if (fr) "Impossible d'ouvrir AEmulator." else "Cannot open AEmulator.") } },
                                        enabled = module.ready && !blocked,
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                    ) { Text(if (fr) "Démarrer" else "Start") }
                                } else if (platformId == "ios") {
                                    Button(
                                        onClick = { runCatching { IdroidLaunch.open(c, file) }.onFailure { onToast(if (fr) "Impossible d'ouvrir iDroid." else "Cannot open iDroid.") } },
                                        enabled = module.ready && !blocked,
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                    ) { Text(if (fr) "Démarrer" else "Start") }
                                } else {
                                    Button(
                                        onClick = { onToast(if (fr) "Démarrage du module : en développement." else "Module start: in development.") },
                                        enabled = module.ready && !blocked,
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                    ) { Text(if (fr) "Démarrer" else "Start") }
                                }
                                TextButton(onClick = {
                                    if (file.delete()) refresh()
                                }) { Text(if (fr) "Supprimer" else "Remove") }
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun EngineBadge(text: String) {
    val c = when (text) {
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
