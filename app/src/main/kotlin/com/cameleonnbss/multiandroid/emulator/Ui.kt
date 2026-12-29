package com.cameleonnbss.multiandroid.emulator

import com.cameleonnbss.multiandroid.R

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ---------- compatibility widgets ----------

@Composable
fun CompatBadge(verdict: CompatVerdict, lang: String) {
    val bg = when (verdict.level) {
        CompatLevel.OK -> MaterialTheme.colorScheme.primaryContainer
        CompatLevel.MAYBE -> MaterialTheme.colorScheme.secondaryContainer
        CompatLevel.NO -> MaterialTheme.colorScheme.errorContainer
    }
    val fg = when (verdict.level) {
        CompatLevel.OK -> MaterialTheme.colorScheme.onPrimaryContainer
        CompatLevel.MAYBE -> MaterialTheme.colorScheme.onSecondaryContainer
        CompatLevel.NO -> MaterialTheme.colorScheme.onErrorContainer
    }
    val label = when (verdict.level) {
        CompatLevel.OK -> stringResource(R.string.compat_ok)
        CompatLevel.MAYBE -> stringResource(R.string.compat_maybe)
        CompatLevel.NO -> stringResource(R.string.compat_no)
    }
    Surface(shape = RoundedCornerShape(8.dp), color = bg) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = fg,
            maxLines = 1
        )
    }
}

