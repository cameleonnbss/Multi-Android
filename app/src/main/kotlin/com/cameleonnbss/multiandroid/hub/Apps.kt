package com.cameleonnbss.multiandroid.hub

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import org.json.JSONArray
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

enum class Mode { DOWNLOAD, LINK, DEVELOPMENT, BUILTIN }

/** One system, app or link shown in the dashboard. */
data class StoreApp(
    val id: String, val title: String, val owner: String?, val repo: String?,
    val page: String, val descFr: String, val descEn: String,
    val mode: Mode = Mode.DOWNLOAD,
    /** Only assets whose name contains every word (case ignored) are used. */
    val match: List<String> = emptyList(),
    /** Asset name to prefer when several match (for example app.aemu.apk). */
    val prefer: String? = null,
    val exclude: List<String> = emptyList(),
    val pkg: String? = null,
    val activity: String? = null,
    val links: List<Pair<String, String>> = emptyList(),
)

object Catalog {
    const val HARMONY_PAGE = "https://github.com/cameleonnbss/Multi-Android/releases"
    const val AEMULATOR_PAGE = "https://github.com/uxazu/AEmulator"
    const val AEMULATOR_PACKAGE = "app.aemu"
    const val AEMULATOR_ACTIVITY = "app.aemu.ui.MainActivity"
    const val OWN_PACKAGE = "com.cameleonnbss.multiandroid"
    const val OWN_ENGINE_ACTIVITY = "com.cameleonnbss.multiandroid.Home"
    const val FIRMWARE_ACTIVITY = "com.cameleonnbss.multiandroid.emulator.FirmwareActivity"

    val engines = listOf(
        StoreApp(
            "harmony", "HarmonyOS (moteur intégré)", null, null, HARMONY_PAGE,
            "Le moteur HarmonyOS est intégré à cette app : aucun APK séparé. Créez un conteneur : il télécharge le firmware HarmonyOS (7 Go, 12 Go pour le bureau) depuis les serveurs HUAWEI. 13 Go libres (22 Go bureau).",
            "The HarmonyOS engine is built into this app: no separate APK. Create a container: it downloads the HarmonyOS firmware (7 GB, 12 GB for desktop) from HUAWEI's servers. 13 GB free (22 GB desktop).",
            mode = Mode.BUILTIN, pkg = OWN_PACKAGE, activity = OWN_ENGINE_ACTIVITY,
        ),
        StoreApp(
            "idroid", "iOS (iDroid)", "tiann", "iDroid", "https://github.com/tiann/iDroid/releases",
            "Installe iDroid. Dans iDroid, choisis le firmware « iOS (global) » : c'est iDroid qui le télécharge depuis les serveurs Apple. Multi-Android ne fournit aucun firmware Apple.",
            "Installs iDroid. In iDroid, choose the “iOS (global)” firmware: iDroid downloads it from Apple's servers. Multi-Android provides no Apple firmware.",
            match = listOf("idroid"), pkg = "dev.idroid.panel",
        ),
    )

    val linux = listOf(
        StoreApp("droidlux", "DroidLux", "Thorrden", "DroidLux", "https://github.com/Thorrden/DroidLux",
            "Bureau Linux complet dans une app, sans root.", "Full Linux desktop in an app, no root.", match = listOf("apk")),
        StoreApp("andronix", "Andronix", null, null, "https://andronix.app",
            "Distributions Linux dans Termux, sans root. Site officiel (app sur le Play Store).", "Linux distributions in Termux, no root. Official site (app on Play Store).", mode = Mode.LINK),
        StoreApp("lfa", "Linux-For-Android", "pdev-labs", "Linux-For-Android", "https://github.com/pdev-labs/Linux-For-Android",
            "Termux + proot-distro empaqueté, sans root.", "Termux + proot-distro packaged, no root.", match = listOf("apk")),
        StoreApp("droidnative", "DroidNative", "DroidNative", "DroidNativeApp", "https://github.com/DroidNative/DroidNativeApp",
            "Applications Linux Void dans Android, avec Vulkan.", "Void Linux apps on Android, with Vulkan.", match = listOf("apk")),
        StoreApp("termux", "Termux + proot-distro", null, null, "https://f-droid.org/packages/com.termux/",
            "Termux depuis F-Droid, puis proot-distro (github.com/termux/proot-distro) : Debian, Ubuntu, Alpine… sans root.", "Termux from F-Droid, then proot-distro (github.com/termux/proot-distro): Debian, Ubuntu, Alpine… without root.", mode = Mode.LINK),
        StoreApp("userland", "UserLAnd", "CypherpunkArmory", "UserLAnd", "https://github.com/CypherpunkArmory/UserLAnd",
            "Distributions Linux sans root, avec interface simple.", "Linux distributions without root, simple interface.", match = listOf("apk")),
    )

