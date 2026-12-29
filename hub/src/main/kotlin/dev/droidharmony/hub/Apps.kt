package dev.droidharmony.hub

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.Settings
import androidx.core.content.FileProvider
import org.json.JSONArray
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** One downloadable or openable system / app shown in the dashboard. */
data class StoreApp(
    val id: String, val title: String, val owner: String?, val repo: String?,
    val page: String, val descFr: String, val descEn: String,
    val exclude: String? = null, val pkg: String? = null,
)

object Catalog {
    const val HARMONY_PAGE = "https://github.com/cameleonnbss/Multi-Android/releases"

    val engines = listOf(
        StoreApp(
            "harmony", "HarmonyOS (moteur Droidmony)", "cameleonnbss", "Multi-Android", HARMONY_PAGE,
            "Installe le moteur Droidmony de ce dépôt. Ensuite, dans le moteur, crée un conteneur : il télécharge le firmware HarmonyOS (7 Go, 12 Go pour le bureau) depuis les serveurs HUAWEI. 13 Go libres (22 Go bureau).",
            "Installs this fork's Droidmony engine. Then create a container inside the engine: it downloads the HarmonyOS firmware (7 GB, 12 GB for desktop) from HUAWEI's servers. 13 GB free (22 GB desktop).",
            exclude = "hub", pkg = "moe.n4tsu.ash",
        ),
        StoreApp(
            "idroid", "iOS (iDroid)", "tiann", "iDroid", "https://github.com/tiann/iDroid/releases",
            "Installe iDroid. Dans iDroid, choisis le firmware « iOS (global) » : c'est iDroid qui le télécharge depuis les serveurs Apple. Le hub ne fournit aucun firmware Apple. Environ 50 Go libres, téléchargement 11 Go.",
            "Installs iDroid. In iDroid, choose the “iOS (global)” firmware: iDroid downloads it from Apple's servers. The hub provides no Apple firmware. About 50 GB free, 11 GB download.",
            pkg = "dev.idroid.panel",
        ),
    )

    val linux = listOf(
        StoreApp("droidlux", "DroidLux", "Thorrden", "DroidLux", "https://github.com/Thorrden/DroidLux",
            "Bureau Linux complet dans une app, sans root.", "Full Linux desktop in an app, no root."),
        StoreApp("andronix", "Andronix", null, null, "https://andronix.app",
            "Distributions Linux dans Termux, sans root. Site officiel.", "Linux distributions in Termux, no root. Official site."),
        StoreApp("lfa", "Linux-For-Android", "pdev-labs", "Linux-For-Android", "https://github.com/pdev-labs/Linux-For-Android",
            "Termux + proot-distro empaqueté, sans root.", "Termux + proot-distro packaged, no root."),
        StoreApp("droidnative", "DroidNative", "DroidNative", "DroidNativeApp", "https://github.com/DroidNative/DroidNativeApp",
            "Applications Linux Void dans Android, avec Vulkan.", "Void Linux apps on Android, with Vulkan."),
        StoreApp("termux", "Termux + proot-distro", null, null, "https://f-droid.org/packages/com.termux/",
            "Termux depuis F-Droid, puis proot-distro (github.com/termux/proot-distro) : Debian, Ubuntu, Alpine… sans root.", "Termux from F-Droid, then proot-distro (github.com/termux/proot-distro): Debian, Ubuntu, Alpine… without root."),
        StoreApp("userland", "UserLAnd", "CypherpunkArmory", "UserLAnd", "https://github.com/CypherpunkArmory/UserLAnd",
            "Distributions Linux sans root, avec interface simple.", "Linux distributions without root, simple interface."),
    )

    val windows = listOf(
        StoreApp("winlator", "Winlator", "brunodev85", "winlator", "https://github.com/brunodev85/winlator",
            "Wine + Box64, pilote Vortek pour Mali et autres GPU. Beaucoup d'apps x86/x64 et de jeux anciens, pas tous.", "Wine + Box64, Vortek driver for Mali and other GPUs. Many x86/x64 apps and older games, not all."),
        StoreApp("mobox", "Mobox", "olegos2", "mobox", "https://github.com/olegos2/mobox",
            "Wine + Box64 dans Termux. Archivé en 2025 mais encore utilisable. Nécessite des fichiers Windows fournis par l'utilisateur ou le projet.", "Wine + Box64 in Termux. Archived in 2025 but still usable. Needs Windows files from the user or the project."),
    )

