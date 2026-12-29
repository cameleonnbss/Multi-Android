package dev.droidharmony.hub

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.system.Os
import android.system.OsConstants
import java.io.File

/** What this phone is, as far as the hub can tell without root. */
data class Phone(
    val maker: String, val model: String, val socVendor: String, val socModel: String,
    val kernel: String, val sdk: Int, val release: String, val ramGb: Double, val freeGb: Double,
    val mali: Boolean, val kgsl: Boolean, val pageKb: Int, val gpu: String, val driver: String, val arm64: Boolean,
) {
    private val parts get() = kernel.split('.', '-').mapNotNull { it.toIntOrNull() }
    val kernelGood get() = parts.size > 1 && (parts[0] > 4 || parts[0] == 4 && parts[1] >= 19)
    val kind get() = when { kgsl -> "adreno"; mali -> "mali"; else -> "none" }
    val socText get() = listOf(socVendor, socModel).filter { it.isNotEmpty() && it != "unknown" }.joinToString(" ").ifEmpty { "—" }

    companion object {
        fun of(c: Context): Phone {
            fun exists(p: String) = try { File(p).exists() } catch (_: Throwable) { false }
            val kgsl = exists("/dev/kgsl-3d0"); val mali = exists("/dev/mali0")
            val vendor = Build.SOC_MANUFACTURER.let {
                when {
                    it.equals("QTI", true) || it.equals("Qualcomm", true) -> "Qualcomm"
                    it.equals("MTK", true) || it.equals("MediaTek", true) -> "MediaTek"
                    it.isBlank() || it == Build.UNKNOWN -> ""
                    else -> it
                }
            }
            val model = Build.SOC_MODEL.ifBlank { "" }
            val gpu = when {
                mali -> when (model.uppercase()) { "MT6991" -> "Immortalis-G925 MC12 (Dimensity 9400)"; else -> "Mali / Immortalis (Mali kbase)" }
                kgsl -> try { File("/sys/class/kgsl/kgsl-3d0/gpu_model").readText().trim().takeIf { it.isNotEmpty() } } catch (_: Throwable) { null } ?: "Adreno"
                else -> "—"
            }
            val driver = when {
                mali -> "$gpu · Mali kbase /dev/mali0 · PanVK"
                kgsl -> "$gpu · Adreno KGSL /dev/kgsl-3d0 · Turnip"
                else -> "no /dev/mali0 and no /dev/kgsl-3d0"
            }
            val am = c.getSystemService(ActivityManager::class.java)
            val mi = ActivityManager.MemoryInfo(); am.getMemoryInfo(mi)
            val stat = StatFs(Environment.getDataDirectory().path)
            val free = stat.availableBytes / 1e9
            val page = try { Os.sysconf(OsConstants._SC_PAGESIZE) / 1024 } catch (_: Throwable) { 0L }
            return Phone(
                Build.MANUFACTURER.ifBlank { "?" }, Build.MODEL.ifBlank { "?" }, vendor, model,
                Os.uname().release, Build.VERSION.SDK_INT, Build.VERSION.RELEASE,
                mi.totalMem / 1e9, free, mali, kgsl, page.toInt(), gpu, driver,
                Build.SUPPORTED_ABIS.any { it == "arm64-v8a" },
            )
        }
    }
}

enum class Support { WORKS, MAY_WORK, UNSUPPORTED, INFO }

data class Verdict(val support: Support, val labelFr: String, val labelEn: String, val detailFr: String, val detailEn: String, val needsFr: String, val needsEn: String)

object Compat {
    private fun label(s: Support) = when (s) {
        Support.WORKS -> "Compatible" to "Compatible"
        Support.MAY_WORK -> "Peut fonctionner" to "May work"
        Support.UNSUPPORTED -> "Non compatible" to "Not supported"
        Support.INFO -> "Information" to "Information"
    }
    private fun v(s: Support, fr: String, en: String, needsFr: String, needsEn: String) = label(s).let { Verdict(s, it.first, it.second, fr, en, needsFr, needsEn) }

    fun harmony(p: Phone): Verdict {
        val needsFr = "Android 12+, Linux 4.19+, arm64, 13 Go libres (22 Go pour le bureau) ; firmware 7 Go téléchargé par le moteur depuis HUAWEI. Le premier démarrage peut redémarrer le téléphone."
        val needsEn = "Android 12+, Linux 4.19+, arm64, 13 GB free (22 GB desktop); the engine downloads 7 GB of firmware from HUAWEI. The first start can restart the phone."
        return when {
            !p.arm64 -> v(Support.UNSUPPORTED, "Téléphone non arm64.", "Phone is not arm64.", needsFr, needsEn)
            p.sdk < 31 -> v(Support.UNSUPPORTED, "Android 12 ou plus récent est nécessaire.", "Android 12 or newer is needed.", needsFr, needsEn)
            !p.kernelGood -> v(Support.UNSUPPORTED, "Noyau Linux 4.19 ou plus récent nécessaire (détecté : ${p.kernel}).", "Linux 4.19 or newer is needed (found: ${p.kernel}).", needsFr, needsEn)
            p.kgsl -> v(if (p.ramGb >= 7.5) Support.WORKS else Support.MAY_WORK,
                "GPU Adreno détecté (${p.gpu}) : chemin Turnip testé sur Snapdragon. ${if (p.ramGb < 7.5) "Moins de 8 Go de RAM : peut être lent." else ""}",
                "Adreno GPU detected (${p.gpu}): the Turnip path is tested on Snapdragon. ${if (p.ramGb < 7.5) "Less than 8 GB RAM: may be slow." else ""}", needsFr, needsEn)
            p.mali -> v(Support.MAY_WORK,
                "GPU Mali/Immortalis avec kbase détecté (${p.gpu}) : même chemin PanVK que le Xiaomi 15T Pro testé. Les Mali anciens à « job manager » (G57, G68, G77, G78…) ne marchent pas encore. ${if (p.freeGb < 13) "Espace libre insuffisant (< 13 Go)." else ""}",
                "Mali/Immortalis with kbase detected (${p.gpu}): same PanVK path as the tested Xiaomi 15T Pro. Older job-manager Mali GPUs (G57, G68, G77, G78...) do not work yet. ${if (p.freeGb < 13) "Not enough free space (< 13 GB)." else ""}", needsFr, needsEn)
            else -> v(Support.UNSUPPORTED,
                "Aucun pilote GPU compatible : /dev/mali0 et /dev/kgsl-3d0 sont absents (Xclipse, PowerVR ou autre).",
                "No supported GPU driver: /dev/mali0 and /dev/kgsl-3d0 are missing (Xclipse, PowerVR or other).", needsFr, needsEn)
        }
    }