    val windowsApps = listOf(
        StoreApp("winlator", "Winlator", "brunodev85", "winlator", "https://github.com/brunodev85/winlator",
            "Wine + Box64, pilote Vortek pour Mali et autres GPU. Beaucoup d'apps x86/x64 et de jeux anciens, pas tous.", "Wine + Box64, Vortek driver for Mali and other GPUs. Many x86/x64 apps and older games, not all.", match = listOf("apk")),
        StoreApp("mobox", "Mobox", "olegos2", "mobox", "https://github.com/olegos2/mobox",
            "Wine + Box64 dans Termux. Archivé en 2025 mais encore utilisable.", "Wine + Box64 in Termux. Archived in 2025 but still usable.", match = listOf("apk")),
    )

    val windowsFull = StoreApp(
        "windows-full", "Windows complet", null, null, "https://github.com/brunodev85/winlator",
        "Windows complet (noyau, bureau, services) n'est pas possible sur un téléphone Android non modifié aujourd'hui. Pour les apps et jeux Windows, voir Winlator et Mobox ci-dessus.",
        "Full Windows (kernel, desktop, services) is not possible on a stock Android phone today. For Windows apps and games, see Winlator and Mobox above.",
        mode = Mode.DEVELOPMENT,
        links = listOf("Winlator" to "https://github.com/brunodev85/winlator", "Mobox" to "https://github.com/olegos2/mobox"),
    )

    val androidApps = listOf(
        StoreApp(
            "aemulator", "AEmulator", "uxazu", "AEmulator", AEMULATOR_PAGE,
            "Émulateur open source (GPL-3.0) : démarre de vraies images Android 2.3 à 17 (ZIP de recovery, Odin tar.md5, image d'usine, GSI/system.img). APK officiel téléchargé depuis les versions GitHub d'uxazu/AEmulator, en un tap.",
            "Open-source emulator (GPL-3.0): boots real Android 2.3 to 17 images (recovery ZIP, Odin tar.md5, factory image, GSI/system.img). Official APK downloaded in one tap from uxazu/AEmulator GitHub releases.",
            match = listOf("aemu"), prefer = "app.aemu.apk", pkg = AEMULATOR_PACKAGE, activity = AEMULATOR_ACTIVITY,
        ),
        StoreApp(
            "firmware", "Catalogue de firmwares (32 sources officielles)", null, null, HARMONY_PAGE,
            "Catalogue intégré : LineageOS, Evolution X, /e/OS, GrapheneOS, crDroid, Samsung, Vivo OriginOS, Xiaomi, OPPO, OnePlus, Nothing, Motorola, Honor, Huawei, Google Pixel, AOSP GSI, Linux et Windows. Téléchargement direct, SHA-256 et compatibilité matérielle avec blocage si Incompatible.",
            "Built-in catalogue: LineageOS, Evolution X, /e/OS, GrapheneOS, crDroid, Samsung, Vivo OriginOS, Xiaomi, OPPO, OnePlus, Nothing, Motorola, Honor, Huawei, Google Pixel, AOSP GSI, Linux and Windows. Direct downloads, SHA-256 and hardware compatibility with blocking when Incompatible.",
            mode = Mode.BUILTIN, pkg = OWN_PACKAGE, activity = FIRMWARE_ACTIVITY,
        ),
    )

