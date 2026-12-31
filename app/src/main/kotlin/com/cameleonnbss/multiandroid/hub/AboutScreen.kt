package com.cameleonnbss.multiandroid.hub

import android.content.Context
import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cameleonnbss.multiandroid.R
import com.cameleonnbss.multiandroid.shared.Licences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val REPO_URL = "https://github.com/cameleonnbss/Multi-Android"

private data class EngineCredit(val name: String, val roleEn: String, val roleFr: String, val licence: String)

private val ENGINE_CREDITS = listOf(
    EngineCredit("HarmonyOS engine", "Built-in container and firmware downloader", "Conteneur intégré et téléchargement du firmware", "AGPL-3.0"),
    EngineCredit("AEmulator", "Android emulator (patched QEMU)", "Émulateur Android (QEMU patché)", "GPL-3.0"),
    EngineCredit("iDroid", "iOS runtime", "Runtime iOS", "GPL-3.0"),
    EngineCredit("proot · Alpine", "Linux terminal and distributions", "Terminal Linux et distributions", "GPL-2.0 · MIT"),
    EngineCredit("Wine · Box64", "Windows applications and games", "Applications et jeux Windows", "LGPL-2.1 · MIT"),
)

@Composable
private fun BrandBadge(text: String, color: androidx.compose.ui.graphics.Color = Brand.Accent) {
    Surface(color = color.copy(alpha = 0.16f), shape = RoundedCornerShape(6.dp)) {
        Text(text, color = color, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp))
    }
}

@Composable
private fun BackRow(fr: Boolean, onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = onBack, contentPadding = PaddingValues(0.dp)) {
            Text("← " + (if (fr) "Accueil" else "Home"), color = Brand.Accent, fontSize = 15.sp)
        }
    }
}

/** About page of the app: name, version, description, engines with their licences, GitHub link and permissions. */
@Composable
fun AboutScreen(
    c: Context,
    fr: Boolean,
    onBack: () -> Unit,
    onPermissions: () -> Unit,
    onLicenses: () -> Unit,
    onInstall: () -> Unit,
) {
    val version = remember {
        runCatching { c.packageManager.getPackageInfo(c.packageName, 0).versionName }.getOrNull() ?: "0.6.0"
    }
    LazyColumn(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).windowInsetsPadding(WindowInsets.navigationBars).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { BackRow(fr, onBack) }
        item {
            Text(if (fr) "À propos" else "About", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Brand.Text)
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Brand.Card)) {
                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(color = Brand.Accent.copy(alpha = 0.16f), shape = RoundedCornerShape(14.dp)) {
                            Icon(painterResource(R.drawable.ic_layers), contentDescription = null, tint = Brand.Accent, modifier = Modifier.padding(12.dp).size(28.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            Text("Multi-Android", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Brand.Accent)
                            Text(if (fr) "Version $version" else "Version $version", fontSize = 13.sp, color = Brand.Muted)
                        }
                        BrandBadge("AGPL-3.0", Brand.Fuchsia)
                    }
                    Text(
                        if (fr) "Toutes les plateformes dans une seule application Android : HarmonyOS, iOS (iDroid), Android (AEmulator), Linux (proot) et Windows (Wine + Box64). Tout est intégré dans l'application, sans APK externe."
                        else "Every platform in one single Android app: HarmonyOS, iOS (iDroid), Android (AEmulator), Linux (proot) and Windows (Wine + Box64). Everything is built into the app, with no external APK.",
                        color = Brand.Muted, fontSize = 13.sp,
                    )
                }
            }
        }
        item { UpdateSection(fr = fr, onInstall = onInstall) }
        item {
            Text(if (fr) "Moteurs intégrés" else "Built-in engines", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Brand.Text)
        }
        items(ENGINE_CREDITS, key = { it.name }) { e ->
            Card(colors = CardDefaults.cardColors(containerColor = Brand.Card)) {
                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(e.name, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = Brand.Text)
                        Text(if (fr) e.roleFr else e.roleEn, fontSize = 12.sp, color = Brand.Muted)
                    }
                    BrandBadge(e.licence)
                }
            }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Brand.Card)) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            runCatching {
                                c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(REPO_URL)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(painterResource(R.drawable.ic_open_in_new), contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(8.dp))
                        Text(if (fr) "Dépôt GitHub" else "GitHub repository")
                    }
                    OutlinedButton(onClick = onPermissions, modifier = Modifier.fillMaxWidth()) {
                        Icon(painterResource(R.drawable.ic_lock), contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(8.dp))
                        Text(if (fr) "Revoir les autorisations" else "Review permissions")
                    }
                    OutlinedButton(onClick = onLicenses, modifier = Modifier.fillMaxWidth()) {
                        Icon(painterResource(R.drawable.ic_license), contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(8.dp))
                        Text(if (fr) "Toutes les licences" else "All licenses")
                    }
                }
            }
        }
        item {
            Text("github.com/cameleonnbss/Multi-Android", color = Brand.Muted.copy(alpha = 0.75f), fontSize = 11.sp, fontFamily = FontFamily.Monospace)
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

private fun readAsset(c: Context, name: String): String =
    runCatching { c.assets.open(name).use { it.readBytes().decodeToString() } }.getOrDefault("")

/** Licences of Multi-Android and of every part inside the APK, read from assets/licenses/list.txt. */
@Composable
fun LicensesScreen(c: Context, fr: Boolean, onBack: () -> Unit) {
    val groups = remember {
        runCatching { Licences.read(readAsset(c, "licenses/list.txt")) }.getOrDefault(emptyList())
    }
    var openKey by remember { mutableStateOf<String?>(null) }
    LazyColumn(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).windowInsetsPadding(WindowInsets.navigationBars).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { BackRow(fr, onBack) }
        item {
            Text(if (fr) "Licences" else "Licenses", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Brand.Text)
        }
        item {
            Text(
                if (fr) "Multi-Android est publié sous licence AGPL-3.0. Les composants intégrés gardent leur propre licence."
                else "Multi-Android is released under AGPL-3.0. Built-in components keep their own licence.",
                color = Brand.Muted, fontSize = 13.sp,
            )
        }
        groups.forEachIndexed { gi, group ->
            val title = group.name.removePrefix("@")
            item(key = "g-$gi") {
                Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Brand.AccentSoft, modifier = Modifier.padding(top = 6.dp))
            }
            items(group.list, key = { "p-$gi-" + it.name }) { part ->
                val key = "p-$gi-" + part.name
                val expanded = openKey == key
                val body by produceState<List<String>>(emptyList(), key) {
                    if (expanded) value = withContext(Dispatchers.IO) { Licences.flow(readAsset(c, "licenses/" + part.file)) }
                }
                Card(
                    colors = CardDefaults.cardColors(containerColor = Brand.Card),
                    modifier = Modifier.fillMaxWidth().clickable { openKey = if (expanded) null else key },
                ) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Column(Modifier.weight(1f)) {
                                Text(part.name, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = Brand.Text)
                                val sub = listOf(part.version, part.holder).filter { it.isNotBlank() }.joinToString(" · ")
                                if (sub.isNotBlank()) Text(sub, fontSize = 11.sp, color = Brand.Muted)
                            }
                            BrandBadge(part.licence)
                        }
                        if (expanded) {
                            if (body.isEmpty()) {
                                Text(if (fr) "Chargement…" else "Loading…", fontSize = 12.sp, color = Brand.Muted)
                            } else {
                                body.forEach { para ->
                                    Text(para, fontSize = 12.sp, color = Brand.Muted, fontFamily = FontFamily.Monospace)
                                }
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}