@Composable
fun CompatReason(verdict: CompatVerdict, lang: String) {
    val r = verdict.reason(lang)
    if (verdict.level != CompatLevel.OK && r.isNotBlank()) {
        Text(
            text = r,
            style = MaterialTheme.typography.labelSmall,
            color = if (verdict.level == CompatLevel.NO) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun AEmulatorHelpCard() {
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(
                stringResource(R.string.aemu_help_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onTertiaryContainer
            )
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.aemu_help_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onTertiaryContainer
            )
        }
    }
}

// ---------- home ----------

@Composable
fun HomeScreen(
    catalogue: Catalogue,
    lang: String,
    phone: PhoneInfo,
    activeDownloads: Int,
    onOpenCategory: (String) -> Unit,
    onOpenSource: (String, String?) -> Unit,
    onOpenDownloads: () -> Unit,
    onRefresh: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val pinned = remember(catalogue, phone) { Device.pinned(catalogue, phone) }
    val results = remember(query, catalogue, phone) { searchCatalogue(catalogue, phone, query, lang) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(stringResource(R.string.home_title), fontWeight = FontWeight.Bold)
                        Text(
                            stringResource(R.string.home_subtitle),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
                actions = {
                    TextButton(onClick = onRefresh) { Text(stringResource(R.string.refresh_catalogue)) }
                    TextButton(onClick = onOpenDownloads) {
                        Text(
                            stringResource(R.string.downloads) +
                                if (activeDownloads > 0) " ($activeDownloads)" else ""
                        )
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(modifier = Modifier.padding(padding).fillMaxSize()) {
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text(stringResource(R.string.search_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
            if (query.isBlank()) {
                item { DeviceCard(phone) }
                item { WarningCard() }
                if (pinned.isNotEmpty()) {
                    item { SectionTitle(stringResource(R.string.for_your_device)) }
                    items(pinned, key = { it.second.id }) { pair ->
                        val (category, source) = pair
                        SourceRow(category, source, lang, phone, matched = true) { onOpenSource(source.id, null) }
                    }
                } else {
                    item {
                        Text(
                            stringResource(R.string.for_your_device_none),
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                item { SectionTitle(stringResource(R.string.categories)) }
                items(catalogue.categories, key = { it.id }) { cat ->
                    CategoryCard(cat, lang) { onOpenCategory(cat.id) }
                }
                item { Spacer(Modifier.height(24.dp)) }
            } else {
                if (results.isEmpty()) {
                    item {
                        Text(
                            stringResource(R.string.no_results),
                            modifier = Modifier.padding(16.dp),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
                items(results) { hit ->
                    when (hit) {
                        is SearchResult.SourceHit -> SourceRow(hit.category, hit.source, lang, phone) { onOpenSource(hit.source.id, null) }
                        is SearchResult.DeviceHit -> DeviceHitRow(hit.category, hit.source, hit.device, lang, phone) {
                            onOpenSource(hit.source.id, hit.device.codename)
                        }
                    }
                }
            }
        }
    }
}

sealed interface SearchResult {
    data class SourceHit(val category: Category, val source: Source) : SearchResult
    data class DeviceHit(val category: Category, val source: Source, val device: DeviceEntry) : SearchResult
}

fun searchCatalogue(catalogue: Catalogue, phone: PhoneInfo, query: String, lang: String): List<SearchResult> {
    val q = query.trim().lowercase()
    if (q.isEmpty()) return emptyList()
    val out = ArrayList<SearchResult>()
    for ((category, source) in catalogue.allSources) {
        val hay = buildString {
            append(source.name).append(' ')
            append(source.description.en).append(' ').append(source.description.fr).append(' ')
            append(category.name.en).append(' ').append(category.name.fr).append(' ')
            source.devices.take(400).forEach { append(it.name).append(' ').append(it.codename).append(' ') }
            source.items.forEach { append(it.name.en).append(' ').append(it.name.fr).append(' ') }
        }.lowercase()
        if (hay.contains(q)) out.add(SearchResult.SourceHit(category, source))
        source.devices.filter { it.codename.lowercase().contains(q) || it.name.lowercase().contains(q) }
            .take(25)
            .forEach { out.add(SearchResult.DeviceHit(category, source, it)) }
    }
    // best matches first: exact codename or name prefix
    return out.sortedByDescending { hit ->
        when (hit) {
            is SearchResult.DeviceHit -> if (hit.device.codename.equals(q, true)) 3 else 2
            is SearchResult.SourceHit -> if (hit.source.name.lowercase().contains(q)) 1 else 0
        }
    }.take(80)
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 4.dp),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold
    )
}

@Composable
private fun DeviceCard(phone: PhoneInfo) {
    Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
        Column(Modifier.padding(12.dp)) {
            Text(
                stringResource(R.string.your_device),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(2.dp))
            Text(
                stringResource(R.string.device_line, phone.manufacturer.ifBlank { phone.brand }, phone.model, phone.device.ifBlank { "?" }),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(
                    R.string.device_specs,
                    phone.socLabel,
                    phone.gpuLabel,
                    stringResource(if (phone.arm64) R.string.arm64_yes else R.string.arm64_no),
                    phone.androidRelease.ifBlank { "?" }
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                stringResource(R.string.free_storage, formatBytes(phone.freeBytes)),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun CategoryCard(cat: Category, lang: String, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).clickable(onClick = onClick)
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = when (cat.icon) {
                        "emulator" -> "📱 "
                        "rom" -> "🤖 "
                        "stock" -> "🏭 "
                        "ios" -> "🍎 "
                        "harmony" -> "🟦 "
                        "linux" -> "🐧 "
                        "windows" -> "🪟 "
                        else -> "📦 "
                    },
                    fontSize = 18.sp
                )
                Text(cat.name.get(lang), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(4.dp))
            Text(
                cat.description.get(lang),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
            Chip(stringResource(R.string.sources_count, cat.sources.size))
        }
    }
}

@Composable
private fun SourceRow(category: Category, source: Source, lang: String, phone: PhoneInfo, matched: Boolean = false, onClick: () -> Unit) {
    val verdict = Compat.source(source, phone)
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).clickable(onClick = onClick)
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(source.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        category.name.get(lang),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (matched) Chip(stringResource(R.string.match_hint))
            }
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                CompatBadge(verdict, lang)
            }
            CompatReason(verdict, lang)
            Spacer(Modifier.height(4.dp))
            Text(
                source.description.get(lang),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun DeviceHitRow(category: Category, source: Source, device: DeviceEntry, lang: String, phone: PhoneInfo, onClick: () -> Unit) {
    val isMatch = Device.matches(phone, device.codename, device.name)
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).clickable(onClick = onClick)
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(device.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
                Text(
                    "${source.name} · codename: ${device.codename}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (isMatch) Chip(stringResource(R.string.match_hint))
        }
    }
}

@Composable
fun BackButton(onBack: () -> Unit) {
    TextButton(onClick = onBack) { Text("← " + stringResource(R.string.emu_back)) }
}

// ---------- category ----------

@Composable
fun CategoryScreen(
    category: Category?,
    lang: String,
    phone: PhoneInfo,
    activeDownloads: Int,
    onBack: () -> Unit,
    onOpenSource: (String) -> Unit,
    onOpenDownloads: () -> Unit
) {
    if (category == null) return
    var query by remember { mutableStateOf("") }
    var aemuOnly by remember { mutableStateOf(false) }
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { BackButton(onBack) },
                title = { Text(category.name.get(lang), fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
                actions = {
                    TextButton(onClick = onOpenDownloads) {
                        Text(stringResource(R.string.downloads) + if (activeDownloads > 0) " ($activeDownloads)" else "")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize()) {
            item {
                Text(
                    category.description.get(lang),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text(stringResource(R.string.search_sources)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }
            item {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 2.dp)) {
                    FilterChip(
                        selected = aemuOnly,
                        onClick = { aemuOnly = !aemuOnly },
                        label = { Text(stringResource(R.string.aemu_filter)) }
                    )
                }
            }
            item { WarningCard() }
            val shown = category.sources.filter { s ->
                (query.isBlank() || s.name.lowercase().contains(query.trim().lowercase()) ||
                    s.description.get(lang).lowercase().contains(query.trim().lowercase())) &&
                    (!aemuOnly || Compat.aemuSource(s))
            }
            if (shown.isEmpty()) {
                item { Text(stringResource(R.string.no_results), Modifier.padding(16.dp)) }
            }
            items(shown, key = { it.id }) { source ->
                SourceRow(category, source, lang, phone) { onOpenSource(source.id) }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

// ---------- source ----------

@Composable
fun SourceScreen(
    source: Source,
    lang: String,
    phone: PhoneInfo,
    initialCodename: String?,
    activeDownloads: Int,
    onBack: () -> Unit,
    onOpenDownloads: () -> Unit,
    onToast: (String) -> Unit
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val download = rememberDownloader(onToast, lang)
    var detail by remember { mutableStateOf<FirmwareItem?>(null) }
    var aemuOnly by remember(source.id) { mutableStateOf(false) }

    // device list state (device sources)
    var devices by remember(source.id) { mutableStateOf<List<DeviceEntry>?>(if (source.devices.isNotEmpty()) source.devices else null) }
    var devicesLoading by remember(source.id) { mutableStateOf(false) }
    var devicesError by remember(source.id) { mutableStateOf<String?>(null) }
    var deviceQuery by remember(source.id) { mutableStateOf("") }

    // selected device and its builds
    var selected by remember(source.id) { mutableStateOf<DeviceEntry?>(null) }
    var builds by remember(source.id) { mutableStateOf<List<FirmwareItem>?>(null) }
    var buildsLoading by remember(source.id) { mutableStateOf(false) }
    var buildsError by remember(source.id) { mutableStateOf<String?>(null) }

    // release / static items
    var releaseItems by remember(source.id) { mutableStateOf<List<FirmwareItem>?>(null) }
    var releaseLoading by remember(source.id) { mutableStateOf(false) }
    var releaseError by remember(source.id) { mutableStateOf<String?>(null) }

    val showAemuFilter = Compat.aemuSource(source) || source.isReleaseSource

    fun keep(item: FirmwareItem): Boolean =
        !aemuOnly || Compat.aemuUse(item.fileName).usable

    fun selectDevice(d: DeviceEntry) {
        selected = d
        builds = null
        buildsError = null
        buildsLoading = true
        scope.launch {
            val res = withContext(Dispatchers.IO) { runCatching { Sources.loadBuilds(source, d, lang) } }
            res.onSuccess { builds = it }.onFailure { buildsError = it.message ?: it.javaClass.simpleName }
            buildsLoading = false
        }
    }

    fun loadDeviceList() {
        devicesLoading = true
        devicesError = null
        scope.launch {
            val res = withContext(Dispatchers.IO) { runCatching { Sources.listDevices(source) } }
            res.onSuccess { devices = it }.onFailure { devicesError = it.message ?: it.javaClass.simpleName }
            devicesLoading = false
        }
    }

    fun loadReleases() {
        releaseLoading = true
        releaseError = null
        scope.launch {
            val res = withContext(Dispatchers.IO) { runCatching { Sources.loadReleaseItems(source, lang) } }
            res.onSuccess { releaseItems = it }.onFailure { releaseError = it.message ?: it.javaClass.simpleName }
            releaseLoading = false
        }
    }

    LaunchedEffect(source.id) {
        if (source.isDeviceSource) {
            if (devices == null) loadDeviceList()
        } else if (source.isReleaseSource) {
            loadReleases()
        }
    }

    LaunchedEffect(devices, initialCodename) {
        val list = devices
        if (list != null && initialCodename != null && selected == null) {
            val d = list.firstOrNull { it.codename.equals(initialCodename, true) }
            if (d != null) selectDevice(d)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { BackButton(onBack) },
                title = { Text(source.name, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
                actions = {
                    TextButton(onClick = onOpenDownloads) {
                        Text(stringResource(R.string.downloads) + if (activeDownloads > 0) " ($activeDownloads)" else "")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize()) {
            item { SourceHeader(source, lang, phone) }

            if (source.id == "aemulator") {
                item { AEmulatorHelpCard() }
            }

            if (showAemuFilter && !source.isDeviceSource) {
                item {
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 2.dp)) {
                        FilterChip(
                            selected = aemuOnly,
                            onClick = { aemuOnly = !aemuOnly },
                            label = { Text(stringResource(R.string.aemu_filter)) }
                        )
                    }
                }
            }

            if (source.isDeviceSource) {
                val current = selected
                if (current == null) {
                    item { SectionTitle(stringResource(R.string.categories) + " · " + source.name) }
                    item {
                        OutlinedTextField(
                            value = deviceQuery,
                            onValueChange = { deviceQuery = it },
                            label = { Text(stringResource(R.string.search_devices)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
                        )
                    }
                    when {
                        devicesLoading -> item { LoadingRow(stringResource(R.string.loading_devices)) }
                        devicesError != null -> item { ErrorRow(devicesError!!) { loadDeviceList() } }
                        devices != null -> {
                            val q = deviceQuery.trim().lowercase()
                            val filtered = devices!!.filter {
                                q.isEmpty() || it.codename.lowercase().contains(q) || it.name.lowercase().contains(q)
                            }
                            val matched = filtered.filter { Device.matches(phone, it.codename, it.name) }
                            val others = filtered.filterNot { Device.matches(phone, it.codename, it.name) }
                            if (matched.isNotEmpty()) {
                                item { SectionTitle(stringResource(R.string.for_your_device)) }
                                items(matched, key = { "m-" + it.codename }) { d ->
                                    DeviceRow(d, matched = true) { selectDevice(d) }
                                }
                                item { SectionTitle(stringResource(R.string.categories) + " · " + devices!!.size) }
                            }
                            if (others.isEmpty() && matched.isEmpty()) {
                                item { Text(stringResource(R.string.no_results), Modifier.padding(16.dp)) }
                            }
                            items(others, key = { "o-" + it.codename }) { d ->
                                DeviceRow(d, matched = false) { selectDevice(d) }
                            }
                        }
                    }
                } else {
                    item {
                        Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                            Column(Modifier.padding(12.dp)) {
                                Text(current.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "codename: ${current.codename}" + if (current.extra.isNotBlank() && source.kind != "evox" && source.kind != "crdroid") " · ${current.extra}" else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(6.dp))
                                TextButton(onClick = { selected = null; builds = null; buildsError = null }) {
                                    Text("← " + stringResource(R.string.search_devices))
                                }
                            }
                        }
                    }
                    item {
                        Row(Modifier.padding(horizontal = 16.dp, vertical = 2.dp)) {
                            FilterChip(
                                selected = aemuOnly,
                                onClick = { aemuOnly = !aemuOnly },
                                label = { Text(stringResource(R.string.aemu_filter)) }
                            )
                        }
                    }
                    when {
                        buildsLoading -> item { LoadingRow(stringResource(R.string.loading_builds)) }
                        buildsError != null -> item { ErrorRow(buildsError!!) { selectDevice(current) } }
                        builds != null -> {
                            val shown = builds!!.filter { keep(it) }
                            if (shown.isEmpty()) {
                                item {
                                    Column(Modifier.padding(16.dp)) {
                                        Text(
                                            if (builds!!.isEmpty()) stringResource(R.string.no_builds) else stringResource(R.string.no_compatible_items),
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                        if (builds!!.isEmpty()) {
                                            Spacer(Modifier.height(8.dp))
                                            OutlinedButton(onClick = { openBrowser(ctx, source.homepage) }) { Text(stringResource(R.string.open_in_browser)) }
                                        }
                                    }
                                }
                            } else {
                                items(shown, key = { it.id }) { item ->
                                    val v = Compat.firmware(item, source, phone, current)
                                    FirmwareCard(item, lang, v, onDownload = { download(item, v) }, onDetails = { detail = item })
                                }
                            }
                        }
                    }
                }
            } else {
                // release sources (GitHub / F-Droid) and static / portal sources
                if (source.isReleaseSource) {
                    when {
                        releaseLoading -> item { LoadingRow(stringResource(R.string.loading)) }
                        releaseError != null -> item { ErrorRow(releaseError!!) { loadReleases() } }
                        releaseItems != null -> {
                            val shown = releaseItems!!.filter { keep(it) }
                            if (shown.isEmpty()) {
                                item {
                                    Column(Modifier.padding(16.dp)) {
                                        Text(
                                            if (releaseItems!!.isEmpty()) stringResource(R.string.no_releases) else stringResource(R.string.no_compatible_items),
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                        if (releaseItems!!.isEmpty()) {
                                            Spacer(Modifier.height(8.dp))
                                            OutlinedButton(onClick = { openBrowser(ctx, source.homepage) }) { Text(stringResource(R.string.open_in_browser)) }
                                        }
                                    }
                                }
                            } else {
                                items(shown, key = { it.id }) { item ->
                                    val v = Compat.firmware(item, source, phone, null)
                                    FirmwareCard(item, lang, v, onDownload = { download(item, v) }, onDetails = { detail = item })
                                }
                            }
                        }
                    }
                } else {
                    item { SectionTitle(stringResource(R.string.source_links)) }
                    items(source.items.filter { it.portal || it.fileName == null }) { p ->
                        PortalCard(p, lang) { openBrowser(ctx, p.url) }
                    }
                    item { WarningCard() }
                    val direct = source.items.filter { !it.portal && it.fileName != null }
                    if (direct.isNotEmpty()) {
                        item { SectionTitle(stringResource(R.string.release_assets)) }
                        items(direct) { p ->
                            val fw = FirmwareItem(
                                id = Sources.stableId(p.url),
                                title = p.name.get(lang),
                                sourceId = source.id,
                                sourceName = source.name,
                                fileName = p.fileName ?: p.url.substringAfterLast('/'),
                                url = p.url,
                                size = p.size,
                                version = p.version,
                                android = p.android,
                                date = p.date,
                                sha256 = p.sha256,
                                notes = p.notes?.get(lang),
                                portalOnly = false,
                                pageUrl = source.homepage
                            )
                            if (!keep(fw)) return@items
                            val v = Compat.firmware(fw, source, phone, null)
                            FirmwareCard(fw, lang, v, onDownload = { download(fw, v) }, onDetails = { detail = fw })
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    detail?.let { item ->
        val v = Compat.firmware(item, source, phone, selected)
        FirmwareDetailDialog(
            item = item,
            lang = lang,
            verdict = v,
            onDismiss = { detail = null },
            onDownload = {
                detail = null
                download(item, v)
            },
            onToast = onToast
        )
    }
}

@Composable
private fun SourceHeader(source: Source, lang: String, phone: PhoneInfo) {
    val ctx = LocalContext.current
    val verdict = Compat.source(source, phone)
    Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
        Text(source.description.get(lang), style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(6.dp))
        CompatBadge(verdict, lang)
        CompatReason(verdict, lang)
        source.verified?.let { v ->
            Spacer(Modifier.height(4.dp))
            val isDate = v.firstOrNull()?.isDigit() == true
            Chip(
                if (isDate) stringResource(R.string.verified_on, v) else stringResource(R.string.not_verified, v)
            )
        }
        source.requirements?.let { r ->
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.emu_requirements), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            Text(r.get(lang), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        source.note?.let { n ->
            Spacer(Modifier.height(8.dp))
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                Text(
                    n.get(lang),
                    modifier = Modifier.padding(10.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { openBrowser(ctx, source.homepage) }) { Text(stringResource(R.string.source_homepage)) }
            val pkg = source.packageName
            if (pkg != null) {
                val launch = remember(pkg) { runCatching { ctx.packageManager.getLaunchIntentForPackage(pkg) }.getOrNull() }
                if (launch != null) {
                    Button(onClick = { ctx.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }) {
                        Text(stringResource(R.string.open_app, source.name))
                    }
                }
            }
        }
        if (source.packageName != null) {
            val pkg = source.packageName
            val installed = remember(pkg) { isPackageInstalled(ctx, pkg) }
            if (!installed) {
                Text(
                    stringResource(R.string.app_not_installed, source.name),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun DeviceRow(device: DeviceEntry, matched: Boolean, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 3.dp).clickable(onClick = onClick)
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(device.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                Text(
                    "codename: ${device.codename}" + if (device.extra.isNotBlank()) " · ${device.extra.lineSequence().first()}" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (matched) Chip(stringResource(R.string.match_hint))
        }
    }
}

@Composable
private fun LoadingRow(text: String) {
    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(Modifier.width(20.dp).height(20.dp), strokeWidth = 2.dp)
        Spacer(Modifier.width(12.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun ErrorRow(message: String, onRetry: () -> Unit) {
    Column(Modifier.padding(16.dp)) {
        Text(stringResource(R.string.error_prefix, message), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = onRetry) { Text(stringResource(R.string.retry)) }
    }
}

@Composable
private fun PortalCard(item: PortalItem, lang: String, onOpen: () -> Unit) {
    Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        Column(Modifier.padding(14.dp)) {
            Text(item.name.get(lang), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            item.instructions?.let {
                Spacer(Modifier.height(4.dp))
                Text(stringResource(R.string.steps), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                Text(it.get(lang), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            item.note?.let {
                Spacer(Modifier.height(4.dp))
                Text(it.get(lang), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(6.dp))
            Text(item.url, style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.primary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(8.dp))
            if (item.wip) {
                // No download, no fake link: this row only says the work is in development.
                Button(onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.wip_status))
                }
            } else {
                Button(onClick = onOpen, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.open_in_browser)) }
            }
        }
    }
}

@Composable
fun FirmwareCard(item: FirmwareItem, lang: String, verdict: CompatVerdict, onDownload: () -> Unit, onDetails: () -> Unit) {
    val blocked = verdict.level == CompatLevel.NO
    Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        Column(Modifier.padding(14.dp)) {
            Text(item.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            if (item.fileName != null && !item.title.contains(item.fileName)) {
                Spacer(Modifier.height(2.dp))
                Text(item.fileName, style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                item.size?.let { Chip(formatBytes(it)) }
                item.version?.let { Chip("v" + it.removePrefix("v")) }
                item.android?.let { Chip(it) }
                item.date?.let { Chip(it) }
            }
            Spacer(Modifier.height(6.dp))
            CompatBadge(verdict, lang)
            CompatReason(verdict, lang)
            Spacer(Modifier.height(3.dp))
            Text(
                Compat.aemuLine(item, lang),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
            if (!item.sha256.isNullOrBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    "SHA-256: " + item.sha256.take(16) + "…",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!item.portalOnly) {
                    Button(onClick = onDownload, enabled = !blocked) { Text(stringResource(R.string.emu_download)) }
                }
                OutlinedButton(onClick = onDetails) { Text(stringResource(R.string.details)) }
            }
            if (blocked && !item.portalOnly) {
                Text(
                    stringResource(R.string.incompatible_blocked),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
fun FirmwareDetailDialog(
    item: FirmwareItem,
    lang: String,
    verdict: CompatVerdict,
    onDismiss: () -> Unit,
    onDownload: () -> Unit,
    onToast: (String) -> Unit
) {
    val ctx = LocalContext.current
    val blocked = verdict.level == CompatLevel.NO
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.firmware_details)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(item.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                DetailRow(stringResource(R.string.field_file), item.fileName ?: stringResource(R.string.unknown))
                DetailRow(stringResource(R.string.field_size), if (item.size != null) formatBytes(item.size) else stringResource(R.string.unknown))
                DetailRow(stringResource(R.string.field_version), item.version ?: "—")
                DetailRow(stringResource(R.string.field_android), item.android ?: "—")
                DetailRow(stringResource(R.string.field_date), item.date ?: "—")
                DetailRow(stringResource(R.string.field_source), item.sourceName)
                DetailRow(
                    stringResource(R.string.field_sha256),
                    item.sha256 ?: stringResource(R.string.sha_none),
                    monospace = item.sha256 != null
                )
                item.notes?.let { DetailRow("Note", it) }
                Spacer(Modifier.height(4.dp))
                CompatBadge(verdict, lang)
                CompatReason(verdict, lang)
                Text(
                    Compat.aemuLine(item, lang),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    item.url,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    stringResource(R.string.warning_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        },
        confirmButton = {
            if (!item.portalOnly) {
                Button(onClick = onDownload, enabled = !blocked) { Text(stringResource(R.string.emu_download)) }
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = {
                    copyText(ctx, item.url, ctx.getString(R.string.link_copied))
                }) { Text(stringResource(R.string.copy_link)) }
                TextButton(onClick = { openBrowser(ctx, item.url.ifBlank { item.pageUrl ?: "" }) }) {
                    Text(stringResource(R.string.open_in_browser))
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.emu_close)) }
            }
        }
    )
}

@Composable
private fun DetailRow(label: String, value: String, monospace: Boolean = false) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            fontFamily = if (monospace) FontFamily.Monospace else FontFamily.Default
        )
    }
}

// ---------- downloads ----------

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

@Composable
fun DownloadsScreen(lang: String, onBack: () -> Unit, onToast: (String) -> Unit) {
    val ctx = LocalContext.current
    val tasks by DownloadCenter.tasks.collectAsState()
    val prefs = remember { ctx.getSharedPreferences("settings", android.content.Context.MODE_PRIVATE) }
    var treeUri by remember { mutableStateOf(prefs.getString(DownloadService.KEY_TREE_URI, null)) }
    var treeName by remember { mutableStateOf(prefs.getString(DownloadService.KEY_TREE_NAME, null)) }

    val treeLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            try {
                ctx.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            } catch (_: Exception) {
            }
            val name = Uri.decode(uri.lastPathSegment ?: uri.toString())
            prefs.edit().putString(DownloadService.KEY_TREE_URI, uri.toString())
                .putString(DownloadService.KEY_TREE_NAME, name).apply()
            treeUri = uri.toString()
            treeName = name
            onToast(ctx.getString(R.string.folder_set))
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { BackButton(onBack) },
                title = { Text(stringResource(R.string.downloads_title), fontWeight = FontWeight.Bold) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        }
    ) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize()) {
            item {
                Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Column(Modifier.padding(14.dp)) {
                        Text(stringResource(R.string.destination), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            if (treeUri != null) stringResource(R.string.dest_chosen, treeName ?: treeUri!!)
                            else stringResource(R.string.dest_downloads),
                            style = MaterialTheme.typography.bodySmall
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            stringResource(R.string.emu_free_space, formatBytes(ctx.filesDir.usableSpace)),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { treeLauncher.launch(null) }) { Text(stringResource(R.string.choose_folder)) }
                            if (treeUri != null) {
                                TextButton(onClick = {
                                    prefs.edit().remove(DownloadService.KEY_TREE_URI).remove(DownloadService.KEY_TREE_NAME).apply()
                                    treeUri = null
                                    treeName = null
                                }) { Text(stringResource(R.string.reset_folder)) }
                            }
                        }
                    }
                }
            }
            item { AEmulatorHelpCard() }
            if (tasks.isEmpty()) {
                item {
                    Text(
                        stringResource(R.string.no_downloads),
                        modifier = Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            items(tasks, key = { it.id }) { task ->
                TaskCard(
                    task = task,
                    onPause = { DownloadService.send(ctx, DownloadService.ACTION_PAUSE, task.id) },
                    onResume = { DownloadService.send(ctx, DownloadService.ACTION_RESUME, task.id) },
                    onCancel = { DownloadService.send(ctx, DownloadService.ACTION_CANCEL, task.id) },
                    onRemove = { DownloadCenter.remove(task.id) },
                    onToast = onToast
                )
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun TaskCard(
    task: DownloadTask,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
    onRemove: () -> Unit,
    onToast: (String) -> Unit
) {
    val ctx = LocalContext.current
    val isApk = task.fileName.lowercase().endsWith(".apk")
    val aemuUsable = Compat.aemuUse(task.fileName).usable
    val aemuInstalled = remember(task.fileName) { isPackageInstalled(ctx, "app.aemu") }

    fun openFile() {
        val uri = task.savedUri ?: return
        try {
            val i = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(Uri.parse(uri), mimeFor(task.fileName))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            ctx.startActivity(i)
        } catch (_: Exception) {
            onToast(ctx.getString(R.string.open_failed) + ": " + (task.savedLabel ?: uri))
        }
    }

    Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        Column(Modifier.padding(14.dp)) {
            Text(task.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                task.fileName,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(8.dp))
            val active = task.status == TaskStatus.RUNNING || task.status == TaskStatus.VERIFYING || task.status == TaskStatus.SAVING
            if (active || task.status == TaskStatus.PAUSED) {
                val fraction = if (task.totalBytes > 0) (task.downloadedBytes.toFloat() / task.totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
                if (task.totalBytes > 0) {
                    LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "${formatBytes(task.downloadedBytes)} / ${formatBytes(task.totalBytes)} · " +
                        (if (task.totalBytes > 0) "${progressPercent(task.downloadedBytes, task.totalBytes)}%" else ""),
                    style = MaterialTheme.typography.labelSmall
                )
            }
            Spacer(Modifier.height(4.dp))
            val statusText = when (task.status) {
                TaskStatus.QUEUED -> stringResource(R.string.status_queued)
                TaskStatus.RUNNING -> stringResource(R.string.status_running)
                TaskStatus.PAUSED -> stringResource(R.string.status_paused)
                TaskStatus.VERIFYING -> stringResource(R.string.status_verifying)
                TaskStatus.SAVING -> stringResource(R.string.status_saving)
                TaskStatus.DONE -> stringResource(R.string.status_done) + (task.savedLabel?.let { " · $it" } ?: "")
                TaskStatus.FAILED -> stringResource(R.string.status_failed) + (task.error?.let { " · $it" } ?: "")
                TaskStatus.CANCELED -> stringResource(R.string.status_canceled)
            }
            Text(
                statusText,
                style = MaterialTheme.typography.bodySmall,
                color = if (task.status == TaskStatus.FAILED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
            )
            if (task.verified) {
                Spacer(Modifier.height(2.dp))
                Chip(stringResource(R.string.sha_ok))
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                when (task.status) {
                    TaskStatus.QUEUED, TaskStatus.RUNNING -> {
                        TextButton(onClick = onPause) { Text(stringResource(R.string.emu_pause)) }
                        TextButton(onClick = onCancel) { Text(stringResource(R.string.emu_cancel)) }
                    }
                    TaskStatus.PAUSED -> {
                        TextButton(onClick = onResume) { Text(stringResource(R.string.resume)) }
                        TextButton(onClick = onCancel) { Text(stringResource(R.string.emu_cancel)) }
                    }
                    TaskStatus.VERIFYING, TaskStatus.SAVING -> {
                        TextButton(onClick = onCancel) { Text(stringResource(R.string.emu_cancel)) }
                    }
                    TaskStatus.DONE -> {
                        if (task.savedUri != null) {
                            if (isApk) {
                                Button(onClick = { installApk(ctx, task.savedUri, onToast) }) {
                                    Text(stringResource(R.string.install))
                                }
                            } else {
                                if (aemuInstalled && aemuUsable) {
                                    Button(onClick = {
                                        val uri = task.savedUri
                                        if (!openInAEmulator(ctx, uri, task.fileName)) openFile()
                                    }) {
                                        Text(stringResource(R.string.open_in_aemu))
                                    }
                                }
                                OutlinedButton(onClick = { openFile() }) { Text(stringResource(R.string.open_file)) }
                            }
                        }
                        TextButton(onClick = onRemove) { Text(stringResource(R.string.remove)) }
                    }
                    TaskStatus.FAILED -> {
                        TextButton(onClick = onResume) { Text(stringResource(R.string.retry)) }
                        TextButton(onClick = onCancel) { Text(stringResource(R.string.remove)) }
                    }
                    TaskStatus.CANCELED -> {
                        TextButton(onClick = onRemove) { Text(stringResource(R.string.remove)) }
                    }
                }
            }
        }
    }
}
