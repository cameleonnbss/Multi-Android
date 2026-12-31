package com.cameleonnbss.multiandroid.hub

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
    val mali: Boolean, val kgsl: Boolean, val powervr: Boolean, val xclipse: Boolean,
    val pageKb: Int, val gpu: String, val driver: String, val arm64: Boolean,
) {
    private val parts get() = kernel.split('.', '-').mapNotNull { it.toIntOrNull() }
    val kernelGood get() = parts.size > 1 && (parts[0] > 4 || parts[0] == 4 && parts[1] >= 19)
    /** adreno, mali, powervr, xclipse, none */
    val kind get() = when { kgsl -> "adreno"; mali -> "mali"; powervr -> "powervr"; xclipse -> "xclipse"; else -> "none" }
    val socText get() = listOf(socVendor, socModel).filter { it.isNotEmpty() && it != "unknown" }.joinToString(" ").ifEmpty { "—" }

    companion object {
        /** Safe values when the phone cannot be read: the hub still opens. */
        fun fallback() = Phone(
            maker = Build.MANUFACTURER.orEmpty().ifBlank { "?" }, model = Build.MODEL.orEmpty().ifBlank { "?" },
            socVendor = "", socModel = "", kernel = "", sdk = Build.VERSION.SDK_INT, release = Build.VERSION.RELEASE.orEmpty(),
            ramGb = 0.0, freeGb = 0.0, mali = false, kgsl = false, powervr = false, xclipse = false,
            pageKb = 0, gpu = "—", driver = "aucun nœud GPU pris en charge (/dev/mali0, /dev/kgsl-3d0)",
            arm64 = try { Build.SUPPORTED_ABIS.any { it == "arm64-v8a" } } catch (_: Throwable) { true },
        )

        fun of(c: Context): Phone = try { read(c) } catch (_: Throwable) { fallback() }

        private fun read(c: Context): Phone {
            fun exists(p: String) = try { File(p).exists() } catch (_: Throwable) { false }
            val kgsl = exists("/dev/kgsl-3d0")
            val mali = !kgsl && exists("/dev/mali0")
            val powervr = !kgsl && !mali && (exists("/dev/pvrsrvkm") || exists("/dev/pvr"))
            val vendor = Build.SOC_MANUFACTURER.orEmpty().let {
                when {
                    it.equals("QTI", true) || it.equals("Qualcomm", true) -> "Qualcomm"
                    it.equals("MTK", true) || it.equals("MediaTek", true) -> "MediaTek"
                    it.isBlank() || it == Build.UNKNOWN -> ""
                    else -> it
                }
            }
            val model = Build.SOC_MODEL.orEmpty().ifBlank { "" }
            val hw = Build.HARDWARE.orEmpty().lowercase()
            val socText = (vendor + " " + model).uppercase()
            val exynos = vendor.contains("Samsung", true) || model.uppercase().let { it.startsWith("S5E") || it.contains("EXYNOS") } ||
                hw.contains("exynos") || hw.startsWith("s5e")
            val xclipse = !kgsl && !mali && !powervr && (exynos || socText.contains("XCLIPSE"))
            val gpu = when {
                kgsl -> try { File("/sys/class/kgsl/kgsl-3d0/gpu_model").readText().trim().takeIf { it.isNotEmpty() } } catch (_: Throwable) { null } ?: "Adreno"
                mali -> when (model.uppercase()) { "MT6991" -> "Immortalis-G925 MC12 (Dimensity 9400)"; else -> "Mali / Immortalis (Mali kbase)" }
                powervr -> "PowerVR"
                xclipse -> "Xclipse (Exynos)"
                else -> "—"
            }
            val driver = when {
                kgsl -> "$gpu · Adreno KGSL /dev/kgsl-3d0 · Turnip"
                mali -> "$gpu · Mali kbase /dev/mali0 · PanVK"
                powervr -> "$gpu · PowerVR : pas de pilote Vulkan"
                xclipse -> "$gpu · Xclipse : pas de pilote Vulkan"
                else -> "aucun nœud GPU pris en charge (/dev/mali0, /dev/kgsl-3d0)"
            }
            val mi = ActivityManager.MemoryInfo()
            try { c.getSystemService(ActivityManager::class.java)?.getMemoryInfo(mi) } catch (_: Throwable) { }
            val free = try { StatFs(Environment.getDataDirectory().path).availableBytes / 1e9 } catch (_: Throwable) { 0.0 }
            val page = try { Os.sysconf(OsConstants._SC_PAGESIZE) / 1024 } catch (_: Throwable) { 0L }
            val kernel = try { Os.uname().release.orEmpty() } catch (_: Throwable) { "" }
            val arm64 = try { Build.SUPPORTED_ABIS.any { it == "arm64-v8a" } } catch (_: Throwable) { true }
            return Phone(
                Build.MANUFACTURER.orEmpty().ifBlank { "?" }, Build.MODEL.orEmpty().ifBlank { "?" }, vendor, model,
                kernel, Build.VERSION.SDK_INT, Build.VERSION.RELEASE.orEmpty(),
                mi.totalMem / 1e9, free, mali, kgsl, powervr, xclipse, page.toInt(), gpu, driver, arm64,
            )
        }
    }
}