    val androidLinks = listOf(
        StoreApp("gsi", "Images GSI AOSP (officiel Google)", null, null, "https://developer.android.com/topic/generic-system-image/releases",
            "Images système Android génériques officielles. S'installent par le bootloader (fastboot), pas dans cette app.", "Official generic Android system images. Installed through the bootloader (fastboot), not inside this app."),
        StoreApp("lineage", "LineageOS (officiel)", null, null, "https://download.lineageos.org",
            "ROMs Android officielles par appareil. Déverrouillage du bootloader et flash requis.", "Official per-device Android ROMs. Bootloader unlock and flashing required."),
        StoreApp("limbo", "Limbo x86 (émulateur QEMU)", "limboemu", "limbo", "https://github.com/limboemu/limbo",
            "Émulateur QEMU sans root : il peut démarrer une image Android x86, mais en logiciel, donc lent.", "No-root QEMU emulator: it can boot an Android x86 image, but in software, so slow."),
    )
}

/** Official GitHub releases only: the hub downloads the APK the project published, never a copy. */
object GitHub {
    data class Asset(val name: String, val url: String, val size: Long)

    fun get(url: String): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.setRequestProperty("User-Agent", "DroidHarmonyEnhancedHub")
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        conn.connectTimeout = 15000; conn.readTimeout = 20000
        try {
            if (conn.responseCode !in 200..299) throw IllegalStateException("HTTP ${conn.responseCode}")
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally { conn.disconnect() }
    }

    fun latestApk(owner: String, repo: String, exclude: String? = null): Asset {
        val arr = JSONArray(get("https://api.github.com/repos/$owner/$repo/releases?per_page=10"))
        val releases = (0 until arr.length()).map { arr.getJSONObject(it) }.filter { !it.optBoolean("draft") }
        val ordered = releases.filter { !it.optBoolean("prerelease") } + releases.filter { it.optBoolean("prerelease") }
        for (r in ordered) {
            val assets = r.optJSONArray("assets") ?: continue
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i); val n = a.optString("name")
                if (n.endsWith(".apk", true) && (exclude == null || !n.contains(exclude, true))) {
                    return Asset(n, a.getString("browser_download_url"), a.optLong("size", -1))
                }
            }
        }
        throw IllegalStateException("no APK in official releases")
    }

    fun download(asset: Asset, dest: File, onProgress: (Float) -> Unit): String {
        dest.parentFile?.mkdirs()
        val conn = URL(asset.url).openConnection() as HttpURLConnection
        conn.setRequestProperty("User-Agent", "DroidHarmonyEnhancedHub")
        conn.instanceFollowRedirects = true
        conn.connectTimeout = 20000; conn.readTimeout = 60000
        try {
            if (conn.responseCode !in 200..299) throw IllegalStateException("HTTP ${conn.responseCode}")
            val total = conn.contentLengthLong.takeIf { it > 0 } ?: asset.size
            val md = MessageDigest.getInstance("SHA-256")
            var done = 0L
            conn.inputStream.use { input -> dest.outputStream().use { out ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buf); if (n < 0) break
                    out.write(buf, 0, n); md.update(buf, 0, n); done += n
                    if (total > 0) onProgress((done.toFloat() / total).coerceIn(0f, 1f))
                }
            } }
            onProgress(1f)
            return md.digest().joinToString("") { "%02x".format(it) }
        } finally { conn.disconnect() }
    }
}

object Installer {
    fun install(c: Context, file: File): Boolean {
        if (!c.packageManager.canRequestPackageInstalls()) { openUnknown(c); return false }
        val uri = FileProvider.getUriForFile(c, c.packageName + ".files", file)
        val i = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        c.startActivity(i); return true
    }
    fun openUnknown(c: Context) {
        try { c.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + c.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Throwable) { c.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
    fun open(c: Context, pkg: String): Boolean {
        val i = c.packageManager.getLaunchIntentForPackage(pkg) ?: return false
        c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return true
    }
    fun openUrl(c: Context, url: String) {
        try { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Throwable) { }
    }
}

object AutoStart {
    /** Maker-specific background / auto-start pages, with a safe fallback to the app's settings page. */
    fun open(c: Context) {
        val list = listOf(
            Intent().setClassName("com.iqoo.secure", "com.iqoo.secure.safeguard.PurviewTabActivity"),
            Intent("miui.intent.action.OP_AUTO_START").addCategory(Intent.CATEGORY_DEFAULT),
            Intent().setClassName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"),
            Intent().setClassName("com.samsung.android.lool", "com.samsung.android.sm.ui.battery.BatteryActivity"),
            Intent().setClassName("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"),
            Intent().setClassName("com.oplus.safecenter", "com.oplus.safecenter.permission.startup.StartupAppListActivity"),
            Intent().setClassName("com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"),
        )
        for (i in list) try { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return } catch (_: Throwable) { }
        try { c.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + c.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Throwable) { }
    }
}
