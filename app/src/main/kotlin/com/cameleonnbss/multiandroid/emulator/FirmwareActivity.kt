package com.cameleonnbss.multiandroid.emulator

import com.cameleonnbss.multiandroid.R

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt

class FirmwareActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            EmulatorTheme {
                AppRoot()
            }
        }
    }
}

sealed interface Screen {
    data object Home : Screen
    data class CategoryScreen(val categoryId: String) : Screen
    data class SourceScreen(val sourceId: String, val initialCodename: String? = null) : Screen
    data object Downloads : Screen
}

@Composable
fun EmulatorTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val scheme = if (dark) {
        darkColorScheme(
            primary = Color(0xFF7FD1E0),
            onPrimary = Color(0xFF00363F),
            primaryContainer = Color(0xFF0F4C5C),
            onPrimaryContainer = Color(0xFFB8EAF3)
        )
    } else {
        lightColorScheme(
            primary = Color(0xFF0F4C5C),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFC4EAF2),
            onPrimaryContainer = Color(0xFF00272F)
        )
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

@Composable
fun AppRoot() {
    val ctx = LocalContext.current
    val lang = remember { if (Locale.getDefault().language.startsWith("fr")) "fr" else "en" }
    var catalogue by remember { mutableStateOf(CatalogueStore.load(ctx)) }
    val stack = remember { mutableStateListOf<Screen>(Screen.Home) }
    val phone = remember { Device.detect() }
    val tasks by DownloadCenter.tasks.collectAsState()
    val scope = rememberCoroutineScope()
    var toastText by remember { mutableStateOf<String?>(null) }

    // notifications (Android 13+): only for the download progress notification
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    fun push(screen: Screen) {
        stack.add(screen)
    }

    fun pop() {
        if (stack.size > 1) stack.removeAt(stack.lastIndex)
    }

    BackHandler(enabled = stack.size > 1) { pop() }

    val activeCount = tasks.count { it.status == TaskStatus.RUNNING || it.status == TaskStatus.QUEUED || it.status == TaskStatus.VERIFYING || it.status == TaskStatus.SAVING }

    val refresh: () -> Unit = {
        scope.launch {
            val res = withContext(Dispatchers.IO) { runCatching { CatalogueStore.refresh(ctx) } }
            val msg = res.fold(
                onSuccess = { cat ->
                    catalogue = cat
                    ctx.getString(R.string.catalogue_refreshed)
                },
                onFailure = { ctx.getString(R.string.catalogue_kept) }
            )
            toastText = msg
        }
    }

    LaunchedEffect(toastText) {
        val m = toastText
        if (m != null) {
            Toast.makeText(ctx, m, Toast.LENGTH_SHORT).show()
            toastText = null
        }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        when (val screen = stack.last()) {
            is Screen.Home -> HomeScreen(
                catalogue = catalogue,
                lang = lang,
                phone = phone,
                activeDownloads = activeCount,
                onOpenCategory = { push(Screen.CategoryScreen(it)) },
                onOpenSource = { id, codename -> push(Screen.SourceScreen(id, codename)) },
                onOpenDownloads = { push(Screen.Downloads) },
                onRefresh = refresh
            )
            is Screen.CategoryScreen -> CategoryScreen(
                category = catalogue.category(screen.categoryId),
                lang = lang,
                phone = phone,
                activeDownloads = activeCount,
                onBack = { pop() },
                onOpenSource = { id -> push(Screen.SourceScreen(id)) },
                onOpenDownloads = { push(Screen.Downloads) }
            )
            is Screen.SourceScreen -> {
                val source = catalogue.source(screen.sourceId)
                if (source == null) {
                    LaunchedEffect(Unit) { pop() }
                } else {
                    SourceScreen(
                        source = source,
                        lang = lang,
                        phone = phone,
                        initialCodename = screen.initialCodename,
                        activeDownloads = activeCount,
                        onBack = { pop() },
                        onOpenDownloads = { push(Screen.Downloads) },
                        onToast = { toastText = it }
                    )
                }
            }
            is Screen.Downloads -> DownloadsScreen(
                lang = lang,
                onBack = { pop() },
                onToast = { toastText = it }
            )
        }
    }
}