/** Exactly three states are shown next to a system or an item. */
enum class Support { WORKS, MAY_WORK, UNSUPPORTED }

data class Verdict(
    val support: Support,
    val label: String,
    val lineFr: String,
    val lineEn: String,
    val needsFr: String = "",
    val needsEn: String = "",
)

object Compat {
    private fun v(s: Support, fr: String, en: String, needsFr: String = "", needsEn: String = ""): Verdict {
        val label = when (s) {
            Support.WORKS -> "Compatible"
            Support.MAY_WORK -> "Peut fonctionner"
            Support.UNSUPPORTED -> "Incompatible"
        }
        return Verdict(s, label, fr, en, needsFr, needsEn)
    }

    private fun gb(p: Phone) = "%.1f".format(p.freeGb)

    /** Text for a GPU that no engine can use today. */
    private fun gpuName(p: Phone) = when (p.kind) {
        "xclipse" -> "Xclipse"
        "powervr" -> "PowerVR"
        else -> p.gpu
    }

    private fun gpuUnsupported(p: Phone, fr: Boolean): String = when (p.kind) {
        "xclipse" -> if (fr) "GPU Xclipse non pris en charge (aucun pilote Vulkan)." else "Xclipse GPU not supported (no Vulkan driver)."
        "powervr" -> if (fr) "GPU PowerVR non pris en charge (aucun pilote Vulkan)." else "PowerVR GPU not supported (no Vulkan driver)."
        else -> if (fr) "Aucun GPU Vulkan pris en charge détecté (/dev/mali0 et /dev/kgsl-3d0 absents)." else "No supported Vulkan GPU detected (/dev/mali0 and /dev/kgsl-3d0 missing)."
    }

    // ---- HarmonyOS engine (fork of Multi-Android) ----
    fun harmony(p: Phone): Verdict {
        val needsFr = "Android 12+, Linux 4.19+, arm64, 13 Go libres (22 Go pour le bureau) ; le moteur télécharge 7 Go de firmware depuis HUAWEI. Le premier démarrage peut redémarrer un téléphone MediaTek Mali."
        val needsEn = "Android 12+, Linux 4.19+, arm64, 13 GB free (22 GB desktop); the engine downloads 7 GB of firmware from HUAWEI. The first start can restart a MediaTek Mali phone."
        return when {
            !p.arm64 -> v(Support.UNSUPPORTED, "arm64 requis.", "arm64 required.", needsFr, needsEn)
            p.sdk < 31 -> v(Support.UNSUPPORTED, "Android 12 requis.", "Android 12 required.", needsFr, needsEn)
            !p.kernelGood -> v(Support.UNSUPPORTED, "Noyau Linux 4.19 requis (détecté : ${p.kernel}).", "Linux 4.19 required (found: ${p.kernel}).", needsFr, needsEn)
            p.freeGb < 13 -> v(Support.UNSUPPORTED, "Espace libre insuffisant : ${gb(p)} Go libres, 13 Go requis.", "Not enough free space: ${gb(p)} GB free, 13 GB required.", needsFr, needsEn)
            p.kind == "adreno" && p.ramGb < 7.5 -> v(Support.MAY_WORK,
                "GPU Adreno (${p.gpu}) : chemin Turnip, moins de 8 Go de RAM.",
                "Adreno GPU (${p.gpu}): Turnip path, less than 8 GB RAM.", needsFr, needsEn)
            p.kind == "adreno" -> v(Support.WORKS,
                "GPU Adreno (${p.gpu}) : chemin Turnip.",
                "Adreno GPU (${p.gpu}): Turnip path.", needsFr, needsEn)
            p.kind == "mali" -> v(Support.MAY_WORK,
                if (p.freeGb < 22) "GPU ${p.gpu} : même chemin PanVK que le Xiaomi 15T Pro ; 13 Go suffisent pour un conteneur téléphone, 22 Go pour le bureau (${gb(p)} Go libres). Les anciens Mali G57–G78 ne marchent pas."
                else "GPU ${p.gpu} : même chemin PanVK que le Xiaomi 15T Pro. Les anciens Mali G57–G78 ne marchent pas.",
                if (p.freeGb < 22) "GPU ${p.gpu}: same PanVK path as the Xiaomi 15T Pro; 13 GB is enough for a phone container, 22 GB for the desktop (${gb(p)} GB free). Older Mali G57–G78 do not work."
                else "GPU ${p.gpu}: same PanVK path as the Xiaomi 15T Pro. Older Mali G57–G78 do not work.",
                needsFr, needsEn)
            else -> v(Support.UNSUPPORTED, gpuUnsupported(p, true), gpuUnsupported(p, false), needsFr, needsEn)
        }
    }