    fun idroid(p: Phone): Verdict {
        val needsFr = "Android 8+, arm64, 50 Go libres pour iOS 27.2.1 (téléchargement 11 Go fait par iDroid depuis les serveurs Apple). GPU Adreno ou Mali/Immortalis (PanVK en secours)."
        val needsEn = "Android 8+, arm64, 50 GB free for iOS 27.2.1 (11 GB download done by iDroid from Apple's servers). Adreno or Mali/Immortalis GPU (PanVK fallback)."
        return when {
            !p.arm64 -> v(Support.UNSUPPORTED, "Téléphone non arm64.", "Phone is not arm64.", needsFr, needsEn)
            p.kgsl -> v(Support.WORKS, "GPU Adreno détecté (${p.gpu}) : iDroid indique Adreno comme principalement pris en charge. ${if (p.ramGb < 7.5) "Moins de 8 Go de RAM : peut être juste." else ""}",
                "Adreno GPU detected (${p.gpu}): iDroid lists Adreno as mostly supported. ${if (p.ramGb < 7.5) "Less than 8 GB RAM: may be tight." else ""}", needsFr, needsEn)
            p.mali -> v(Support.MAY_WORK, "GPU Mali/Immortalis détecté (${p.gpu}) : iDroid a testé Mali-G715, G925-Immortalis et G615 ; PanVK sert de secours sur kbase.",
                "Mali/Immortalis GPU detected (${p.gpu}): iDroid has tested Mali-G715, G925-Immortalis and G615; PanVK is the fallback on kbase.", needsFr, needsEn)
            else -> v(Support.UNSUPPORTED, "Aucun GPU Vulkan compatible détecté.", "No supported Vulkan GPU detected.", needsFr, needsEn)
        }
    }

    fun linux(p: Phone): Verdict {
        val needsFr = "Android 11+, arm64, sans root. Environ 2 à 3 Go libres par distribution. Vitesse native ARM."
        val needsEn = "Android 11+, arm64, no root. About 2 to 3 GB free per distribution. Native ARM speed."
        val s = if (!p.arm64 || p.sdk < 30) Support.UNSUPPORTED else if (p.freeGb < 3) Support.MAY_WORK else Support.WORKS
        return v(s, "Ces applications Linux sans root tournent en natif ARM dans un conteneur (proot). Il faut de l'espace libre : ${"%.1f".format(p.freeGb)} Go disponibles.",
            "These no-root Linux apps run natively on ARM in a container (proot). Free space is needed: ${"%.1f".format(p.freeGb)} GB available.", needsFr, needsEn)
    }

    fun windows(p: Phone): Verdict {
        val needsFr = "Android 11+, arm64, sans root. Winlator/Mobox : 8 à 16 Go libres. Les fichiers Windows (Wine, Box64, image de disque) viennent de l'utilisateur ou des projets. Beaucoup d'applications x86/x64 et de jeux anciens, pas tous."
        val needsEn = "Android 11+, arm64, no root. Winlator/Mobox: 8 to 16 GB free. Windows files (Wine, Box64, disk image) come from the user or the projects. Many x86/x64 apps and older games, not all."
        val s = when {
            !p.arm64 || p.sdk < 30 -> Support.UNSUPPORTED
            p.kind == "none" -> Support.MAY_WORK
            p.freeGb < 8 -> Support.MAY_WORK
            else -> Support.WORKS
        }
        val whyFr = if (p.kind == "none") "Aucun GPU Vulkan détecté : rendu logiciel très lent." else "GPU ${p.gpu} détecté. ${"%.1f".format(p.freeGb)} Go libres."
        val whyEn = if (p.kind == "none") "No Vulkan GPU detected: software rendering is very slow." else "GPU ${p.gpu} detected. ${"%.1f".format(p.freeGb)} GB free."
        return v(s, whyFr, whyEn, needsFr, needsEn)
    }

    fun android(p: Phone): Verdict {
        val needsFr = "Pas d'émulateur Android rapide sans root : un émulateur QEMU dans l'app tourne en logiciel, sans accélération matérielle. Les images GSI/ROM officielles se téléchargent depuis les sites officiels mais s'installent par le bootloader (déverrouillage/flash), pas depuis cette app."
        val needsEn = "No fast Android emulator without root: a QEMU emulator inside an app runs in software, without hardware acceleration. Official GSI/ROM images download from official sites but install through the bootloader (unlock/flash), not from this app."
        return v(Support.INFO, "Android dans Android sans root est limité. Cette carte donne des liens officiels, sans bundler d'image.", "Android-in-Android without root is limited. This card gives official links and bundles no image.", needsFr, needsEn)
    }
}
