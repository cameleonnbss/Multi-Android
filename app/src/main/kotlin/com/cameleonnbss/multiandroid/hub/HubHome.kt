package com.cameleonnbss.multiandroid.hub

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cameleonnbss.multiandroid.R
import com.cameleonnbss.multiandroid.emulator.Catalogue

@Composable
internal fun HomeScreen(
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

internal fun platformVerdict(p: PlatformInfo, phone: Phone): Verdict = when (p.id) {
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