    // ---- iDroid (iOS) ----
    fun idroid(p: Phone): Verdict {
        val needsFr = "Android 8+, arm64, environ 13 Go libres pour iOS (firmware IPSW importé dans le module iOS). Moteur iDroid intégré ; Adreno ou Mali/Immortalis (PanVK en secours)."
        val needsEn = "Android 8+, arm64, about 13 GB free for iOS (IPSW firmware imported into the iOS module). Built-in iDroid engine; Adreno or Mali/Immortalis (PanVK fallback)."
        return when {
            !p.arm64 -> v(Support.UNSUPPORTED, "arm64 requis.", "arm64 required.", needsFr, needsEn)
            p.sdk < 26 -> v(Support.UNSUPPORTED, "Android 8 requis.", "Android 8 required.", needsFr, needsEn)
            p.freeGb < 13 -> v(Support.UNSUPPORTED, "Espace libre insuffisant : ${gb(p)} Go libres, 13 Go requis.", "Not enough free space: ${gb(p)} GB free, 13 GB required.", needsFr, needsEn)
            p.kind == "adreno" && p.ramGb >= 7.5 -> v(Support.WORKS,
                "GPU Adreno (${p.gpu}) : le module iOS (iDroid) prend Adreno en charge en priorité.",
                "Adreno GPU (${p.gpu}): the iOS module (iDroid) supports Adreno first.", needsFr, needsEn)
            p.kind == "adreno" -> v(Support.MAY_WORK,
                "GPU Adreno (${p.gpu}) : moins de 8 Go de RAM.",
                "Adreno GPU (${p.gpu}): less than 8 GB RAM.", needsFr, needsEn)
            p.kind == "mali" -> v(Support.MAY_WORK,
                "GPU ${p.gpu} : le module iOS (iDroid) vise Mali-G715, G925-Immortalis et G615 ; PanVK en secours.",
                "GPU ${p.gpu}: the iOS module (iDroid) targets Mali-G715, G925-Immortalis and G615; PanVK fallback.", needsFr, needsEn)
            else -> v(Support.UNSUPPORTED, gpuUnsupported(p, true), gpuUnsupported(p, false), needsFr, needsEn)
        }
    }

    // ---- Linux module (no root, proot) ----
    fun linux(p: Phone): Verdict {
        val needsFr = "Module Linux (proot) intégré : Android 11+, arm64, sans root ; environ 2 à 3 Go libres par distribution ; vitesse native ARM."
        val needsEn = "Built-in Linux module (proot): Android 11+, arm64, no root; about 2 to 3 GB free per distribution; native ARM speed."
        return when {
            !p.arm64 -> v(Support.UNSUPPORTED, "arm64 requis.", "arm64 required.", needsFr, needsEn)
            p.sdk < 30 -> v(Support.UNSUPPORTED, "Android 11 requis.", "Android 11 required.", needsFr, needsEn)
            p.freeGb < 3 -> v(Support.UNSUPPORTED, "Espace libre insuffisant : ${gb(p)} Go libres, 3 Go requis.", "Not enough free space: ${gb(p)} GB free, 3 GB required.", needsFr, needsEn)
            else -> v(Support.WORKS,
                "Module Linux (proot) : sans root, vitesse native ARM. ${gb(p)} Go libres.",
                "Linux module (proot): no root, native ARM speed. ${gb(p)} GB free.", needsFr, needsEn)
        }
    }

    // ---- Windows module (Wine + Box64) ----
    fun windowsApps(p: Phone): Verdict {
        val needsFr = "Module Windows (Wine + Box64) intégré : Android 11+, arm64, sans root, 8 à 16 Go libres. Les fichiers Windows viennent de l'utilisateur. Beaucoup d'apps x86/x64 et de jeux anciens, pas tous."
        val needsEn = "Built-in Windows module (Wine + Box64): Android 11+, arm64, no root, 8 to 16 GB free. Windows files come from the user. Many x86/x64 apps and older games, not all."
        return when {
            !p.arm64 -> v(Support.UNSUPPORTED, "arm64 requis.", "arm64 required.", needsFr, needsEn)
            p.sdk < 30 -> v(Support.UNSUPPORTED, "Android 11 requis.", "Android 11 required.", needsFr, needsEn)
            p.kind !in listOf("adreno", "mali") -> v(Support.UNSUPPORTED,
                "GPU ${gpuName(p)} non pris en charge (Vulkan requis).", "GPU ${gpuName(p)} not supported (Vulkan required).", needsFr, needsEn)
            p.freeGb < 8 -> v(Support.UNSUPPORTED, "Espace libre insuffisant : ${gb(p)} Go libres, 8 Go requis.", "Not enough free space: ${gb(p)} GB free, 8 GB required.", needsFr, needsEn)
            else -> v(Support.MAY_WORK,
                "Wine + Box64 : beaucoup d'apps et jeux Windows anciens, pas tous (${gb(p)} Go libres).",
                "Wine + Box64: many Windows apps and older games, not all (${gb(p)} GB free).", needsFr, needsEn)
        }
    }

