package com.cameleonnbss.multiandroid.hub

import android.content.Context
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cameleonnbss.multiandroid.emulator.Catalogue
import com.cameleonnbss.multiandroid.emulator.Compat as ECompat
import com.cameleonnbss.multiandroid.emulator.CompatLevel
import com.cameleonnbss.multiandroid.emulator.DownloadTask
import com.cameleonnbss.multiandroid.emulator.FirmwareItem
import com.cameleonnbss.multiandroid.emulator.Source
import com.cameleonnbss.multiandroid.emulator.Sources
import com.cameleonnbss.multiandroid.emulator.TaskStatus
import com.cameleonnbss.multiandroid.emulator.formatBytes
import com.cameleonnbss.multiandroid.emulator.openBrowser
import com.cameleonnbss.multiandroid.emulator.progressPercent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun PlatformScreen(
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
    onToast: (String) -> Unit,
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
                        "harmony" -> verdict.label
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

        if (info.id == "harmony") {
            item {
                HarmonyOfferPanel(fr = fr, phone = phone, onToast = onToast)
            }
        }

        if (info.id == "windows") {
            item {
                val wf = Catalog.windowsFull
                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF121A30))) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(if (fr) "Windows complet" else "Full Windows", fontWeight = FontWeight.SemiBold, color = Color(0xFFE8EEF9), modifier = Modifier.weight(1f))
                            Badge("En développement")
                        }
                        Text(if (fr) wf.descFr else wf.descEn, color = Color(0xFF9AA8C7), fontSize = 12.sp)
                        Text(
                            if (fr) "Les applications et jeux Windows se lancent dans le module Windows ci-dessus (Wine + Box64). Windows complet (noyau, bureau, services) demande un noyau Windows : il est en développement."
                            else "Windows applications and games start in the Windows module above (Wine + Box64). Full Windows (kernel, desktop, services) needs a Windows kernel: it is in development.",
                            color = Color(0xFF9AA8C7), fontSize = 12.sp,
                        )
                        Button(onClick = { }, enabled = false) { Text("En développement") }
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

        if (info.id != "harmony" && (sources.any { it.items.isNotEmpty() } || entries?.isNotEmpty() == true)) {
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
                        blocked = blocked, blockedReasonEn = verdict.lineEn, blockedReasonFr = verdict.lineFr,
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
    blocked: Boolean = false,
    blockedReasonEn: String = "",
    blockedReasonFr: String = "",
    onDownload: (FirmwareItem) -> Unit,
    onLaunch: (FirmwareItem, DownloadTask) -> Unit,
) {
    val item = entry.item
    val rawVerdict = ECompat.firmware(item, entry.source, emuPhone, null)
    val verdict = if (blocked) com.cameleonnbss.multiandroid.emulator.CompatVerdict(CompatLevel.NO, blockedReasonEn, blockedReasonFr) else rawVerdict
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
                        Button(onClick = { onLaunch(item, task) }, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)) {
                            Text(if (fr) "Lancer" else "Launch")
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun Badge(text: String, tone: Color? = null) {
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
