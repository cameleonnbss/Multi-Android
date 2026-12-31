package com.cameleonnbss.multiandroid.emulator

import com.cameleonnbss.multiandroid.R

/** Three compatibility states shown next to sources, firmware files and engines. */
enum class CompatLevel { OK, MAYBE, NO }

data class CompatVerdict(val level: CompatLevel, val reasonEn: String = "", val reasonFr: String = "") {
    fun reason(lang: String): String = if (lang == "fr") reasonFr.ifBlank { reasonEn } else reasonEn.ifBlank { reasonFr }

    companion object {
        val ok = CompatVerdict(CompatLevel.OK)
        fun maybe(en: String, fr: String) = CompatVerdict(CompatLevel.MAYBE, en, fr)
        fun no(en: String, fr: String) = CompatVerdict(CompatLevel.NO, en, fr)
    }
}

/** How a firmware file can be used with AEmulator (github.com/uxazu/AEmulator). */
enum class AemuUse(val usable: Boolean) {
    RECOVERY_ZIP(true),
    ODIN_TAR(true),
    FACTORY_IMAGE(true),
    GSI_IMAGE(true),
    OTHER_ZIP(true),
    APK(false),
    OTHER(false),
    UNKNOWN(false)
}

object Compat {

    private val OEM_PORTALS = setOf(
        "google_pixel", "samsung", "vivo_originos", "xiaomi_hyperos", "oppo", "oneplus",
        "realme", "nothing", "motorola", "honor", "huawei"
    )

    private val GPU_SOURCES = mapOf(
        "harmonyos_huawei" to "HarmonyOS",
        "multiandroid_engine" to "HarmonyOS",
        "multiandroid" to "HarmonyOS",
        "droidmony" to "HarmonyOS",
        "idroid" to "iDroid",
        "winlator" to "Windows apps",
        "mobox" to "Windows apps",
        "gamehub" to "Windows apps"
    )

    private val BRAND_NAMES = mapOf(
        "google_pixel" to "Google Pixel",
        "samsung" to "Samsung Galaxy",
        "vivo_originos" to "Vivo",
        "xiaomi_hyperos" to "Xiaomi / Redmi / POCO",
        "oppo" to "OPPO",
        "oneplus" to "OnePlus",
        "realme" to "Realme",
        "nothing" to "Nothing",
        "motorola" to "Motorola",
        "honor" to "Honor",
        "huawei" to "Huawei"
    )

    /** Incompatible verdict when the detected GPU cannot run this source's engine. */
    private fun gpuBlock(sourceId: String, phone: PhoneInfo): CompatVerdict? {
        val target = GPU_SOURCES[sourceId] ?: return null
        if (phone.gpuSupportsVulkan) return null
        return CompatVerdict.no(
            "Incompatible GPU (${phone.gpuLabel}): $target needs an Adreno or Mali/Immortalis GPU with Vulkan.",
            "GPU incompatible (${phone.gpuLabel}) : $target demande un GPU Adreno ou Mali/Immortalis avec Vulkan."
        )
    }

    /** True when the source can provide firmware files that AEmulator might open. */
    fun aemuSource(source: Source): Boolean {
        if (source.kind == "github_releases" || source.kind == "fdroid") return false
        if (source.id in OEM_PORTALS) return true
        if (source.isDeviceSource) return true
        if (source.kind == "static") return true
        return false
    }

