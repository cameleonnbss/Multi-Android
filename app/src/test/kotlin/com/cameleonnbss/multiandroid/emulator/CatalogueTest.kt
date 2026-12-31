package com.cameleonnbss.multiandroid.emulator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class CatalogueTest {

    @Test
    fun localizedTextFallsBackToTheOtherLanguage() {
        val both = LocalizedText("Firmware", "Firmware logiciel")
        assertEquals("Firmware", both.get("en"))
        assertEquals("Firmware logiciel", both.get("fr"))
        assertEquals("Firmware", LocalizedText("Firmware", "").get("fr"))
        assertEquals("Firmware logiciel", LocalizedText("", "Firmware logiciel").get("en"))
    }

    @Test
    fun parsesCategoriesSourcesAndItems() {
        val json = """
            {
              "version": 2,
              "updated": "2026-12-29",
              "categories": [
                {
                  "id": "custom_roms",
                  "icon": "rom",
                  "name": {"en": "Custom ROMs", "fr": "ROM personnalisées"},
                  "description": {"en": "Official builds", "fr": "Builds officiels"},
                  "sources": [
                    {
                      "id": "lineageos",
                      "name": "LineageOS",
                      "kind": "lineage",
                      "homepage": "https://download.lineageos.org/",
                      "api": "https://download.lineageos.org/api/v2",
                      "description": {"en": "LineageOS builds", "fr": "Builds LineageOS"},
                      "devices": [
                        {"codename": "caiman", "name": "Pixel 9 Pro"},
                        {"codename": "d1", "name": "Demo", "extra": "note"}
                      ],
                      "verified": "2026-12-29"
                    },
                    {
                      "id": "aosp_gsi",
                      "name": "AOSP GSI",
                      "kind": "static",
                      "homepage": "https://developer.android.com/topic/generic-system-image/releases",
                      "description": {"en": "GSI", "fr": "GSI"},
                      "items": [
                        {
                          "name": {"en": "Android 16 GSI", "fr": "GSI Android 16"},
                          "url": "https://example.com/aosp_arm64.img",
                          "fileName": "aosp_arm64.img",
                          "size": 123456,
                          "sha256": "abc",
                          "version": "16",
                          "android": "Android 16",
                          "date": "2026-12-01",
                          "portal": false
                        },
                        {
                          "name": {"en": "Portal", "fr": "Portail"},
                          "url": "https://example.com/portal",
                          "portal": true,
                          "wip": true
                        }
                      ]
                    }
                  ]
                }
              ]
            }
        """.trimIndent()
        val cat = CatalogueStore.parse(json)
        assertEquals(2, cat.version)
        assertEquals("2026-12-29", cat.updated)
        val category = cat.category("custom_roms")
        assertNotNull(category)
        assertEquals("Custom ROMs", category!!.name.get("en"))
        assertEquals(2, category.sources.size)
        assertNull(cat.category("missing"))

        val lineage = cat.source("lineageos")
        assertNotNull(lineage)
        assertTrue(lineage!!.isDeviceSource)
        assertFalse(lineage.isReleaseSource)
        assertFalse(lineage.isStaticSource)
        assertEquals(2, lineage.devices.size)
        assertEquals("Demo", lineage.devices[1].name)
        assertEquals("note", lineage.devices[1].extra)

        val gsi = cat.source("aosp_gsi")!!
        assertTrue(gsi.isStaticSource)
        assertFalse(gsi.isDeviceSource)
        assertEquals(2, gsi.items.size)
        val item = gsi.items[0]
        assertEquals("aosp_arm64.img", item.fileName)
        assertEquals(123456L, item.size)
        assertEquals("abc", item.sha256)
        assertEquals("Android 16", item.android)
        assertFalse(item.portal)
        assertTrue(gsi.items[1].portal)
        assertTrue(gsi.items[1].wip)
        assertNull(gsi.items[1].fileName)
        assertEquals(2, cat.allSources.size)
    }

    @Test
    fun mergesExtraCatalogueAndPatchesSources() {
        val base = CatalogueStore.parse(
            """
            {
              "version": 1,
              "updated": "2026-12-01",
              "categories": [
                {
                  "id": "custom_roms",
                  "icon": "rom",
                  "name": {"en": "Custom ROMs", "fr": "ROM"},
                  "description": {"en": "Base", "fr": "Base"},
                  "sources": [
                    {
                      "id": "lineageos",
                      "name": "LineageOS",
                      "kind": "lineage",
                      "homepage": "https://download.lineageos.org/",
                      "description": {"en": "Old", "fr": "Ancien"},
                      "verified": "2026-01-01"
                    }
                  ]
                }
              ]
            }
            """.trimIndent()
        )
        val extra = CatalogueStore.parse(
            """
            {
              "version": 3,
              "updated": "2026-12-29",
              "categories": [
                {
                  "id": "patches",
                  "icon": "patch",
                  "name": {"en": "Patches", "fr": "Correctifs"},
                  "description": {"en": "Patches", "fr": "Correctifs"},
                  "sources": [
                    {
                      "id": "lineageos",
                      "name": "LineageOS (patched)",
                      "kind": "lineage",
                      "homepage": "https://download.lineageos.org/",
                      "description": {"en": "Patched", "fr": "Corrigé"},
                      "verified": "2026-12-29"
                    }
                  ]
                },
                {
                  "id": "emulator",
                  "icon": "emulator",
                  "name": {"en": "Emulator", "fr": "Émulateur"},
                  "description": {"en": "Emulator", "fr": "Émulateur"},
                  "sources": [
                    {
                      "id": "aemulator",
                      "name": "AEmulator",
                      "kind": "github_releases",
                      "homepage": "https://github.com/uxazu/AEmulator",
                      "description": {"en": "Engine", "fr": "Moteur"}
                    }
                  ]
                }
              ]
            }
            """.trimIndent()
        )

        val merged = CatalogueStore.merge(base, extra)
        assertEquals(3, merged.version)
        assertEquals("2026-12-29", merged.updated)
        assertEquals(listOf("emulator", "custom_roms"), merged.categories.map { it.id })
        assertNull(merged.category("patches"))
        val lineage = merged.source("lineageos")!!
        assertEquals("LineageOS (patched)", lineage.name)
        assertEquals("Patched", lineage.description.get("en"))
        assertEquals("2026-12-29", lineage.verified)
        assertTrue(merged.source("aemulator")!!.isReleaseSource)
    }

    @Test
    fun bundledCatalogueFilesAreValidAndHaveNoDuplicateSources() {
        val root = findRepoRoot()
        val base = CatalogueStore.parse(File(root, "app/src/main/assets/catalogue.json").readText())
        val extra = CatalogueStore.parse(File(root, "app/src/main/assets/catalogue-extra.json").readText())
        val merged = CatalogueStore.merge(base, extra)
        assertTrue(merged.categories.isNotEmpty())
        val ids = merged.allSources.map { it.second.id }
        assertEquals(ids.size, ids.toSet().size)
        val categoryIds = merged.categories.map { it.id }
        assertEquals(categoryIds.size, categoryIds.toSet().size)
        assertNotNull(merged.source("lineageos"))
        assertNotNull(merged.source("grapheneos"))
        assertNotNull(merged.source("google_pixel"))
        assertNotNull(merged.source("linux_distros"))
        assertNotNull(merged.source("harmonyos_huawei"))
        for ((_, source) in merged.allSources) {
            assertTrue("source ${source.id} has no kind", source.kind.isNotBlank())
            assertTrue("source ${source.id} has no homepage", source.homepage.startsWith("https://"))
            for (item in source.items) {
                assertTrue("item in ${source.id} has no url", item.url.startsWith("https://"))
            }
        }
    }

    private fun findRepoRoot(): File {
        var dir: File? = File(System.getProperty("user.dir")).absoluteFile
        while (dir != null) {
            if (File(dir, "app/src/main/assets/catalogue.json").isFile) return dir
            dir = dir.parentFile
        }
        error("repository root not found from ${System.getProperty("user.dir")}")
    }
}
