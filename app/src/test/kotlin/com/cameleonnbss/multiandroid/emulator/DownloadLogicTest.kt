package com.cameleonnbss.multiandroid.emulator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class DownloadLogicTest {

    @Before
    fun clearTasks() {
        DownloadCenter.tasks.value = emptyList()
    }

    @Test
    fun sanitizeFileNameRemovesPathsAndTraversal() {
        assertEquals("firmware.bin", sanitizeFileName(""))
        assertEquals("firmware.bin", sanitizeFileName("   "))
        assertEquals("firmware.bin", sanitizeFileName(".."))
        assertEquals("firmware.bin", sanitizeFileName("."))
        assertEquals("firmware.bin", sanitizeFileName("..."))
        assertEquals("evil.zip", sanitizeFileName("../../evil.zip"))
        assertEquals("evil.zip", sanitizeFileName("C:\\temp\\evil.zip"))
        assertEquals("c_d.zip", sanitizeFileName("a/b\\c?d.zip"))
        assertEquals("lineage-22.0-caiman.zip", sanitizeFileName("lineage-22.0-caiman.zip"))
        assertEquals("a_b_c(1)+-.img", sanitizeFileName("a b_c(1)+-.img"))
        assertEquals("hidden", sanitizeFileName(".hidden"))
        val long = "x".repeat(300) + ".zip"
        val cleaned = sanitizeFileName(long)
        assertTrue(cleaned.length <= 180)
        assertTrue(cleaned.endsWith(".zip"))
    }

    @Test
    fun formatsSizes() {
        assertEquals("—", formatBytes(null))
        assertEquals("—", formatBytes(-1))
        assertEquals("0 B", formatBytes(0))
        assertEquals("1023 B", formatBytes(1023))
        assertEquals("1.0 KB", formatBytes(1024))
        assertEquals("1.5 KB", formatBytes(1536))
        assertEquals("1.0 MB", formatBytes(1024L * 1024))
        assertEquals("1.00 GB", formatBytes(1024L * 1024 * 1024))
        assertEquals("2.50 GB", formatBytes((2.5 * 1024 * 1024 * 1024).toLong()))
    }

    @Test
    fun computesProgressPercent() {
        assertEquals(0, progressPercent(0, 0))
        assertEquals(0, progressPercent(10, -1))
        assertEquals(0, progressPercent(0, 100))
        assertEquals(50, progressPercent(50, 100))
        assertEquals(100, progressPercent(100, 100))
        assertEquals(100, progressPercent(150, 100))
        assertEquals(0, progressPercent(-10, 100))
        assertEquals(33, progressPercent(1, 3))
    }

    @Test
    fun mapsAndroidApiLevels() {
        assertEquals("Android 17 (API 37)", Sources.mapSdk(37))
        assertEquals("Android 16 (API 36)", Sources.mapSdk(36))
        assertEquals("Android 15 (API 35)", Sources.mapSdk(35))
        assertEquals("Android 12 (API 31)", Sources.mapSdk(31))
        assertEquals("Android 12 (API 32)", Sources.mapSdk(32))
        assertEquals("Android 11 (API 30)", Sources.mapSdk(30))
        assertEquals("Android 8.0 (API 26)", Sources.mapSdk(26))
        assertEquals("API 99", Sources.mapSdk(99))
        assertNull(Sources.mapSdk(null))
        assertNull(Sources.mapSdk(0))
    }

    @Test
    fun buildsStableIds() {
        val a = Sources.stableId("https://example.com/firmware.zip")
        val b = Sources.stableId("https://example.com/firmware.zip")
        val c = Sources.stableId("https://example.com/other.zip")
        assertEquals(a, b)
        assertNotEquals(a, c)
        assertEquals(16, a.length)
        assertTrue(a.matches(Regex("[0-9a-f]{16}")))
    }

    @Test
    fun downloadCenterUpsertsUpdatesAndRemovesTasks() {
        val task = DownloadTask(
            id = "id1",
            title = "Firmware",
            url = "https://example.com/fw.zip",
            fileName = "fw.zip",
            sha256 = null,
            sourceName = "Test",
        )
        DownloadCenter.upsert(task)
        assertEquals(task, DownloadCenter.get("id1"))
        assertNull(DownloadCenter.get("missing"))

        DownloadCenter.upsert(task.copy(id = "id2", title = "Second"))
        assertEquals(2, DownloadCenter.tasks.value.size)
        assertEquals("Second", DownloadCenter.tasks.value.first().title)

        DownloadCenter.update("id1") { it.copy(status = TaskStatus.PAUSED, downloadedBytes = 42) }
        val updated = DownloadCenter.get("id1")!!
        assertEquals(TaskStatus.PAUSED, updated.status)
        assertEquals(42L, updated.downloadedBytes)

        DownloadCenter.upsert(updated.copy(status = TaskStatus.RUNNING))
        assertEquals(2, DownloadCenter.tasks.value.size)
        assertEquals(TaskStatus.RUNNING, DownloadCenter.get("id1")!!.status)

        DownloadCenter.remove("id1")
        assertNull(DownloadCenter.get("id1"))
        assertEquals(listOf("id2"), DownloadCenter.tasks.value.map { it.id })
    }

    @Test
    fun taskStatusCoversTheWholeDownloadLifecycle() {
        assertEquals(
            listOf("QUEUED", "RUNNING", "PAUSED", "VERIFYING", "SAVING", "DONE", "FAILED", "CANCELED"),
            TaskStatus.entries.map { it.name },
        )
    }
}