    /**
     * Classification of a file by name only. AEmulator (0.0.0.3) imports CWM/TWRP recovery ZIP,
     * Samsung Odin .tar.md5, Google factory .tgz, system.img/GSI and OTA system.new.dat.br.
     */
    fun aemuUse(fileName: String?): AemuUse {
        val n = (fileName ?: "").lowercase()
        if (n.isBlank()) return AemuUse.UNKNOWN
        if (n.endsWith(".apk")) return AemuUse.APK
        if (n.endsWith(".tar.md5") || n.endsWith(".tar")) return AemuUse.ODIN_TAR
        if (n.endsWith(".tgz") || n.endsWith(".tar.gz")) return AemuUse.FACTORY_IMAGE
        if (n.endsWith(".img") || n.endsWith(".img.gz") || n.endsWith(".img.xz") || n.endsWith(".img.br")) return AemuUse.GSI_IMAGE
        if (n.endsWith(".new.dat.br") || n.endsWith(".new.dat")) return AemuUse.GSI_IMAGE
        if (n.endsWith(".zip")) {
            if (n.contains("gsi") || n.startsWith("aosp_") || n.contains("gms_arm64")) return AemuUse.GSI_IMAGE
            if (n.contains("install") && (n.contains("graphene") || n.contains("calyx") || n.contains("factory"))) return AemuUse.OTHER_ZIP
            return AemuUse.RECOVERY_ZIP
        }
        return AemuUse.OTHER
    }

    // ---------- source verdicts ----------

    fun source(source: Source, phone: PhoneInfo): CompatVerdict {
        gpuBlock(source.id, phone)?.let { return it }

        // ---- application / engine sources (GitHub releases, F-Droid) ----
        if (source.kind == "github_releases" || source.kind == "fdroid") {
            return appSource(source, phone)
        }

        // ---- OEM portals: only the brand of this phone is compatible ----
        if (source.id in OEM_PORTALS) {
            val owned = Device.brandSourceIds(phone)
            if (source.id in owned) return CompatVerdict.ok
            val target = BRAND_NAMES[source.id] ?: source.name
            return CompatVerdict.no(
                "Firmware for $target, not for this ${phone.brandText.ifBlank { phone.model }} phone: another brand and SoC.",
                "Firmware pour $target, pas pour ce téléphone ${phone.brandText.ifBlank { phone.model }} : autre marque et autre SoC."
            )
        }

        return when (source.id) {
            "aosp_gsi" -> {
                if (!phone.arm64) CompatVerdict.no("GSI arm64 needs an arm64 phone.", "Les GSI arm64 demandent un téléphone arm64.")
                else CompatVerdict.maybe(
                    "GSI: works on a Project Treble phone with an unlocked bootloader (fastboot or DSU).",
                    "GSI : fonctionne sur un téléphone Project Treble avec bootloader déverrouillé (fastboot ou DSU)."
                )
            }
            "calyxos" -> {
                if (phone.isPixel) CompatVerdict.maybe(
                    "CalyxOS installs through its browser installer (WebUSB); check your Pixel codename.",
                    "CalyxOS s'installe via son installateur navigateur (WebUSB) ; vérifiez le codename de votre Pixel."
                ) else CompatVerdict.no(
                    "CalyxOS targets Google Pixel and a few other phones, not this ${phone.brandText.ifBlank { phone.model }}.",
                    "CalyxOS cible les Google Pixel et quelques autres téléphones, pas ce ${phone.brandText.ifBlank { phone.model }}."
                )
            }
            "pixelexperience" -> CompatVerdict.no(
                "PixelExperience stopped in 2024: no build for a recent phone like this one.",
                "PixelExperience est arrêté depuis 2024 : aucun build pour un téléphone récent comme celui-ci."
            )
            "paranoidandroid" -> CompatVerdict.no(
                "Paranoid Android site is unreachable (403). No build available.",
                "Le site Paranoid Android est injoignable (403). Aucun build disponible."
            )
            "grapheneos" -> {
                if (phone.isPixel) CompatVerdict.ok
                else CompatVerdict.no(
                    "GrapheneOS runs only on Google Pixel (Tensor) devices.",
                    "GrapheneOS ne fonctionne que sur les Google Pixel (Tensor)."
                )
            }
            "lineageos", "evolutionx", "eos", "crdroid" -> {
                val matched = source.devices.any { Device.matches(phone, it.codename, it.name) }
                if (matched) CompatVerdict.ok
                else CompatVerdict.maybe(
                    "Builds exist only for supported devices: choose your exact codename.",
                    "Builds prévus seulement pour les appareils supportés : choisissez votre codename exact."
                )
            }
            else -> CompatVerdict.ok
        }
    }