// ---------- shared helpers ----------

fun formatBytes(bytes: Long?): String {
    if (bytes == null || bytes < 0) return "—"
    if (bytes < 1024) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024) return String.format(Locale.US, "%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024) return String.format(Locale.US, "%.1f MB", mb)
    return String.format(Locale.US, "%.2f GB", mb / 1024.0)
}

fun progressPercent(downloaded: Long, total: Long): Int {
    if (total <= 0) return 0
    return ((downloaded.toDouble() / total.toDouble()) * 100.0).roundToInt().coerceIn(0, 100)
}

fun openBrowser(ctx: Context, url: String) {
    try {
        val i = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(i)
    } catch (_: Exception) {
        Toast.makeText(ctx, "No browser", Toast.LENGTH_SHORT).show()
    }
}

fun copyText(ctx: Context, text: String, message: String) {
    try {
        val cm = ctx.getSystemService(ClipboardManager::class.java)
        cm.setPrimaryClip(ClipData.newPlainText("emulator", text))
    } catch (_: Exception) {
    }
    Toast.makeText(ctx, message, Toast.LENGTH_SHORT).show()
}

@Composable
fun rememberDownloader(onToast: (String) -> Unit, lang: String): (FirmwareItem, CompatVerdict) -> Unit {
    val ctx = LocalContext.current
    var pending by remember { mutableStateOf<FirmwareItem?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val p = pending
        pending = null
        if (p != null) {
            if (granted) {
                DownloadService.start(ctx, p)
                onToast(ctx.getString(R.string.download_started))
            } else {
                onToast(ctx.getString(R.string.storage_permission_needed))
            }
        }
    }
    return remember(lang) {
        { item: FirmwareItem, verdict: CompatVerdict ->
            // Hard gate: an incompatible file can never start a download.
            if (verdict.level == CompatLevel.NO) {
                onToast(verdict.reason(lang).ifBlank { ctx.getString(R.string.incompatible_blocked) })
            } else if (Build.VERSION.SDK_INT <= 28 &&
                ctx.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
            ) {
                pending = item
                launcher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            } else {
                DownloadService.start(ctx, item)
                onToast(ctx.getString(R.string.download_started))
            }
        }
    }
}

fun isPackageInstalled(ctx: Context, pkg: String): Boolean =
    runCatching { ctx.packageManager.getApplicationInfo(pkg, 0) }.isSuccess

/** Opens an APK with the system package installer (asks the user to allow installs from this app once). */
fun installApk(ctx: Context, uri: String, onToast: (String) -> Unit) {
    try {
        val i = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(Uri.parse(uri), "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        ctx.startActivity(i)
    } catch (_: Exception) {
        onToast(ctx.getString(R.string.install_failed))
    }
}

/** Hands a downloaded firmware file to AEmulator (package app.aemu) through its VIEW intent. */
fun openInAEmulator(ctx: Context, uri: String, fileName: String): Boolean {
    if (!isPackageInstalled(ctx, "app.aemu")) return false
    val n = fileName.lowercase()
    val mime = when {
        n.endsWith(".zip") -> "application/zip"
        n.endsWith(".tgz") || n.endsWith(".tar.gz") -> "application/gzip"
        n.endsWith(".tar.md5") || n.endsWith(".tar") -> "application/x-tar"
        else -> "application/octet-stream"
    }
    return try {
        val i = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(Uri.parse(uri), mime)
            setPackage("app.aemu")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        ctx.startActivity(i)
        true
    } catch (_: Exception) {
        try {
            val launch = ctx.packageManager.getLaunchIntentForPackage("app.aemu")
            if (launch != null) {
                ctx.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                true
            } else false
        } catch (_: Exception) {
            false
        }
    }
}

@Composable
fun Chip(text: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.primaryContainer
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun WarningCard() {
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("⚠ ", fontSize = 16.sp)
                Text(
                    text = stringResource(R.string.warning_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
            Text(
                text = stringResource(R.string.warning_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
        }
    }
}
