package com.cameleonnbss.multiandroid.hub

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cameleonnbss.multiandroid.R
import com.cameleonnbss.multiandroid.Store
import com.cameleonnbss.multiandroid.shared.Notes
import com.cameleonnbss.multiandroid.shared.Release
import com.cameleonnbss.multiandroid.shared.Settings
import kotlinx.coroutines.launch

private fun kindLabel(k: Notes.Kind, fr: Boolean): String = when (k) {
    Notes.Kind.BEFORE -> if (fr) "Avant la mise à jour" else "Before updating"
    Notes.Kind.NEW -> if (fr) "Nouveautés" else "New"
    Notes.Kind.FIXED -> if (fr) "Corrections" else "Fixed"
    Notes.Kind.SYSTEM -> if (fr) "Système du conteneur" else "Container system"
    Notes.Kind.KNOWN -> if (fr) "Problèmes connus" else "Known issues"
}

@Composable
private fun ReleaseNote(n: Notes, fr: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (n.intro.isNotEmpty()) Text(n.intro, color = Brand.Text, fontSize = 13.sp)
        for ((k, lines) in n.parts) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(kindLabel(k, fr), color = if (k == Notes.Kind.BEFORE) Brand.No else Brand.Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                for (l in lines) Row {
                    Text("•", color = Brand.Muted, fontSize = 12.sp, modifier = Modifier.width(14.dp))
                    Text(l, color = Brand.Muted, fontSize = 12.sp)
                }
            }
        }
    }
}

/** The notes of the newer releases, the newest first. */
@Composable
fun ReleaseNotes(releases: List<Release>, fr: Boolean) {
    val lang = if (fr) "fr" else "en"
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        for (r in releases) {
            val n = remember(r.text, lang) { Notes.read(r.text, lang) }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (releases.size > 1) Text(
                    if (fr) "Version ${r.version}" else "Version ${r.version}",
                    color = Brand.AccentSoft, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                )
                if (n.empty) {
                    Text(if (fr) "Voir les notes de version sur GitHub." else "See the release notes on GitHub.", color = Brand.Muted, fontSize = 12.sp)
                } else ReleaseNote(n, fr)
            }
        }
    }
}

@Composable
private fun DownloadLine(fr: Boolean, onCancel: (() -> Unit)?) {
    val d = UpdateCenter.done
    val t = UpdateCenter.total
    val frac = if (t > 0) (d.toFloat() / t.toFloat()).coerceIn(0f, 1f) else 0f
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (t > 0) LinearProgressIndicator(progress = { frac }, modifier = Modifier.fillMaxWidth())
        else LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val pct = if (t > 0) (frac * 100).toInt() else 0
            Text(
                if (t > 0) (if (fr) "Téléchargement… $pct %" else "Downloading… $pct %")
                else (if (fr) "Téléchargement…" else "Downloading…"),
                color = Brand.Muted, fontSize = 12.sp, modifier = Modifier.weight(1f),
            )
            if (onCancel != null) TextButton(onClick = onCancel, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) {
                Text(if (fr) "Annuler" else "Cancel", color = Brand.No)
            }
        }
    }
}

private fun failureText(f: UpdateCenter.Fail?, fr: Boolean): String? = when (f) {
    null -> null
    UpdateCenter.Fail.DOWNLOAD -> if (fr) "Échec du téléchargement. Vérifiez la connexion et réessayez." else "Download failed. Check the connection and try again."
    UpdateCenter.Fail.NOT_NEWER -> if (fr) "Le fichier téléchargé n'est pas une version plus récente de Multi-Android. Rien n'a été installé." else "The downloaded file is not a newer version of Multi-Android. Nothing was installed."
    UpdateCenter.Fail.INSTALL -> if (fr) "L'installateur Android n'a pas pu être ouvert." else "Android's installer could not be opened."
}

/** The "Update" button, progress and cancel for the newest release. */
@Composable
fun UpdateAction(releases: List<Release>, fr: Boolean, onInstall: () -> Unit, compact: Boolean = false) {
    val c = LocalContext.current
    val r = releases.firstOrNull() ?: return
    val pad = if (compact) PaddingValues(horizontal = 12.dp, vertical = 4.dp) else PaddingValues(horizontal = 16.dp, vertical = 8.dp)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when {
            UpdateCenter.downloading != null && UpdateCenter.downloading?.version == r.version -> DownloadLine(fr) { UpdateCenter.cancel() }
            UpdateCenter.hasReady(c, r) -> Button(onClick = onInstall, contentPadding = pad) {
                Icon(painterResource(R.drawable.ic_download), null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(8.dp))
                Text(if (fr) "Installer" else "Install")
            }
            else -> Button(onClick = { UpdateCenter.download(c, r) }, enabled = UpdateCenter.downloading == null, contentPadding = pad) {
                Icon(painterResource(R.drawable.ic_download), null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(8.dp))
                Text(if (fr) "Mettre à jour" else "Update")
            }
        }
        failureText(UpdateCenter.failure, fr)?.let { Text(it, color = Brand.No, fontSize = 12.sp) }
    }
}

