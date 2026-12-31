package com.cameleonnbss.multiandroid.hub

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CompatTest {

    private fun phone(
        maker: String = "Google",
        model: String = "Pixel 9 Pro",
        socVendor: String = "Google",
        socModel: String = "Tensor G4",
        kernel: String = "6.1.0-android14",
        sdk: Int = 35,
        release: String = "15",
        ramGb: Double = 12.0,
        freeGb: Double = 20.0,
        mali: Boolean = false,
        kgsl: Boolean = true,
        powervr: Boolean = false,
        xclipse: Boolean = false,
        pageKb: Int = 4,
        gpu: String = "Adreno (Qualcomm)",
        driver: String = "Adreno · Turnip",
        arm64: Boolean = true,
    ) = Phone(
        maker = maker,
        model = model,
        socVendor = socVendor,
        socModel = socModel,
        kernel = kernel,
        sdk = sdk,
        release = release,
        ramGb = ramGb,
        freeGb = freeGb,
        mali = mali,
        kgsl = kgsl,
        powervr = powervr,
        xclipse = xclipse,
        pageKb = pageKb,
        gpu = gpu,
        driver = driver,
        arm64 = arm64,
    )

    private fun gpuPhone(kind: String, freeGb: Double = 20.0, ramGb: Double = 12.0, arm64: Boolean = true, sdk: Int = 35, kernel: String = "6.1.0"): Phone = when (kind) {
        "adreno" -> phone(kgsl = true, mali = false, powervr = false, xclipse = false, gpu = "Adreno (Qualcomm)", freeGb = freeGb, ramGb = ramGb, arm64 = arm64, sdk = sdk, kernel = kernel)
        "mali" -> phone(kgsl = false, mali = true, powervr = false, xclipse = false, gpu = "Immortalis-G925 MC12", freeGb = freeGb, ramGb = ramGb, arm64 = arm64, sdk = sdk, kernel = kernel)
        "powervr" -> phone(kgsl = false, mali = false, powervr = true, xclipse = false, gpu = "PowerVR", freeGb = freeGb, ramGb = ramGb, arm64 = arm64, sdk = sdk, kernel = kernel)
        "xclipse" -> phone(kgsl = false, mali = false, powervr = false, xclipse = true, gpu = "Xclipse (Exynos)", freeGb = freeGb, ramGb = ramGb, arm64 = arm64, sdk = sdk, kernel = kernel)
        else -> phone(kgsl = false, mali = false, powervr = false, xclipse = false, gpu = "—", freeGb = freeGb, ramGb = ramGb, arm64 = arm64, sdk = sdk, kernel = kernel)
    }

    @Test
    fun phoneReadsKernelAndGpuKind() {
        assertTrue(phone(kernel = "6.1.0").kernelGood)
        assertTrue(phone(kernel = "5.10.1").kernelGood)
        assertTrue(phone(kernel = "4.19.1").kernelGood)
        assertFalse(phone(kernel = "4.14.1").kernelGood)
        assertFalse(phone(kernel = "3.18.0").kernelGood)
        assertFalse(phone(kernel = "unknown").kernelGood)

        assertEquals("adreno", gpuPhone("adreno").kind)
        assertEquals("mali", gpuPhone("mali").kind)
        assertEquals("powervr", gpuPhone("powervr").kind)
        assertEquals("xclipse", gpuPhone("xclipse").kind)
        assertEquals("none", gpuPhone("none").kind)
        assertEquals("Google Tensor G4", gpuPhone("adreno").socText)
        assertEquals("—", phone(socVendor = "unknown", socModel = "unknown").socText)
    }

    @Test
    fun everyVerdictUsesExactlyThreeLabels() {
        val verdicts = listOf(
            Compat.harmony(gpuPhone("adreno")),
            Compat.harmony(gpuPhone("powervr", freeGb = 1.0)),
            Compat.linux(gpuPhone("adreno")),
            Compat.windowsFull(),
        )
        assertEquals(
            listOf("Compatible", "Incompatible", "Compatible", "Incompatible"),
            verdicts.map { it.label },
        )
        assertEquals("Peut fonctionner", Compat.windowsApps(gpuPhone("adreno")).label)
        assertEquals("Peut fonctionner", Compat.idroid(gpuPhone("mali")).label)
    }

    @Test
    fun harmonyGateChecksArm64SdkKernelStorageAndGpu() {
        assertEquals(Support.WORKS, Compat.harmony(gpuPhone("adreno")).support)
        assertEquals(Support.MAY_WORK, Compat.harmony(gpuPhone("adreno", ramGb = 6.0)).support)
        assertEquals(Support.MAY_WORK, Compat.harmony(gpuPhone("mali")).support)
        assertEquals(Support.UNSUPPORTED, Compat.harmony(gpuPhone("powervr")).support)
        assertEquals(Support.UNSUPPORTED, Compat.harmony(gpuPhone("xclipse")).support)
        assertEquals(Support.UNSUPPORTED, Compat.harmony(gpuPhone("none")).support)
        assertEquals(Support.UNSUPPORTED, Compat.harmony(gpuPhone("adreno", freeGb = 12.9)).support)
        assertEquals(Support.UNSUPPORTED, Compat.harmony(gpuPhone("adreno", sdk = 30)).support)
        assertEquals(Support.UNSUPPORTED, Compat.harmony(gpuPhone("adreno", kernel = "4.14.0")).support)
        assertEquals(Support.UNSUPPORTED, Compat.harmony(gpuPhone("adreno", arm64 = false)).support)
    }

    @Test
    fun idroidGateChecksGpuSdkStorageAndArm64() {
        assertEquals(Support.WORKS, Compat.idroid(gpuPhone("adreno")).support)
        assertEquals(Support.MAY_WORK, Compat.idroid(gpuPhone("adreno", ramGb = 6.0)).support)
        assertEquals(Support.MAY_WORK, Compat.idroid(gpuPhone("mali")).support)
        assertEquals(Support.UNSUPPORTED, Compat.idroid(gpuPhone("powervr")).support)
        assertEquals(Support.UNSUPPORTED, Compat.idroid(gpuPhone("xclipse")).support)
        assertEquals(Support.UNSUPPORTED, Compat.idroid(gpuPhone("adreno", freeGb = 5.0)).support)
        assertEquals(Support.UNSUPPORTED, Compat.idroid(gpuPhone("adreno", sdk = 25)).support)
        assertEquals(Support.UNSUPPORTED, Compat.idroid(gpuPhone("adreno", arm64 = false)).support)
    }

    @Test
    fun linuxGateChecksArm64SdkAndStorage() {
        assertEquals(Support.WORKS, Compat.linux(gpuPhone("none", freeGb = 3.0, sdk = 30)).support)
        assertEquals(Support.UNSUPPORTED, Compat.linux(gpuPhone("none", freeGb = 3.0, sdk = 29)).support)
        assertEquals(Support.UNSUPPORTED, Compat.linux(gpuPhone("none", freeGb = 2.9)).support)
        assertEquals(Support.UNSUPPORTED, Compat.linux(gpuPhone("none", arm64 = false)).support)
    }

    @Test
    fun windowsAndAndroidModulesUseTheirOwnRules() {
        assertEquals(Support.MAY_WORK, Compat.windowsApps(gpuPhone("adreno", freeGb = 8.0)).support)
        assertEquals(Support.MAY_WORK, Compat.windowsApps(gpuPhone("mali", freeGb = 8.0)).support)
        assertEquals(Support.UNSUPPORTED, Compat.windowsApps(gpuPhone("powervr")).support)
        assertEquals(Support.UNSUPPORTED, Compat.windowsApps(gpuPhone("xclipse")).support)
        assertEquals(Support.UNSUPPORTED, Compat.windowsApps(gpuPhone("none")).support)
        assertEquals(Support.UNSUPPORTED, Compat.windowsApps(gpuPhone("adreno", freeGb = 7.9)).support)
        assertEquals(Support.UNSUPPORTED, Compat.windowsApps(gpuPhone("adreno", sdk = 29)).support)
        assertEquals(Support.UNSUPPORTED, Compat.windowsApps(gpuPhone("none", arm64 = false)).support)
        assertEquals(Support.UNSUPPORTED, Compat.windowsFull().support)

        assertEquals(Support.WORKS, Compat.aemulator(gpuPhone("adreno", sdk = 26)).support)
        assertEquals(Support.WORKS, Compat.aemulator(gpuPhone("mali")).support)
        assertEquals(Support.MAY_WORK, Compat.aemulator(gpuPhone("mali", freeGb = 2.9)).support)
        assertEquals(Support.UNSUPPORTED, Compat.aemulator(gpuPhone("none")).support)
        assertEquals(Support.UNSUPPORTED, Compat.aemulator(gpuPhone("adreno", sdk = 25)).support)
        assertEquals(Support.UNSUPPORTED, Compat.aemulator(gpuPhone("adreno", arm64 = false)).support)

        assertEquals(Support.WORKS, Compat.firmwareCatalogue(gpuPhone("none", freeGb = 3.0)).support)
        assertEquals(Support.MAY_WORK, Compat.firmwareCatalogue(gpuPhone("none", freeGb = 2.9)).support)
        assertEquals(Support.UNSUPPORTED, Compat.firmwareCatalogue(gpuPhone("none", sdk = 25)).support)
        assertEquals(Support.UNSUPPORTED, Compat.firmwareCatalogue(gpuPhone("none", arm64 = false)).support)

        assertEquals(Support.MAY_WORK, Compat.androidImages(gpuPhone("none", arm64 = true)).support)
        assertEquals(Support.MAY_WORK, Compat.androidImages(gpuPhone("none", arm64 = true), lineage = true).support)
        assertEquals(Support.UNSUPPORTED, Compat.androidImages(gpuPhone("none", arm64 = false)).support)
    }

    @Test
    fun verdictCarriesBothLanguages() {
        val v = Compat.harmony(gpuPhone("powervr"))
        assertEquals(Support.UNSUPPORTED, v.support)
        assertTrue(v.lineEn.contains("PowerVR"))
        assertTrue(v.lineFr.contains("PowerVR"))
        assertTrue(v.needsEn.isNotBlank())
        assertTrue(v.needsFr.isNotBlank())
    }
}
