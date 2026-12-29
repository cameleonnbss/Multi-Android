package com.cameleonnbss.multiandroid

import android.os.Build
import java.io.File

/** What this phone's GPU is and which Vulkan driver Multi-Android will use (drivers/vulkan/icd.cc). */
object Gpu {
    @JvmStatic private external fun hint(): Int

    private fun node(path: String) = try { File(path).exists() } catch (_: Throwable) { false }
    val maliNode get() = node("/dev/mali0")
    val kgslNode get() = node("/dev/kgsl-3d0")
    /** The same choice as drivers/vulkan/icd.cc: Turnip when /dev/kgsl-3d0 exists, else PanVK on /dev/mali0. */
    val kind: String get() = when { kgslNode -> "adreno"; maliNode -> "mali"; else -> "none" }

    /** Android's vendor string for the SoC maker. Vendors write it in different ways. */
    fun vendor(): String = Build.SOC_MANUFACTURER.let {
        when {
            it.equals("QTI", true) || it.equals("Qualcomm", true) -> "Qualcomm"
            it.equals("MTK", true) || it.equals("MediaTek", true) -> "MediaTek"
            it.isBlank() || it == Build.UNKNOWN -> ""
            else -> it
        }
    }
    fun soc(): String = listOf(vendor(), Build.SOC_MODEL).filter { it.isNotEmpty() && it != Build.UNKNOWN }.joinToString(" ").ifEmpty { "—" }

    /** Only chips we know well are named here. Everything else stays "Mali / Immortalis". */
    private fun knownModel(): String? = when (Build.SOC_MODEL.uppercase()) {
        "MT6991" -> "Immortalis-G925 MC12 (Dimensity 9400)"
        else -> null
    }
    private fun adrenoModel(): String? = try { File("/sys/class/kgsl/kgsl-3d0/gpu_model").readText().trim().takeIf { it.isNotEmpty() } } catch (_: Throwable) { null }

    fun gpu(): String = when (kind) {
        "mali" -> knownModel() ?: "Mali / Immortalis (Mali kbase)"
        "adreno" -> adrenoModel() ?: "Adreno"
        else -> "—"
    }
    /** What the Requirements page shows: the GPU, the kernel node, and the Vulkan driver. */
    fun driver(): String = when (kind) {
        "mali" -> "${gpu()} · Mali kbase /dev/mali0 · PanVK (vulkan.mali.so)"
        "adreno" -> "${gpu()} · Adreno KGSL /dev/kgsl-3d0 · Turnip (vulkan.tu.so)"
        else -> "no /dev/mali0 and no /dev/kgsl-3d0"
    }
    fun pages(): Long = try { android.system.Os.sysconf(android.system.OsConstants._SC_PAGESIZE) } catch (_: Throwable) { 0L }
    /** One line for the logs and "Save all logs": SoC, GPU, driver, board, Android, kernel, page size. */
    fun report(): String = "GPU: ${driver()} | SoC ${Build.SOC_MANUFACTURER} ${Build.SOC_MODEL} | ${Build.MANUFACTURER} ${Build.MODEL} | board ${Build.DEVICE}/${Build.HARDWARE} | Android ${Build.VERSION.RELEASE} (${Build.VERSION.SDK_INT}) | kernel ${Limits.kernel} | page ${pages()}"
    fun note() = try { android.util.Log.i("msh", "GPU: ${report()}") } catch (_: Throwable) { }

    /** For the environment HarmonyOS is started with; empty on every GPU but an Adreno 740 whose Android driver differs from what Mesa expects. */
    @JvmStatic fun environment(): Map<String, String> = try { note(); System.loadLibrary("gpu"); val h = hint(); if (h >= 0) android.util.Log.i("msh", "Adreno 740: Android's driver ${if (h == 1) "sets" else "does not set"} the hint for compressed pictures")
        if (h == 1) mapOf("FD_DEV_FEATURES" to "enable_tp_ubwc_flag_hint=1") else emptyMap() } catch (e: Throwable) { android.util.Log.w("msh", "gpu", e); emptyMap() }
}
