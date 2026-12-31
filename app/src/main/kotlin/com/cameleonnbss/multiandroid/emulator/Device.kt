package com.cameleonnbss.multiandroid.emulator

import com.cameleonnbss.multiandroid.R

import android.os.Build
import java.io.File

data class PhoneInfo(
    val manufacturer: String,
    val brand: String,
    val model: String,
    val device: String,
    val product: String,
    val socVendor: String = "",
    val socModel: String = "",
    val gpu: String = "",
    val arm64: Boolean = true,
    val sdk: Int = Build.VERSION.SDK_INT,
    val androidRelease: String = "",
    val freeBytes: Long = 0L
) {
    val brandText: String get() = manufacturer.ifBlank { brand }

    /** Best-effort SoC label, e.g. "Mediatek MT6991". */
    val socLabel: String
        get() = listOf(socVendor, socModel).filter { it.isNotBlank() }.joinToString(" ").ifBlank { "?" }

    val gpuLabel: String get() = gpu.ifBlank { "?" }

    val isPixel: Boolean
        get() = (manufacturer + " " + brand).lowercase().contains("google") || socVendor.lowercase().contains("google")

    val gpuIsAdreno: Boolean get() = gpu.lowercase().contains("adreno")
    val gpuIsMaliLike: Boolean
        get() = gpu.lowercase().contains("mali") || gpu.lowercase().contains("immortalis")

    /** True when a GPU name was detected (not empty or "?"). */
    val gpuKnown: Boolean get() = gpu.isNotBlank() && gpu.trim() != "?"

    /** Turnip (Adreno) and PanVK (Mali/Immortalis) are the two supported Vulkan paths. Unknown GPU is not blocked. */
    val gpuSupportsVulkan: Boolean get() = !gpuKnown || gpuIsAdreno || gpuIsMaliLike
}

object Device {

    private fun readFirstLine(path: String): String {
        return try {
            val f = File(path)
            if (f.canRead()) f.bufferedReader().use { it.readLine()?.trim().orEmpty() } else ""
        } catch (_: Throwable) {
            ""
        }
    }

    /** GPU name from sysfs when the kernel exposes it, else a hint from Build.HARDWARE. */
    fun detectGpu(): String {
        for (p in listOf(
            "/sys/kernel/gpu/gpu_model",
            "/sys/class/kgsl/kgsl-3d0/gpu_model",
            "/sys/kernel/debug/kgsl/kgsl-3d0/gpu_model",
            "/proc/gpuinfo"
        )) {
            val v = readFirstLine(p)
            if (v.isNotBlank() && v.length < 80) return v
        }
        val hw = Build.HARDWARE.orEmpty().lowercase()
        val board = Build.BOARD.orEmpty().lowercase()
        return when {
            hw.contains("qcom") || hw.contains("msm") || hw.contains("kalama") || hw.contains("crow") -> "Adreno (Qualcomm)"
            hw.contains("mt") || board.contains("mt") -> "Mali/Immortalis (MediaTek)"
            hw.contains("exynos") || board.contains("exynos") || hw.contains("s5e") -> "Mali/Xclipse (Exynos)"
            hw.contains("tensor") || hw.contains("zuma") || hw.contains("ripcurrent") -> "Mali (Tensor)"
            else -> Build.HARDWARE.orEmpty().ifBlank { "?" }
        }
    }

    fun detectFreeBytes(): Long {
        var best = 0L
        for (p in listOf("/data", "/storage/emulated/0", "/")) {
            val v = try {
                File(p).usableSpace
            } catch (_: Throwable) {
                0L
            }
            if (v > best) best = v
        }
        return best
    }

    /** Safe values when the device cannot be read: the hub still opens. */
    fun fallback() = PhoneInfo(
        manufacturer = Build.MANUFACTURER.orEmpty(),
        brand = Build.BRAND.orEmpty(),
        model = Build.MODEL.orEmpty(),
        device = Build.DEVICE.orEmpty(),
        product = Build.PRODUCT.orEmpty(),
        androidRelease = Build.VERSION.RELEASE.orEmpty(),
    )