    val androidLinks = listOf(
        StoreApp("gsi", "Images GSI AOSP (officiel Google)", null, null, "https://developer.android.com/topic/generic-system-image/releases",
            "Images système Android génériques officielles. S'installent par le bootloader (fastboot), pas dans cette app.", "Official generic Android system images. Installed through the bootloader (fastboot), not inside this app.", mode = Mode.LINK),
        StoreApp("lineage", "LineageOS (officiel)", null, null, "https://download.lineageos.org",
            "ROMs Android officielles par appareil. Déverrouillage du bootloader et flash requis.", "Official per-device Android ROMs. Bootloader unlock and flashing required.", mode = Mode.LINK),
        StoreApp("limbo", "Limbo x86 (émulateur QEMU)", "limboemu", "limbo", "https://github.com/limboemu/limbo",
            "Émulateur QEMU sans root : peut démarrer une image Android x86, mais en logiciel, donc lent.", "No-root QEMU emulator: can boot an Android x86 image, but in software, so slow.", match = listOf("apk")),
    )
}

/** Official GitHub releases only: the hub downloads the APK the project published, never a copy. */
object GitHub {
    data class Asset(val name: String, val url: String, val size: Long, val digest: String)

    fun get(url: String): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.setRequestProperty("User-Agent", "MultiAndroidHub")
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        conn.connectTimeout = 15000; conn.readTimeout = 20000
        try {
            if (conn.responseCode !in 200..299) throw IllegalStateException("HTTP ${conn.responseCode}")
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally { conn.disconnect() }
    }

    /**
     * Finds an APK in the official releases of a project: newest release first.
     * The asset name must end in .apk, contain every word of [match], contain none of [exclude],
     * and [prefer] wins when one asset has exactly that name.
     */
    fun latestApk(owner: String, repo: String, match: List<String>, prefer: String? = null, exclude: List<String> = emptyList()): Asset {
        val arr = JSONArray(get("https://api.github.com/repos/$owner/$repo/releases?per_page=20"))
        val found = ArrayList<Asset>()
        for (i in 0 until arr.length()) {
            val r = arr.getJSONObject(i)
            if (r.optBoolean("draft")) continue
            val assets = r.optJSONArray("assets") ?: continue
            for (j in 0 until assets.length()) {
                val a = assets.getJSONObject(j); val n = a.optString("name")
                if (!n.endsWith(".apk", true)) continue
                if (match.any { !n.contains(it, true) }) continue
                if (exclude.any { n.contains(it, true) }) continue
                found += Asset(n, a.getString("browser_download_url"), a.optLong("size", -1), a.optString("digest"))
            }
        }
        if (found.isEmpty()) throw IllegalStateException("no APK in official releases")
        return found.firstOrNull { it.name == prefer } ?: found.first()
    }

    /** Downloads the asset; returns the SHA-256. When the release publishes a digest, it must match. */
    fun download(asset: Asset, dest: File, onProgress: (Float) -> Unit): String {
        dest.parentFile?.mkdirs()
        val conn = URL(asset.url).openConnection() as HttpURLConnection
        conn.setRequestProperty("User-Agent", "MultiAndroidHub")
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
            val sha = md.digest().joinToString("") { "%02x".format(it) }
            val expected = asset.digest.removePrefix("sha256:").lowercase()
            if (asset.digest.startsWith("sha256:") && expected.length == 64 && expected != sha) {
                dest.delete()
                throw IllegalStateException("SHA-256 mismatch")
            }
            return sha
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
    /** Opens an app with an explicit activity intent when known, else its launch intent. */
    fun open(c: Context, pkg: String, activity: String? = null): Boolean {
        if (activity != null) {
            val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setClassName(pkg, activity).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try { c.startActivity(i); return true } catch (_: Throwable) { }
        }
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
