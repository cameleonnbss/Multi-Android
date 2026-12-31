package com.cameleonnbss.multiandroid.hub

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private sealed interface ImportPhase {
    data object Idle : ImportPhase
    data class Copying(val name: String, val done: Long, val total: Long) : ImportPhase
    data class Verifying(val name: String) : ImportPhase
    data class Failed(val message: String) : ImportPhase
}

private data class IpswVerdict(val label: String, val reason: String?, val canStart: Boolean)

private fun ipswVerdict(info: IosIpswInfo?, blocked: Boolean, target: IosAppleDevice, fr: Boolean): IpswVerdict {
    if (blocked) {
        return IpswVerdict(
            "Incompatible",
            if (fr) "Ce téléphone est Incompatible avec iDroid (puce ou GPU)." else "This phone is Incompatible with iDroid (chip or GPU).",
            false,
        )
    }
    if (info == null) {
        return IpswVerdict(if (fr) "Vérification…" else "Checking…", null, false)
    }
    if (!info.formatOk) {
        return IpswVerdict("Incompatible", info.error ?: if (fr) "Fichier IPSW invalide." else "Invalid IPSW file.", false)
    }
    val model = info.model
    if (model == null) {
        return IpswVerdict(
            "Peut fonctionner",
            if (fr) "Modèle d'appareil non identifié dans l'IPSW. Vérifiez qu'il correspond à l'appareil sélectionné dans iDroid."
            else "Device model not identified in the IPSW. Check that it matches the device selected in iDroid.",
            true,
        )
    }
    if (!info.modelKnown) {
        return IpswVerdict(
            "Incompatible",
            if (fr) "IPSW pour $model : appareil non pris en charge par iDroid."
            else "IPSW for $model: device not supported by iDroid.",
            false,
        )
    }
    if (model.equals(target.model, true)) {
        return IpswVerdict("Compatible", null, true)
    }
    return IpswVerdict(
        "Peut fonctionner",
        if (fr) "IPSW pour ${info.deviceLabel} ($model). Appareil actuel d'iDroid : ${target.name} (${target.model}). Changez d'appareil dans iDroid (Réglages → Appareil) pour l'utiliser."
        else "IPSW for ${info.deviceLabel} ($model). iDroid's current device: ${target.name} (${target.model}). Change device in iDroid (Settings → Device) to use it.",
        true,
    )
}

private fun targetDevice(s: IosStatus?): IosAppleDevice =
    s?.device ?: IosDevices.phone