    // ---- Full Windows ----
    fun windowsFull(): Verdict = v(Support.UNSUPPORTED,
        "Windows complet n'est pas possible sur un téléphone Android non modifié aujourd'hui.",
        "Full Windows is not possible on a stock Android phone today.")

    // ---- AEmulator ----
    fun aemulator(p: Phone): Verdict {
        val needsFr = "Android 12+, arm64, GPU Adreno ou Mali/Immortalis, espace libre pour les images. AEmulator (GPL-3.0) démarre de vraies images Android 2.3 à 17 (ZIP de recovery, Odin tar.md5, image d'usine, GSI/system.img)."
        val needsEn = "Android 12+, arm64, Adreno or Mali/Immortalis GPU, free space for images. AEmulator (GPL-3.0) boots real Android 2.3 to 17 images (recovery ZIP, Odin tar.md5, factory image, GSI/system.img)."
        return when {
            !p.arm64 -> v(Support.UNSUPPORTED, "arm64 requis.", "arm64 required.", needsFr, needsEn)
            p.sdk < 26 -> v(Support.UNSUPPORTED, "Android 8 requis.", "Android 8 required.", needsFr, needsEn)
            p.kind !in listOf("adreno", "mali") -> v(Support.UNSUPPORTED,
                "GPU ${gpuName(p)} non pris en charge (Adreno ou Mali/Immortalis requis).",
                "GPU ${gpuName(p)} not supported (Adreno or Mali/Immortalis required).", needsFr, needsEn)
            p.freeGb < 3 -> v(Support.MAY_WORK,
                "Moins de 3 Go libres : les images demandent de l'espace.",
                "Less than 3 GB free: images need space.", needsFr, needsEn)
            else -> v(Support.WORKS,
                "Émulateur open source : compatible avec ce téléphone arm64 (GPU ${p.gpu}).",
                "Open-source emulator: compatible with this arm64 phone (GPU ${p.gpu}).", needsFr, needsEn)
        }
    }

    // ---- Multi-Android Emulator app (firmware catalogue) ----
    fun firmwareCatalogue(p: Phone): Verdict {
        val needsFr = "Android 8+, arm64, espace libre pour les images. Le catalogue de firmwares intégré à Multi-Android contient les sources officielles et les téléchargements directs."
        val needsEn = "Android 8+, arm64, free space for the images. The firmware catalogue built into Multi-Android holds the official sources and direct downloads."
        return when {
            !p.arm64 -> v(Support.UNSUPPORTED, "arm64 requis.", "arm64 required.", needsFr, needsEn)
            p.sdk < 26 -> v(Support.UNSUPPORTED, "Android 8 requis.", "Android 8 required.", needsFr, needsEn)
            p.freeGb < 3 -> v(Support.MAY_WORK, "Moins de 3 Go libres : les images demandent de l'espace.", "Less than 3 GB free: images need space.", needsFr, needsEn)
            else -> v(Support.WORKS,
                "Catalogue de firmwares et téléchargements directs, ${gb(p)} Go libres.",
                "Firmware catalogue and direct downloads, ${gb(p)} GB free.", needsFr, needsEn)
        }
    }

    // ---- Official Android image links (GSI, LineageOS, Limbo) ----
    fun androidImages(p: Phone, lineage: Boolean = false): Verdict {
        val needsFr = "Images officielles : installation par le bootloader (déverrouillage/flash) ou QEMU logiciel, pas depuis le hub."
        val needsEn = "Official images: installed through the bootloader (unlock/flash) or software QEMU, not from the hub."
        return when {
            !p.arm64 -> v(Support.UNSUPPORTED, "arm64 requis.", "arm64 required.", needsFr, needsEn)
            else -> v(Support.MAY_WORK,
                if (lineage) "ROM par appareil : vérifiez que l'image correspond à votre SoC et modèle ; flash bootloader requis."
                else "Lien officiel seulement : l'image doit correspondre à votre SoC ; installation par bootloader ou QEMU lent.",
                if (lineage) "Per-device ROM: check that the image matches your SoC and model; bootloader flash required."
                else "Official link only: the image must match your SoC; install through the bootloader or slow QEMU.",
                needsFr, needsEn)
        }
    }
}
