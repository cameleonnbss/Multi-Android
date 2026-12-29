package dev.droidharmony.emulator

import android.os.Build

data class PhoneInfo(
    val manufacturer: String,
    val brand: String,
    val model: String,
    val device: String,
    val product: String
)

object Device {
    fun detect(): PhoneInfo = PhoneInfo(
        manufacturer = Build.MANUFACTURER.orEmpty(),
        brand = Build.BRAND.orEmpty(),
        model = Build.MODEL.orEmpty(),
        device = Build.DEVICE.orEmpty(),
        product = Build.PRODUCT.orEmpty()
    )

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
