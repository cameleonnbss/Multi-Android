package com.cameleonnbss.multiandroid.hub

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.cameleonnbss.multiandroid.idroid.MainActivity
import java.io.File

/** Starts iDroid inside Multi-Android; the engine is a module of this same APK. */
object IdroidLaunch {
    fun open(c: Context, file: File? = null) {
        val i = if (file != null) {
            val uri = FileProvider.getUriForFile(c, c.packageName + ".files", file)
            Intent(Intent.ACTION_VIEW).setClass(c, MainActivity::class.java)
                .setDataAndType(uri, "application/zip")
                .putExtra("com.cameleonnbss.multiandroid.idroid.LOCAL_IPSW", true)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } else {
            Intent(c, MainActivity::class.java)
        }
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        c.startActivity(i)
    }
}
