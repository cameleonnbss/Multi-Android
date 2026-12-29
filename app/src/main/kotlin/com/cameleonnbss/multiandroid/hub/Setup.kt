package com.cameleonnbss.multiandroid.hub

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Packages visible through the manifest <queries> list (hub, engine, iDroid, AEmulator, emulator, Linux and Windows apps). */
fun installedApps(c: Context): Set<String> =
    try { c.packageManager.getInstalledPackages(0).map { it.packageName }.toSet() } catch (_: Throwable) { emptySet() }

/** Application context kept by the hub UI so the Open buttons can launch installed apps. */
var hubCtx: Context? = null

/** Opens an installed app: explicit activity when known (AEmulator, emulator app), else its launch intent. */
fun openApp(app: StoreApp): Boolean {
    val c = hubCtx ?: return false
    if (app.mode == Mode.BUILTIN) return app.activity != null && Installer.open(c, c.packageName, app.activity)
    val pkg = app.pkg ?: return false
    if (!installedApps(c).contains(pkg)) return false
    return Installer.open(c, pkg, app.activity)
}

/** One-time phone checks shown at the top of the hub. It only reads state and never sends data. */
object Setup {
    suspend fun run(c: Context, p: Phone, fr: Boolean): Pair<Map<String, Boolean>, String> = withContext(Dispatchers.IO) {
        hubCtx = c.applicationContext
        val battery = try { c.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName) } catch (_: Throwable) { false }
        val unknown = try { c.packageManager.canRequestPackageInstalls() } catch (_: Throwable) { false }
        val perms = listOf(
            Manifest.permission.POST_NOTIFICATIONS, Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO,
            Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION,
        ).filter { it != Manifest.permission.POST_NOTIFICATIONS || Build.VERSION.SDK_INT >= 33 }
            .all { c.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
        val yes = if (fr) "oui" else "yes"
        val no = if (fr) "non" else "no"
        mapOf("battery" to battery, "unknown" to unknown, "perms" to perms) to
            (if (fr) "Batterie sans limite : " else "Battery unrestricted: ") + (if (battery) yes else no) +
            (if (fr) " · installation d'apps inconnues : " else " · unknown-app installs: ") + (if (unknown) yes else no) +
            (if (fr) " · autorisations : " else " · permissions: ") + (if (perms) yes else no)
    }
}
