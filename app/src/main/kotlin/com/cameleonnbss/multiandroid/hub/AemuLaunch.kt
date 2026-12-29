package com.cameleonnbss.multiandroid.hub

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.cameleonnbss.multiandroid.aemu.ui.MainActivity
import java.io.File

/** Starts AEmulator inside Multi-Android; the engine is a module of this same APK. */
object AemuLaunch {
    fun open(c: Context, file: File? = null) {
        val i = if (file != null) {
            val n = file.name.lowercase()
            val mime = when {
                n.endsWith(".zip") -> "application/zip"
                n.endsWith(".tgz") || n.endsWith(".tar.gz") -> "application/gzip"
                n.endsWith(".tar.md5") || n.endsWith(".tar") -> "application/x-tar"
                else -> "application/octet-stream"
            }
            val uri = FileProvider.getUriForFile(c, c.packageName + ".files", file)
            Intent(Intent.ACTION_VIEW).setClass(c, MainActivity::class.java)
                .setDataAndType(uri, mime)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } else {
            Intent(c, MainActivity::class.java)
        }
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        c.startActivity(i)
    }
}