    private fun appSource(source: Source, phone: PhoneInfo): CompatVerdict {
        gpuBlock(source.id, phone)?.let { return it }
        if (!phone.arm64) return CompatVerdict.no("This app ships arm64 only.", "Cette app n'existe qu'en arm64.")
        return when (source.id) {
            "aemulator" -> {
                if (phone.sdk < 26) CompatVerdict.no(
                    "AEmulator needs Android 8.0 (API 26) or later.",
                    "AEmulator demande Android 8.0 (API 26) ou plus."
                )
                else if (phone.freeBytes in 1..(3L * 1024 * 1024 * 1024)) CompatVerdict.maybe(
                    "AEmulator is compatible; it needs 1 to 3 GB of free space per firmware (you have ${formatBytes(phone.freeBytes)}).",
                    "AEmulator est compatible ; il demande 1 à 3 Go libres par firmware (vous avez ${formatBytes(phone.freeBytes)})."
                )
                else CompatVerdict.ok
            }
            "winlator", "mobox" -> if (phone.gpuIsAdreno) CompatVerdict.maybe(
                "Windows apps and games only (no full Windows desktop). Adreno GPU: best case; needs your own Windows app/game.",
                "Apps et jeux Windows seulement (pas de bureau Windows complet). GPU Adreno : meilleur cas ; il faut votre propre app/jeu Windows."
            ) else CompatVerdict.maybe(
                "Windows apps and games only. Mali/Immortalis/PowerVR GPU support is limited (Adreno recommended).",
                "Apps et jeux Windows seulement. Le support GPU Mali/Immortalis/PowerVR est limité (Adreno recommandé)."
            )
            "gamehub" -> CompatVerdict.maybe(
                "Runs with limits: needs a Steam/Epic/GOG account; speed depends on the game.",
                "Fonctionne avec des limites : compte Steam/Epic/GOG nécessaire ; la vitesse dépend du jeu."
            )
            "idroid" -> CompatVerdict.maybe(
                "iOS via iDroid: the app works on arm64; booting iOS depends on iDroid and your iOS image.",
                "iOS via iDroid : l'app fonctionne en arm64 ; démarrer iOS dépend d'iDroid et de votre image iOS."
            )
            "droidlux" -> CompatVerdict.maybe(
                "Full Linux desktop, no root. The distribution is downloaded on first start (several GB).",
                "Bureau Linux complet, sans root. La distribution est téléchargée au premier lancement (plusieurs Go)."
            )
            "droidnative" -> CompatVerdict.maybe(
                "Linux apps in their own windows, no root. About 1 GB is downloaded on first start.",
                "Apps Linux dans leurs propres fenêtres, sans root. Environ 1 Go est téléchargé au premier lancement."
            )
            "linux_for_android" -> CompatVerdict.maybe(
                "Does not run directly: it is a script that works inside Termux (proot-distro). Install Termux first.",
                "Ne tourne pas directement : c'est un script qui s'utilise dans Termux (proot-distro). Installez Termux d'abord."
            )
            "multiandroid_engine", "multiandroid", "harmonyos_huawei" -> {
                if (phone.freeBytes in 1..(7L * 1024 * 1024 * 1024)) CompatVerdict.maybe(
                    "Needs about 7 GB (phone) or 12 GB (desktop) of free space for the HarmonyOS firmware.",
                    "Demande environ 7 Go (téléphone) ou 12 Go (bureau) d'espace libre pour le firmware HarmonyOS."
                ) else CompatVerdict.maybe(
                    "The engine itself downloads HarmonyOS firmware (~7 GB phone / ~12 GB desktop) with Wi-Fi.",
                    "Le moteur télécharge lui-même le firmware HarmonyOS (~7 Go téléphone / ~12 Go bureau) en Wi-Fi."
                )
            }
            else -> CompatVerdict.ok
        }
    }

