package com.cameleonnbss.multiandroid.hub

import android.content.Context
import android.content.Intent

enum class Mode { DOWNLOAD, LINK, DEVELOPMENT, BUILTIN }

/** One system, module or link shown in the dashboard. */
data class StoreApp(
    val id: String, val title: String,
    val descFr: String, val descEn: String,
    val mode: Mode = Mode.DEVELOPMENT,
)

object Catalog {
    const val OWN_PACKAGE = "com.cameleonnbss.multiandroid"
    const val OWN_ENGINE_ACTIVITY = "com.cameleonnbss.multiandroid.Home"

    /** Full Windows stays Incompatible; the button is disabled. */
    val windowsFull = StoreApp(
        "windows-full", "Windows complet",
        "Windows complet (noyau, bureau, services) n'est pas possible sur un téléphone Android non modifié aujourd'hui. Le module Windows de Multi-Android vise les applications et jeux (Wine et Box64) et reste en développement.",
        "Full Windows (kernel, desktop, services) is not possible on a stock Android phone today. Multi-Android's Windows module targets applications and games (Wine and Box64) and stays in development.",
        mode = Mode.DEVELOPMENT,
    )
}

/** Starts an activity that lives inside Multi-Android itself. No external app is needed. */
object Installer {
    fun open(c: Context, pkg: String, activity: String): Boolean {
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setClassName(pkg, activity).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            c.startActivity(i)
            true
        } catch (_: Throwable) {
            false
        }
    }
}