@Composable
fun IosScreen(
    fr: Boolean,
    accent: Color,
    autoImportUri: String?,
    autoImportName: String?,
    autoImportKey: String,
    onBack: () -> Unit,
    onToast: (String) -> Unit,
) {
    val c = LocalContext.current
    val phone = remember { Phone.of(c) }
    val verdict = remember { Compat.idroid(phone) }
    val blocked = verdict.support == Support.UNSUPPORTED
    val scope = rememberCoroutineScope()

    var files by remember { mutableStateOf(IosStore.firmwares(c)) }
    var infos by remember { mutableStateOf<Map<String, IosIpswInfo>>(emptyMap()) }
    var importPhase by remember { mutableStateOf<ImportPhase>(ImportPhase.Idle) }
    var importJob by remember { mutableStateOf<Job?>(null) }
    var importSeq by remember { mutableStateOf(0) }
    var cleaned by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<IosStatus?>(null) }
    var actionError by remember { mutableStateOf<String?>(null) }
    var stopping by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<File?>(null) }
    var pendingAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    val blockedMessage = if (fr) "Incompatible : téléchargement et lancement bloqués sur ce téléphone."
    else "Incompatible: download and launch are blocked on this phone."

    fun refresh() {
        val list = IosStore.firmwares(c)
        files = list
        scope.launch {
            val found = withContext(Dispatchers.IO) {
                list.associate { it.absolutePath to IosStore.verify(it, fr) }
            }
            infos = found
        }
    }

    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val next = pendingAction
        pendingAction = null
        if (!granted) {
            onToast(
                if (fr) "Notifications désactivées : la progression reste visible dans Multi-Android."
                else "Notifications are off: progress stays visible in Multi-Android."
            )
        }
        next?.invoke()
    }

    fun withNotifications(action: () -> Unit) {
        val needsNotif = Build.VERSION.SDK_INT >= 33 &&
            c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        if (needsNotif) {
            pendingAction = action
            val launched = runCatching { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
            if (launched.isFailure) {
                pendingAction = null
                action()
            }
        } else {
            action()
        }
    }

    fun startImport(uri: Uri, preferredName: String?) {
        if (blocked) {
            actionError = blockedMessage
            onToast(blockedMessage)
            return
        }
        importSeq++
        val seq = importSeq
        importJob?.cancel()
        actionError = null
        val display = preferredName?.takeIf { it.isNotBlank() }
            ?: IosStore.displayName(c, uri)
            ?: "IPSW"
        importPhase = ImportPhase.Copying(display, 0L, IosStore.sourceSize(c, uri) ?: 0L)
        importJob = scope.launch {
            try {
                val out = IosStore.importUri(c, uri, preferredName, fr) { done, total ->
                    if (seq == importSeq) {
                        val name = (importPhase as? ImportPhase.Copying)?.name ?: display
                        importPhase = ImportPhase.Copying(name, done, total)
                    }
                }
                if (seq != importSeq) return@launch
                importPhase = ImportPhase.Verifying(out.name)
                val info = withContext(Dispatchers.IO) { IosStore.verify(out, fr) }
                if (seq != importSeq) return@launch
                if (!info.formatOk) {
                    out.delete()
                    importPhase = ImportPhase.Failed(info.error ?: (if (fr) "Fichier IPSW invalide." else "Invalid IPSW file."))
                } else {
                    importPhase = ImportPhase.Idle
                    refresh()
                    onToast(
                        if (fr) "IPSW importé et vérifié : ${info.deviceLabel}." else "IPSW imported and verified: ${info.deviceLabel}."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                if (seq == importSeq) {
                    importPhase = ImportPhase.Failed(e.message ?: (if (fr) "Import impossible." else "Import failed."))
                }
            } finally {
                if (seq == importSeq) {
                    importJob = null
                    if (importPhase is ImportPhase.Copying || importPhase is ImportPhase.Verifying) importPhase = ImportPhase.Idle
                }
            }
        }
    }

    fun cancelImport() {
        importSeq++
        importJob?.cancel()
        importJob = null
        importPhase = ImportPhase.Idle
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) startImport(uri, null)
    }

    fun launchIos(file: File? = null, info: IosIpswInfo? = null) {
        if (blocked) {
            actionError = blockedMessage
            onToast(blockedMessage)
            return
        }
        val target = targetDevice(status)
        val verdictForFile = if (file != null) ipswVerdict(info, blocked, target, fr) else null
        if (verdictForFile != null && !verdictForFile.canStart) {
            val msg = verdictForFile.reason ?: (if (fr) "Fichier IPSW non lançable." else "IPSW file cannot start.")
            actionError = msg
            onToast(msg)
            return
        }
        actionError = null
        withNotifications {
            val res = runCatching { IdroidLaunch.open(c, file) }
            res.onFailure {
                val msg = (if (fr) "Impossible de démarrer iDroid : " else "Cannot start iDroid: ") +
                    (it.message ?: it.javaClass.simpleName)
                actionError = msg
                onToast(msg)
            }
        }
    }

    fun stopRuntime() {
        if (stopping) return
        stopping = true
        actionError = null
        scope.launch {
            val err = withContext(Dispatchers.IO) { IosRuntime.stop(c) }
            val fresh = withContext(Dispatchers.IO) { IosRuntime.status(c) }
            status = fresh
            if (err != null) {
                stopping = false
                val msg = (if (fr) "Arrêt impossible : " else "Cannot stop: ") + err
                actionError = msg
                onToast(msg)
            } else {
                stopping = fresh.running || fresh.busy
                onToast(if (fr) "Runtime iDroid arrêté." else "iDroid runtime stopped.")
            }
        }
    }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) { IosStore.cleanTmp(c) }
        refresh()
        cleaned = true
    }

    LaunchedEffect(autoImportKey, autoImportUri, cleaned) {
        if (cleaned && !autoImportUri.isNullOrBlank()) {
            val uri = runCatching { Uri.parse(autoImportUri) }.getOrNull()
            if (uri != null) startImport(uri, autoImportName)
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            val fresh = withContext(Dispatchers.IO) { IosRuntime.status(c) }
            status = fresh
            if (stopping && !fresh.running && !fresh.busy) stopping = false
            delay(1000)
        }
    }

    val s = status
    val target = targetDevice(s)
    val stateLabel: String
    val stateColor: Color
    when {
        s == null -> {
            stateLabel = if (fr) "Lecture de l'état…" else "Reading state…"
            stateColor = Color(0xFF9AA8C7)
        }
        s.running -> {
            stateLabel = if (fr) "En cours d'exécution" else "Running"
            stateColor = Color(0xFF4ADE80)
        }
        s.local || s.installing || s.installPhase == "RUNNING" -> {
            stateLabel = if (fr) "Installation en cours" else "Installing"
            stateColor = Color(0xFFFBBF24)
        }
        s.downloading -> {
            stateLabel = if (fr) "Téléchargement en cours" else "Downloading"
            stateColor = Color(0xFFFBBF24)
        }
        s.installFailed || s.downloadFailed -> {
            stateLabel = if (fr) "Échec" else "Failed"
            stateColor = Color(0xFFF87171)
        }
        s.installed -> {
            stateLabel = if (fr) "Installé · arrêté" else "Installed · stopped"
            stateColor = Color(0xFF818CF8)
        }
        else -> {
            stateLabel = if (fr) "Non installé" else "Not installed"
            stateColor = Color(0xFF9AA8C7)
        }
    }

    LazyColumn(
        Modifier.fillMaxSize()
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onBack, contentPadding = PaddingValues(0.dp)) {
                    Text("← " + (if (fr) "Retour" else "Back"), fontSize = 15.sp)
                }
            }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF121A30))) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(color = accent.copy(alpha = 0.18f), shape = RoundedCornerShape(12.dp)) {
                            Text("i", color = accent, fontWeight = FontWeight.Bold, fontSize = 24.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (fr) "Module iOS · iDroid" else "iOS module · iDroid",
                                fontWeight = FontWeight.Bold, fontSize = 19.sp, color = Color(0xFFE8EEF9),
                            )
                            Text("tiann/iDroid v0.14.1 · GPL-3.0", color = Color(0xFF6B7280), fontSize = 11.sp)
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        IosBadge(verdict.label)
                        Text(
                            if (fr) verdict.lineFr else verdict.lineEn,
                            color = when (verdict.support) {
                                Support.WORKS -> Color(0xFF4ADE80)
                                Support.MAY_WORK -> Color(0xFFFBBF24)
                                Support.UNSUPPORTED -> Color(0xFFF87171)
                            },
                            fontSize = 12.sp,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Text(
                        if (fr) verdict.needsFr else verdict.needsEn,
                        color = Color(0xFF9AA8C7), fontSize = 12.sp,
                    )
                }
            }
        }
        if (blocked) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF2A1215))) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            if (fr) "Incompatible avec ce téléphone" else "Incompatible with this phone",
                            fontWeight = FontWeight.SemiBold, color = Color(0xFFF87171),
                        )
                        Text(if (fr) verdict.lineFr else verdict.lineEn, color = Color(0xFFF87171), fontSize = 12.sp)
                        Text(
                            if (fr) "Téléchargement bloqué : Incompatible. Le téléchargement du firmware, l'import et le lancement d'iOS sont désactivés sur ce téléphone (puce ou GPU non pris en charge)."
                            else "Download blocked: Incompatible. Firmware download, import and iOS launch are disabled on this phone (unsupported chip or GPU).",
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
                            if (fr) "Runtime iDroid" else "iDroid runtime",
                            fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFFE8EEF9), modifier = Modifier.weight(1f),
                        )
                        IosBadge(stateLabel, stateColor)
                    }
                    Text(
                        (if (fr) "Appareil cible iDroid : " else "iDroid target device: ") + "${target.name} (${target.model})",
                        color = Color(0xFF9AA8C7), fontSize = 12.sp,
                    )
                    if (s == null) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    } else {
                        val stateText = when {
                            s.running -> if (fr) "iOS est en cours d'exécution. Vous pouvez revenir à Multi-Android : iOS continue en arrière-plan."
                            else "iOS is running. You can come back to Multi-Android: iOS keeps running in the background."
                            s.local || s.installing || s.installPhase == "RUNNING" -> if (fr) "iDroid prépare le système iOS à partir de l'IPSW. Laissez l'application ouverte : l'installation prend plusieurs minutes."
                            else "iDroid is preparing the iOS system from the IPSW. Keep the app open: installation takes several minutes."
                            s.downloading -> if (fr) "iDroid télécharge le firmware officiel depuis les serveurs Apple."
                            else "iDroid is downloading the official firmware from Apple servers."
                            s.installFailed -> if (fr) "La dernière installation a échoué. Consultez le message ci-dessous, puis relancez l'installation ou choisissez un autre IPSW."
                            else "The last installation failed. Read the message below, then try the install again or choose another IPSW."
                            s.downloadFailed -> if (fr) "Le dernier téléchargement a échoué. Vérifiez la connexion, puis réessayez depuis iDroid."
                            else "The last download failed. Check the connection, then try again from iDroid."
                            s.installed -> if (fr) "Le système iOS est installé et arrêté. Touchez Démarrer iOS pour le lancer."
                            else "The iOS system is installed and stopped. Tap Start iOS to launch it."
                            else -> if (fr) "Aucun système iOS installé. Importez un IPSW ci-dessous, ou ouvrez iDroid et laissez son guide télécharger le firmware officiel depuis Apple."
                            else "No iOS system installed. Import an IPSW below, or open iDroid and let its guide download the official firmware from Apple."
                        }
                        Text(stateText, color = Color(0xFF9AA8C7), fontSize = 12.sp)

                        if (s.downloading) {
                            val frac = if (s.downloadTotal > 0) (s.downloadDone.toFloat() / s.downloadTotal.toFloat()).coerceIn(0f, 1f) else null
                            if (frac != null) LinearProgressIndicator(progress = { frac }, modifier = Modifier.fillMaxWidth())
                            else LinearProgressIndicator(Modifier.fillMaxWidth())
                            val pct = if (s.downloadTotal > 0) ((s.downloadDone * 100) / s.downloadTotal).coerceIn(0, 100) else 0
                            Text(
                                (if (fr) "Téléchargement du firmware Apple… " else "Downloading Apple firmware… ") +
                                    "$pct % · ${formatBytes(s.downloadDone)} / ${formatBytes(s.downloadTotal)}",
                                color = Color(0xFF9AA8C7), fontSize = 11.sp,
                            )
                        }
                        if (s.local || s.installing || s.installPhase == "RUNNING") {
                            val frac = if (s.installTotal > 0 && s.installDone > 0) (s.installDone.toFloat() / s.installTotal.toFloat()).coerceIn(0f, 1f) else null
                            if (frac != null) LinearProgressIndicator(progress = { frac }, modifier = Modifier.fillMaxWidth())
                            else LinearProgressIndicator(Modifier.fillMaxWidth())
                            val pct = if (s.installTotal > 0) ((s.installDone * 100) / s.installTotal).coerceIn(0, 100) else 0
                            Text(
                                if (fr) "Installation de l'IPSW dans le système iOS… $pct %"
                                else "Installing the IPSW into the iOS system… $pct %",
                                color = Color(0xFF9AA8C7), fontSize = 11.sp,
                            )
                        }
                        if (s.installFailed && s.installError.isNotBlank()) {
                            Text(s.installError, color = Color(0xFFF87171), fontSize = 12.sp)
                        }
                        if (s.downloadFailed) {
                            val detail = s.downloadError.ifBlank {
                                if (s.downloadNoSpace) (if (fr) "Espace de stockage insuffisant." else "Not enough storage space.")
                                else (if (fr) "Téléchargement interrompu." else "Download interrupted.")
                            }
                            Text(detail, color = Color(0xFFF87171), fontSize = 12.sp)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (s?.running == true) {
                            Button(onClick = { stopRuntime() }, enabled = !stopping) {
                                Text(if (stopping) (if (fr) "Arrêt…" else "Stopping…") else (if (fr) "Arrêter iOS" else "Stop iOS"))
                            }
                            OutlinedButton(onClick = { launchIos() }, enabled = !blocked) {
                                Text(if (fr) "Afficher iOS" else "Show iOS")
                            }
                        } else if (s != null && s.installed) {
                            Button(onClick = { launchIos() }, enabled = !blocked && !s.busy && !stopping) {
                                Text(if (fr) "Démarrer iOS" else "Start iOS")
                            }
                        } else if (s != null && s.busy) {
                            OutlinedButton(onClick = { stopRuntime() }, enabled = !stopping) {
                                Text(if (stopping) (if (fr) "Arrêt…" else "Stopping…") else (if (fr) "Annuler" else "Cancel"))
                            }
                        } else if (s != null) {
                            OutlinedButton(onClick = { launchIos() }, enabled = !blocked) {
                                Text(if (fr) "Ouvrir iDroid" else "Open iDroid")
                            }
                        }
                    }
                }
            }
        }

        val err = actionError
        if (err != null) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF2A1215))) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(err, color = Color(0xFFF87171), fontSize = 12.sp)
                        TextButton(onClick = { actionError = null }, contentPadding = PaddingValues(0.dp)) {
                            Text(if (fr) "Fermer" else "Dismiss")
                        }
                    }
                }
            }
        }

        item {
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF121A30))) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (fr) "Importer un IPSW" else "Import an IPSW",
                        fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFFE8EEF9),
                    )
                    Text(
                        if (fr) "Choisissez un fichier IPSW sur votre téléphone. Il est copié dans le stockage privé de Multi-Android avec sa progression, puis vérifié avant utilisation."
                        else "Choose an IPSW file from your phone. It is copied into Multi-Android's private storage with a progress bar, then verified before use.",
                        color = Color(0xFF9AA8C7), fontSize = 12.sp,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Button(
                            onClick = { picker.launch(arrayOf("*/*")) },
                            enabled = !blocked && importJob == null,
                        ) { Text(if (fr) "Choisir un IPSW" else "Choose an IPSW") }
                        Text(
                            (if (fr) "Espace utilisé : " else "Used space: ") + formatBytes(IosStore.usedBytes(files)),
                            color = Color(0xFF6B7280), fontSize = 11.sp,
                        )
                    }
                    when (val phase = importPhase) {
                        ImportPhase.Idle -> {}
                        is ImportPhase.Copying -> {
                            val frac = if (phase.total > 0) (phase.done.toFloat() / phase.total.toFloat()).coerceIn(0f, 1f) else null
                            if (frac != null) LinearProgressIndicator(progress = { frac }, modifier = Modifier.fillMaxWidth())
                            else LinearProgressIndicator(Modifier.fillMaxWidth())
                            val pct = if (phase.total > 0) ((phase.done * 100) / phase.total).coerceIn(0, 100) else 0
                            Text(
                                (if (fr) "Copie de ${phase.name}… $pct % · ${formatBytes(phase.done)}" else "Copying ${phase.name}… $pct % · ${formatBytes(phase.done)}") +
                                    if (phase.total > 0) " / ${formatBytes(phase.total)}" else "",
                                color = Color(0xFF9AA8C7), fontSize = 11.sp,
                            )
                            TextButton(onClick = { cancelImport() }) { Text(if (fr) "Annuler l'import" else "Cancel import") }
                        }
                        is ImportPhase.Verifying -> {
                            LinearProgressIndicator(Modifier.fillMaxWidth())
                            Text(
                                if (fr) "Vérification de ${phase.name} (archive ZIP, BuildManifest, appareil)…"
                                else "Checking ${phase.name} (ZIP archive, BuildManifest, device)…",
                                color = Color(0xFF9AA8C7), fontSize = 11.sp,
                            )
                            TextButton(onClick = { cancelImport() }) { Text(if (fr) "Annuler l'import" else "Cancel import") }
                        }
                        is ImportPhase.Failed -> {
                            Text(phase.message, color = Color(0xFFF87171), fontSize = 12.sp)
                            TextButton(onClick = { importPhase = ImportPhase.Idle }, contentPadding = PaddingValues(0.dp)) {
                                Text(if (fr) "Fermer" else "Dismiss")
                            }
                        }
                    }
                }
            }
        }

        item {
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF121A30))) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        if (fr) "Quel IPSW choisir ?" else "Which IPSW should I choose?",
                        fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFFE8EEF9),
                    )
                    val targetInfo = target
                    Text(
                        if (fr) "• Prenez l'IPSW d'origine fourni par Apple : un fichier .ipsw (environ 11 Go pour l'iPhone 14, 10,5 Go pour l'iPad mini). Une archive ZIP quelconque ou une mise à jour OTA n'est pas acceptée."
                        else "• Use the original IPSW from Apple: an .ipsw file (about 11 GB for the iPhone 14, 10.5 GB for the iPad mini). A random ZIP archive or an OTA update is not accepted.",
                        color = Color(0xFF9AA8C7), fontSize = 12.sp,
                    )
                    Text(
                        if (fr) "• Appareil cible actuel d'iDroid : ${targetInfo.name} (${targetInfo.model}), ${targetInfo.system} ${targetInfo.version} (${targetInfo.build}). L'IPSW choisi doit être celui de cet appareil."
                        else "• iDroid's current target device: ${targetInfo.name} (${targetInfo.model}), ${targetInfo.system} ${targetInfo.version} (${targetInfo.build}). The chosen IPSW must be for this device.",
                        color = Color(0xFF9AA8C7), fontSize = 12.sp,
                    )
                    Text(
                        if (fr) "• Autres appareils iDroid : iPad mini 6 (iPad14,1), MacBook Air M1 (MacBookAir10,1), Apple Watch Series 9 (Watch7,1), Apple TV 4K (AppleTV14,1), Apple HomeView (HomeAccessory17,1), Apple Vision Pro (RealityDevice14,1). Pour eux, changez d'abord l'appareil dans iDroid (Réglages → Appareil)."
                        else "• Other iDroid devices: iPad mini 6 (iPad14,1), MacBook Air M1 (MacBookAir10,1), Apple Watch Series 9 (Watch7,1), Apple TV 4K (AppleTV14,1), Apple Vision Pro (RealityDevice14,1). For these, change the device first in iDroid (Settings → Device).",
                        color = Color(0xFF9AA8C7), fontSize = 12.sp,
                    )
                    Text(
                        if (fr) "• Sans fichier sur le téléphone : ouvrez iDroid et laissez son guide télécharger l'IPSW officiel depuis Apple. Tout reste dans Multi-Android, aucune application externe n'est nécessaire."
                        else "• No file on the phone: open iDroid and let its guide download the official IPSW from Apple. Everything stays inside Multi-Android; no external app is needed.",
                        color = Color(0xFF9AA8C7), fontSize = 12.sp,
                    )
                    Text(
                        if (fr) "• Après l'import, le fichier est vérifié (archive ZIP valide, BuildManifest.plist, appareil Apple). L'installation demande environ 29 Go libres pour iOS sur iPhone 14, en plus du fichier IPSW conservé ici."
                        else "• After import, the file is checked (valid ZIP archive, BuildManifest.plist, Apple device). Installation needs about 29 GB free for iOS on iPhone 14, in addition to the IPSW kept here.",
                        color = Color(0xFF9AA8C7), fontSize = 12.sp,
                    )
                    Text(
                        if (fr) "• Aucune autorisation de stockage n'est demandée pour importer : le sélecteur Android donne accès au seul fichier choisi. Les notifications sont demandées au lancement pour afficher la progression."
                        else "• No storage permission is requested for import: Android's picker gives access to the chosen file only. Notifications are requested at launch to show progress.",
                        color = Color(0xFF9AA8C7), fontSize = 12.sp,
                    )
                }
            }
        }

        item {
            Text(
                if (fr) "IPSW importés" else "Imported IPSWs",
                fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color(0xFFE8EEF9),
            )
        }
        if (files.isEmpty()) {
            item {
                Text(
                    if (fr) "Aucun IPSW importé pour le moment." else "No IPSW imported yet.",
                    color = Color(0xFF9AA8C7), fontSize = 13.sp,
                )
            }
        } else {
            items(files, key = { it.absolutePath }) { file ->
                val info = infos[file.absolutePath]
                val fileVerdict = ipswVerdict(info, blocked, target, fr)
                val busy = s?.busy == true
                val installed = s?.installed == true
                val running = s?.running == true
                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF121A30))) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                file.name, fontWeight = FontWeight.SemiBold, color = Color(0xFFE8EEF9),
                                fontSize = 13.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.weight(1f),
                            )
                            IosBadge(fileVerdict.label)
                        }
                        Text(
                            formatBytes(file.length()) + (info?.let { " · ${it.deviceLabel}" } ?: ""),
                            color = Color(0xFF9AA8C7), fontSize = 11.sp,
                        )
                        if (info != null && info.formatOk) {
                            val line = listOfNotNull(
                                info.device?.system ?: info.model,
                                info.version,
                                info.build?.let { "($it)" },
                            ).joinToString(" ")
                            if (line.isNotBlank()) {
                                Text(line, color = Color(0xFF9AA8C7), fontSize = 11.sp)
                            }
                        }
                        val reason = fileVerdict.reason
                        if (reason != null) {
                            Text(
                                reason,
                                color = if (fileVerdict.label == "Incompatible") Color(0xFFF87171)
                                else if (fileVerdict.label == "Peut fonctionner") Color(0xFFFBBF24)
                                else Color(0xFF9AA8C7),
                                fontSize = 12.sp,
                            )
                        }
                        if (blocked) {
                            Text(
                                if (fr) "Téléchargement bloqué : Incompatible." else "Download blocked: Incompatible.",
                                color = Color(0xFFF87171), fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                            )
                        }
                        if (installed) {
                            Text(
                                if (fr) "iOS est déjà installé pour cet appareil. Pour réinstaller, supprimez le système dans iDroid (Réglages → Appareil), puis installez l'IPSW."
                                else "iOS is already installed for this device. To reinstall, delete the system in iDroid (Settings → Device), then install the IPSW.",
                                color = Color(0xFF9AA8C7), fontSize = 11.sp,
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Button(
                                onClick = { launchIos(file, info) },
                                enabled = fileVerdict.canStart && !blocked && !busy && !installed && !running && !stopping,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            ) {
                                Text(
                                    if (info == null) (if (fr) "Vérification…" else "Checking…")
                                    else (if (fr) "Installer l'IPSW" else "Install IPSW")
                                )
                            }
                            TextButton(onClick = { pendingDelete = file }) {
                                Text(if (fr) "Supprimer" else "Remove")
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }

    val toDelete = pendingDelete
    if (toDelete != null) {
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(if (fr) "Supprimer cet IPSW ?" else "Remove this IPSW?") },
            text = {
                Text(
                    toDelete.name + " · " + formatBytes(toDelete.length()) + "\n" +
                        (if (fr) "Le fichier sera retiré du stockage privé de Multi-Android. Le système iOS déjà installé n'est pas supprimé."
                        else "The file will be removed from Multi-Android's private storage. An already installed iOS system is not deleted."),
                )
            },
            confirmButton = {
                Button(onClick = {
                    val removed = toDelete.delete()
                    pendingDelete = null
                    if (removed) {
                        infos = infos - toDelete.absolutePath
                        refresh()
                        onToast(if (fr) "IPSW supprimé." else "IPSW removed.")
                    } else {
                        onToast(if (fr) "Suppression impossible." else "Cannot remove the file.")
                    }
                }) { Text(if (fr) "Supprimer" else "Remove") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text(if (fr) "Annuler" else "Cancel") }
            },
        )
    }
}

@Composable
private fun IosBadge(text: String, tone: Color? = null) {
    val color = tone ?: when {
        text == "Compatible" || text == "Installé · arrêté" -> Color(0xFF4ADE80)
        text == "Peut fonctionner" || text == "En cours d'exécution" -> Color(0xFFFBBF24)
        text == "Incompatible" || text == "Échec" -> Color(0xFFF87171)
        text.startsWith("Vérification") || text == "Lecture de l'état…" || text == "Non installé" -> Color(0xFF9AA8C7)
        text.startsWith("Installation") || text.startsWith("Téléchargement") -> Color(0xFFFBBF24)
        text == "Running" || text == "Installed · stopped" -> Color(0xFF4ADE80)
        text == "Installing" || text == "Downloading" -> Color(0xFFFBBF24)
        text == "Failed" || text == "Not installed" || text == "Reading state…" -> Color(0xFF9AA8C7)
        else -> Color(0xFF818CF8)
    }
    Surface(color = color.copy(alpha = 0.16f), shape = RoundedCornerShape(6.dp)) {
        Text(text, color = color, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp))
    }
}