    fun detect(): PhoneInfo = try { read() } catch (_: Throwable) { fallback() }

    private fun read(): PhoneInfo {
        val socVendor = if (Build.VERSION.SDK_INT >= 31) Build.SOC_MANUFACTURER.orEmpty() else ""
        val socModel = if (Build.VERSION.SDK_INT >= 31) Build.SOC_MODEL.orEmpty() else ""
        val abis: Array<String> = try {
            Build.SUPPORTED_ABIS ?: emptyArray()
        } catch (_: Throwable) {
            emptyArray()
        }
        val arm64 = abis.isEmpty() || abis.any { it == "arm64-v8a" }
        return PhoneInfo(
            manufacturer = Build.MANUFACTURER.orEmpty(),
            brand = Build.BRAND.orEmpty(),
            model = Build.MODEL.orEmpty(),
            device = Build.DEVICE.orEmpty(),
            product = Build.PRODUCT.orEmpty(),
            socVendor = socVendor,
            socModel = socModel,
            gpu = detectGpu(),
            arm64 = arm64,
            sdk = Build.VERSION.SDK_INT,
            androidRelease = Build.VERSION.RELEASE.orEmpty(),
            freeBytes = detectFreeBytes()
        )
    }

    /** True when a catalog entry looks like the phone in the user's hand. */
    fun matches(phone: PhoneInfo, codename: String, name: String): Boolean {
        val c = codename.trim().lowercase()
        val n = name.trim().lowercase()
        val model = phone.model.trim().lowercase()
        val dev = phone.device.trim().lowercase()
        val prod = phone.product.trim().lowercase()
        if (c.isEmpty()) return false
        if (c == dev || c == prod) return true
        if (c.length >= 4 && (model == c || model.contains(c) || dev.contains(c))) return true
        // marketing name match, e.g. "Vivo X200 Pro" vs model "V2405A" or "X200 Pro"
        if (n.isNotEmpty() && n.length >= 5) {
            val brand = phone.manufacturer.trim().lowercase()
            val full = "$brand $model".trim()
            if (n == full || n == model) return true
        }
        return false
    }

    /** Source ids that belong to the manufacturer of the phone. */
    fun brandSourceIds(phone: PhoneInfo): Set<String> {
        val m = (phone.manufacturer + " " + phone.brand).lowercase()
        val ids = HashSet<String>()
        when {
            m.contains("vivo") || m.contains("iqoo") -> ids.add("vivo_originos")
            m.contains("samsung") -> ids.add("samsung")
            m.contains("xiaomi") || m.contains("redmi") || m.contains("poco") -> ids.add("xiaomi_hyperos")
            m.contains("oneplus") -> ids.add("oneplus")
            m.contains("oppo") -> ids.add("oppo")
            m.contains("realme") -> ids.add("realme")
            m.contains("nothing") -> ids.add("nothing")
            m.contains("motorola") -> ids.add("motorola")
            m.contains("honor") || m.contains("hihonor") -> ids.add("honor")
            m.contains("huawei") -> ids.add("huawei")
            m.contains("google") -> ids.add("google_pixel")
        }
        return ids
    }

    /** Embedded device matches across all device sources of the catalogue. */
    fun deviceMatches(catalogue: Catalogue, phone: PhoneInfo): List<Pair<Category, Pair<Source, DeviceEntry>>> {
        val out = ArrayList<Pair<Category, Pair<Source, DeviceEntry>>>()
        for ((cat, src) in catalogue.allSources) {
            for (d in src.devices) {
                if (matches(phone, d.codename, d.name)) {
                    out.add(cat to (src to d))
                }
            }
        }
        return out
    }

    fun pinned(catalogue: Catalogue, phone: PhoneInfo): List<Pair<Category, Source>> {
        val ids = brandSourceIds(phone)
        val result = ArrayList<Pair<Category, Source>>()
        val seen = HashSet<String>()
        for ((cat, src) in catalogue.allSources) {
            val deviceMatch = src.devices.any { matches(phone, it.codename, it.name) }
            if (src.id in ids || deviceMatch) {
                if (seen.add(src.id)) result.add(cat to src)
            }
        }
        return result
    }
}