/** The update block of the About page: check, release notes, update button and the startup setting. */
@Composable
fun UpdateSection(fr: Boolean, onInstall: () -> Unit) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    var auto by remember { mutableStateOf(Store.app(c).on(Settings.CHECK)) }
    LaunchedEffect(Unit) { UpdateCenter.check(c) }
    Card(colors = CardDefaults.cardColors(containerColor = Brand.Card)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(painterResource(R.drawable.ic_refresh), null, tint = Brand.Accent, modifier = Modifier.size(22.dp))
                Text(if (fr) "Mises à jour" else "Updates", color = Brand.Text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                if (UpdateCenter.newer.isNotEmpty()) Text(
                    if (fr) "Nouvelle version" else "New version",
                    color = Brand.Ok, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                )
            }
            Text(
                if (fr) "Version installée : ${UpdateCenter.versionName(c)}" else "Installed version: ${UpdateCenter.versionName(c)}",
                color = Brand.Muted, fontSize = 12.sp,
            )
            if (UpdateCenter.checking) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LinearProgressIndicator(modifier = Modifier.weight(1f))
                    Text(if (fr) "Recherche…" else "Checking…", color = Brand.Muted, fontSize = 12.sp)
                }
            } else if (UpdateCenter.failed) {
                Text(if (fr) "GitHub est injoignable." else "GitHub could not be reached.", color = Brand.No, fontSize = 12.sp)
                Button(onClick = { scope.launch { UpdateCenter.check(c) } }, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)) {
                    Text(if (fr) "Réessayer" else "Try again")
                }
            } else if (UpdateCenter.newer.isNotEmpty()) {
                Text(
                    if (fr) "Multi-Android ${UpdateCenter.newer.first().version} est disponible" else "Multi-Android ${UpdateCenter.newer.first().version} is available",
                    color = Brand.AccentSoft, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                )
                ReleaseNotes(UpdateCenter.newer, fr)
                UpdateAction(UpdateCenter.newer, fr, onInstall)
            } else if (UpdateCenter.checked) {
                Text(if (fr) "Vous avez la dernière version." else "The newest version is installed.", color = Brand.Muted, fontSize = 12.sp)
                Button(onClick = { scope.launch { UpdateCenter.check(c) } }, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)) {
                    Text(if (fr) "Rechercher une mise à jour" else "Check for updates")
                }
            } else {
                Button(onClick = { scope.launch { UpdateCenter.check(c) } }, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)) {
                    Text(if (fr) "Rechercher une mise à jour" else "Check for updates")
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(if (fr) "Vérifier au démarrage" else "Check at startup", color = Brand.Text, fontSize = 14.sp)
                    Text(
                        if (fr) "Au lancement, Multi-Android demande à GitHub s'il existe une version plus récente. Aucune donnée du téléphone n'est envoyée."
                        else "At launch, Multi-Android asks GitHub if a newer version exists. No data from the phone is sent.",
                        color = Brand.Muted, fontSize = 11.sp,
                    )
                }
                Switch(checked = auto, onCheckedChange = {
                    auto = it
                    Store.app(c, Settings.CHECK, if (it) "1" else "0")
                })
            }
        }
    }
}

/** The startup dialog: what is new and the way to install it in the app. */
@Composable
fun AppUpdateDialog(releases: List<Release>, fr: Boolean, onInstall: () -> Unit, onClose: () -> Unit) {
    val c = LocalContext.current
    val r = releases.firstOrNull() ?: return
    AlertDialog(
        onDismissRequest = onClose,
        icon = { Icon(painterResource(R.drawable.ic_download), null, tint = Brand.Accent, modifier = Modifier.size(40.dp)) },
        title = { Text(if (fr) "Multi-Android ${r.version} est disponible" else "Multi-Android ${r.version} is available", color = Brand.Text) },
        text = {
            Column(
                Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ReleaseNotes(releases, fr)
                if (UpdateCenter.downloading != null && UpdateCenter.downloading?.version == r.version) DownloadLine(fr, null)
                failureText(UpdateCenter.failure, fr)?.let { Text(it, color = Brand.No, fontSize = 12.sp) }
            }
        },
        confirmButton = {
            if (UpdateCenter.downloading != null) {
                TextButton(onClick = { UpdateCenter.cancel() }) { Text(if (fr) "Annuler" else "Cancel", color = Brand.No) }
            } else if (UpdateCenter.hasReady(c, r)) {
                Button(onClick = onInstall) { Text(if (fr) "Installer" else "Install") }
            } else {
                Button(onClick = { UpdateCenter.download(c, r) }) { Text(if (fr) "Mettre à jour" else "Update") }
            }
        },
        dismissButton = {
            TextButton(onClick = {
                UpdateCenter.cancel()
                Store.app(c, Settings.LATER, "${r.version}")
                UpdateCenter.dismissFailure()
                onClose()
            }) { Text(if (fr) "Plus tard" else "Later") }
        },
    )
}
