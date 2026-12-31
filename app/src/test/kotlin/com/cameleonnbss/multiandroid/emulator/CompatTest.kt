package com.cameleonnbss.multiandroid.emulator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CompatTest {

    private val gb = 1024L * 1024 * 1024

    private fun phone(
        manufacturer: String = "Google",
        brand: String = "google",
        model: String = "Pixel 9 Pro",
        device: String = "caiman",
        product: String = "caiman",
        socVendor: String = "Google",
        socModel: String = "Tensor G4",
        gpu: String = "Adreno (Qualcomm)",
        arm64: Boolean = true,
        sdk: Int = 35,
        freeBytes: Long = 20L * gb,
    ) = PhoneInfo(
        manufacturer = manufacturer,
        brand = brand,
        model = model,
        device = device,
        product = product,
        socVendor = socVendor,
        socModel = socModel,
        gpu = gpu,
        arm64 = arm64,
        sdk = sdk,
        androidRelease = "15",
        freeBytes = freeBytes,
    )

    private fun source(
        id: String = "lineageos",
        kind: String = "lineage",
        name: String = id,
        devices: List<DeviceEntry> = emptyList(),
    ) = Source(
        id = id,
        name = name,
        kind = kind,
        description = LocalizedText("Description", "Description"),
        homepage = "https://example.com/",
        devices = devices,
    )

    private fun firmware(
        id: String = "fw",
        sourceId: String = "lineageos",
        fileName: String? = "lineage-caiman.zip",
        size: Long? = null,
        portalOnly: Boolean = false,
    ) = FirmwareItem(
        id = id,
        title = "Firmware",
        sourceId = sourceId,
        sourceName = sourceId,
        fileName = fileName,
        url = "https://example.com/$id",
        size = size,
        version = "1",
        android = "15",
        date = "2026-12-29",
        sha256 = null,
        portalOnly = portalOnly,
    )

    @Test
    fun phoneInfoDescribesGpuAndSoc() {
        val adreno = phone(gpu = "Adreno (Qualcomm)")
        assertTrue(adreno.gpuIsAdreno)
        assertFalse(adreno.gpuIsMaliLike)
        assertTrue(adreno.gpuKnown)
        assertTrue(adreno.gpuSupportsVulkan)
        assertTrue(adreno.isPixel)
        assertEquals("Google Tensor G4", adreno.socLabel)

        val mali = phone(gpu = "Immortalis-G925 MC12", manufacturer = "Xiaomi", brand = "Xiaomi", socVendor = "MediaTek", socModel = "MT6991")
        assertFalse(mali.gpuIsAdreno)
        assertTrue(mali.gpuIsMaliLike)
        assertTrue(mali.gpuSupportsVulkan)
        assertFalse(mali.isPixel)
        assertEquals("MediaTek MT6991", mali.socLabel)

        val powervr = phone(gpu = "PowerVR")
        assertFalse(powervr.gpuIsAdreno)
        assertFalse(powervr.gpuIsMaliLike)
        assertTrue(powervr.gpuKnown)
        assertFalse(powervr.gpuSupportsVulkan)

        val unknownGpu = phone(gpu = "?")
        assertFalse(unknownGpu.gpuKnown)
        assertTrue(unknownGpu.gpuSupportsVulkan)
        assertEquals("?", unknownGpu.gpuLabel)
        assertEquals("?", phone(socVendor = "", socModel = "").socLabel)
    }

    @Test
    fun matchesCodenamesAndBrands() {
        val p = phone(manufacturer = "Google", brand = "google", model = "Pixel 9 Pro", device = "caiman", product = "caiman", socVendor = "Google")
        assertTrue(Device.matches(p, "caiman", "Pixel 9 Pro"))
        assertFalse(Device.matches(p, "", "Pixel 9 Pro"))
        assertFalse(Device.matches(p, "x", "Other Phone"))

        val xiaomi = phone(manufacturer = "Xiaomi", brand = "Redmi", model = "24117RK2CG", device = "dada", product = "dada", socVendor = "MediaTek")
        assertEquals(setOf("xiaomi_hyperos"), Device.brandSourceIds(xiaomi))
        assertEquals(setOf("google_pixel"), Device.brandSourceIds(p))
        assertEquals(setOf("vivo_originos"), Device.brandSourceIds(phone(manufacturer = "vivo", brand = "iQOO")))
        assertEquals(setOf("honor"), Device.brandSourceIds(phone(manufacturer = "HONOR", brand = "HONOR")))
        assertTrue(Device.brandSourceIds(phone(manufacturer = "Unknown", brand = "Unknown")).isEmpty())

        val brandModel = phone(manufacturer = "Vivo", brand = "vivo", model = "V2405A", device = "pd2405", product = "pd2405")
        val name = "Vivo V2405A"
        assertTrue(Device.matches(brandModel, "pd2405", "Vivo X200 Pro"))
        assertTrue(name.lowercase().contains("v2405a"))
        assertTrue(Device.matches(brandModel, "v2405a", "Vivo X200 Pro"))
    }

    @Test
    fun classifiesAEmulatorFileFormats() {
        assertEquals(AemuUse.UNKNOWN, Compat.aemuUse(null))
        assertEquals(AemuUse.UNKNOWN, Compat.aemuUse("  "))
        assertEquals(AemuUse.APK, Compat.aemuUse("app.aemu.apk"))
        assertEquals(AemuUse.ODIN_TAR, Compat.aemuUse("AP_2026.tar.md5"))
        assertEquals(AemuUse.ODIN_TAR, Compat.aemuUse("image.tar"))
        assertEquals(AemuUse.FACTORY_IMAGE, Compat.aemuUse("factory.tgz"))
        assertEquals(AemuUse.FACTORY_IMAGE, Compat.aemuUse("factory.tar.gz"))
        assertEquals(AemuUse.GSI_IMAGE, Compat.aemuUse("system.img"))
        assertEquals(AemuUse.GSI_IMAGE, Compat.aemuUse("system.img.gz"))
        assertEquals(AemuUse.GSI_IMAGE, Compat.aemuUse("system.img.xz"))
        assertEquals(AemuUse.GSI_IMAGE, Compat.aemuUse("system.img.br"))
        assertEquals(AemuUse.GSI_IMAGE, Compat.aemuUse("system.new.dat.br"))
        assertEquals(AemuUse.GSI_IMAGE, Compat.aemuUse("aosp_arm64-2026.zip"))
        assertEquals(AemuUse.GSI_IMAGE, Compat.aemuUse("gsi_arm64.zip"))
        assertEquals(AemuUse.GSI_IMAGE, Compat.aemuUse("gms_arm64.zip"))
        assertEquals(AemuUse.OTHER_ZIP, Compat.aemuUse("grapheneos-install-caiman.zip"))
        assertEquals(AemuUse.RECOVERY_ZIP, Compat.aemuUse("lineage-22.0-caiman.zip"))
        assertEquals(AemuUse.OTHER, Compat.aemuUse("notes.txt"))

        assertTrue(AemuUse.RECOVERY_ZIP.usable)
        assertFalse(AemuUse.APK.usable)
    }

    @Test
    fun classifiesSourcesForAEmulator() {
        assertTrue(Compat.aemuSource(source(id = "lineageos", kind = "lineage")))
        assertTrue(Compat.aemuSource(source(id = "google_pixel", kind = "portal")))
        assertTrue(Compat.aemuSource(source(id = "aosp_gsi", kind = "static")))
        assertFalse(Compat.aemuSource(source(id = "aemulator", kind = "github_releases")))
        assertFalse(Compat.aemuSource(source(id = "fdroid_app", kind = "fdroid")))
        assertFalse(Compat.aemuSource(source(id = "random", kind = "portal")))
    }

    @Test
    fun blocksOemFirmwareForAnotherChipset() {
        val samsung = source(id = "samsung", kind = "portal", name = "Samsung")
        val verdict = Compat.source(samsung, phone(manufacturer = "Xiaomi", brand = "Xiaomi", model = "Mi 14", device = "houji", product = "houji", socVendor = "Qualcomm", socModel = "SM8650", gpu = "Adreno (Qualcomm)"))
        assertEquals(CompatLevel.NO, verdict.level)
        assertTrue(verdict.reason("en").contains("Samsung"))
        assertTrue(verdict.reason("fr").contains("Samsung"))

        val pixel = source(id = "google_pixel", kind = "portal", name = "Google Pixel")
        assertEquals(CompatLevel.OK, Compat.source(pixel, phone()).level)
        assertEquals(CompatLevel.OK, Compat.source(pixel, phone()).level)
    }

    @Test
    fun checksPixelOnlyAndArm64Sources() {
        val graphene = source(id = "grapheneos", kind = "graphene", name = "GrapheneOS")
        assertEquals(CompatLevel.OK, Compat.source(graphene, phone()).level)
        assertEquals(CompatLevel.NO, Compat.source(graphene, phone(manufacturer = "Xiaomi", brand = "Xiaomi", socVendor = "MediaTek")).level)

        val calyx = source(id = "calyxos", kind = "portal", name = "CalyxOS")
        assertEquals(CompatLevel.MAYBE, Compat.source(calyx, phone()).level)
        assertEquals(CompatLevel.NO, Compat.source(calyx, phone(manufacturer = "Xiaomi", brand = "Xiaomi", socVendor = "MediaTek")).level)

        val gsi = source(id = "aosp_gsi", kind = "static", name = "AOSP GSI")
        assertEquals(CompatLevel.MAYBE, Compat.source(gsi, phone()).level)
        assertEquals(CompatLevel.NO, Compat.source(gsi, phone(arm64 = false)).level)

        assertEquals(CompatLevel.NO, Compat.source(source(id = "pixelexperience", kind = "portal"), phone()).level)
        assertEquals(CompatLevel.NO, Compat.source(source(id = "paranoidandroid", kind = "portal"), phone()).level)

        val lineage = source(id = "lineageos", kind = "lineage", devices = listOf(DeviceEntry("caiman", "Pixel 9 Pro")))
        assertEquals(CompatLevel.OK, Compat.source(lineage, phone()).level)
        assertEquals(CompatLevel.MAYBE, Compat.source(lineage, phone(model = "Other", device = "other", product = "other")).level)
    }

    @Test
    fun blocksGpuIncompatibleEnginesAndFirmware() {
        val harmony = source(id = "harmonyos_huawei", kind = "portal", name = "HarmonyOS")
        assertEquals(CompatLevel.OK, Compat.source(harmony, phone(gpu = "Adreno (Qualcomm)")).level)
        assertEquals(CompatLevel.OK, Compat.source(harmony, phone(gpu = "Mali-G925")).level)
        val powerVr = Compat.source(harmony, phone(gpu = "PowerVR"))
        assertEquals(CompatLevel.NO, powerVr.level)
        assertTrue(powerVr.reason("en").contains("Incompatible GPU"))
        assertTrue(powerVr.reason("fr").contains("GPU incompatible"))

        val winlator = source(id = "winlator", kind = "github_releases", name = "Winlator")
        assertEquals(CompatLevel.MAYBE, Compat.source(winlator, phone(gpu = "Adreno (Qualcomm)")).level)
        assertEquals(CompatLevel.NO, Compat.source(winlator, phone(gpu = "Xclipse (Exynos)")).level)

        val winFirmware = firmware(sourceId = "winlator", fileName = "Winlator_11.3.apk")
        assertEquals(CompatLevel.NO, Compat.firmware(winFirmware, winlator, phone(gpu = "PowerVR"), null).level)

        // Unknown GPU does not block the user on a false negative.
        assertEquals(CompatLevel.OK, Compat.source(harmony, phone(gpu = "?")).level)
    }

    @Test
    fun firmwareVerdictsGateStorageAndDevice() {
        val lineage = source(id = "lineageos", kind = "lineage", devices = listOf(DeviceEntry("caiman", "Pixel 9 Pro")))
        val p = phone()
        assertEquals(CompatLevel.NO, Compat.firmware(firmware(size = 30L * gb), lineage, phone(freeBytes = 5L * gb), null).level)
        assertEquals(CompatLevel.OK, Compat.firmware(firmware(size = 2L * gb), lineage, p, DeviceEntry("caiman", "Pixel 9 Pro")).level)
        assertEquals(CompatLevel.MAYBE, Compat.firmware(firmware(), lineage, phone(device = "other", product = "other", model = "Other"), DeviceEntry("caiman", "Pixel 9 Pro")).level)

        val samsung = source(id = "samsung", kind = "portal")
        val samsungFirmware = firmware(sourceId = "samsung", fileName = "AP.tar.md5")
        assertEquals(CompatLevel.NO, Compat.firmware(samsungFirmware, samsung, p, null).level)

        val aemu = source(id = "aemulator", kind = "github_releases")
        val apk = firmware(sourceId = "aemulator", fileName = "app.aemu.apk")
        assertEquals(CompatLevel.NO, Compat.firmware(apk, aemu, phone(arm64 = false), null).level)
        assertEquals(CompatLevel.OK, Compat.firmware(apk, aemu, p, null).level)
    }

    @Test
    fun aemuLineExplainsTheFormat() {
        val item = firmware(fileName = "lineage-22.0-caiman.zip")
        assertTrue(Compat.aemuLine(item, "en").startsWith("AEmulator: usable: recovery ZIP"))
        assertTrue(Compat.aemuLine(item, "fr").startsWith("AEmulator : utilisable : ZIP recovery"))
        val portal = firmware(fileName = null, portalOnly = true)
        assertTrue(Compat.aemuLine(portal, "en").contains("unknown"))
        val apk = firmware(fileName = "app.apk")
        assertTrue(Compat.aemuLine(apk, "en").contains("not a firmware"))
        val unknown = firmware(fileName = null, portalOnly = false)
        assertNotNull(Compat.aemuLine(unknown, "en"))
        assertTrue(Compat.aemuLine(unknown, "en").contains("unknown"))
    }

    @Test
    fun verdictReasonUsesLanguageFallback() {
        val verdict = CompatVerdict.no("Blocked", "")
        assertEquals("Blocked", verdict.reason("en"))
        assertEquals("Blocked", verdict.reason("fr"))
        val maybe = CompatVerdict.maybe("", "Possible")
        assertEquals("Possible", maybe.reason("en"))
        assertEquals("Possible", maybe.reason("fr"))
        assertEquals("", CompatVerdict.ok.reason("en"))
    }
}