    // ---------- firmware verdicts ----------

    fun firmware(item: FirmwareItem, source: Source, phone: PhoneInfo, selectedDevice: DeviceEntry? = null): CompatVerdict {
        if (!item.portalOnly && item.size != null && item.size > 0 && phone.freeBytes in 1..item.size) {
            return CompatVerdict.no(
                "Not enough free space: ${formatBytes(item.size)} needed, ${formatBytes(phone.freeBytes)} free.",
                "Pas assez d'espace libre : ${formatBytes(item.size)} requis, ${formatBytes(phone.freeBytes)} libres."
            )
        }
        val name = (item.fileName ?: "").lowercase()
        if (name.endsWith(".apk")) return appSource(source, phone)
        val base = source(source, phone)
        if (base.level == CompatLevel.NO) return base
        return when (source.id) {
            "grapheneos" -> if (!phone.isPixel) CompatVerdict.no(
                "GrapheneOS runs only on Google Pixel (Tensor) devices.",
                "GrapheneOS ne fonctionne que sur les Google Pixel (Tensor)."
            ) else if (selectedDevice != null && !Device.matches(phone, selectedDevice.codename, selectedDevice.name)) CompatVerdict.maybe(
                "Build for ${selectedDevice.codename} (${selectedDevice.name}), not for your ${phone.model}.",
                "Build pour ${selectedDevice.codename} (${selectedDevice.name}), pas pour votre ${phone.model}."
            ) else CompatVerdict.ok
            else -> {
                if (selectedDevice == null) {
                    base
                } else if (Device.matches(phone, selectedDevice.codename, selectedDevice.name)) {
                    CompatVerdict.ok
                } else {
                    CompatVerdict.maybe(
                        "Build for ${selectedDevice.codename} (${selectedDevice.name}), not for your ${phone.model}. Flashing another device's build can brick it.",
                        "Build pour ${selectedDevice.codename} (${selectedDevice.name}), pas pour votre ${phone.model}. Flasher le build d'un autre appareil peut le briquer."
                    )
                }
            }
        }
    }

    /** Short line that says if a firmware file can be used with AEmulator and how. */
    fun aemuLine(item: FirmwareItem, lang: String): String {
        val fr = lang == "fr"
        if (item.portalOnly) return if (fr) "AEmulator : inconnu (lien de page, pas un fichier direct)" else "AEmulator: unknown (page link, not a direct file)"
        val use = aemuUse(item.fileName)
        val text = when (use) {
            AemuUse.RECOVERY_ZIP -> if (fr) "utilisable : ZIP recovery (CWM/TWRP), à importer dans le module Android" else "usable: recovery ZIP (CWM/TWRP), import it in the Android module"
            AemuUse.ODIN_TAR -> if (fr) "utilisable : archive Odin (tar.md5), à importer dans le module Android" else "usable: Odin archive (tar.md5), import it in the Android module"
            AemuUse.FACTORY_IMAGE -> if (fr) "utilisable : image d'usine (factory image), à importer dans le module Android" else "usable: factory image, import it in the Android module"
            AemuUse.GSI_IMAGE -> if (fr) "utilisable comme GSI / image système (system.img) dans AEmulator" else "usable as GSI / system image (system.img) in AEmulator"
            AemuUse.OTHER_ZIP -> if (fr) "ZIP d'installation (format non listé par AEmulator)" else "install ZIP (format not listed by AEmulator)"
            AemuUse.APK -> if (fr) "non : c'est une application (APK), pas un firmware" else "no: this is an app (APK), not a firmware"
            AemuUse.OTHER -> if (fr) "non : format non reconnu par AEmulator" else "no: format not recognised by AEmulator"
            AemuUse.UNKNOWN -> if (fr) "inconnu (nom de fichier absent)" else "unknown (no file name)"
        }
        return if (fr) "AEmulator : $text." else "AEmulator: $text."
    }
}
