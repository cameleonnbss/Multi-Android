package com.cameleonnbss.multiandroid.hub

import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import android.os.Process
import android.system.Os
import android.system.OsConstants
import com.cameleonnbss.multiandroid.aemu.core.GuestImage
import com.cameleonnbss.multiandroid.aemu.core.ImageStore
import com.cameleonnbss.multiandroid.aemu.importer.Importer
import com.cameleonnbss.multiandroid.aemu.ui.VmActivity
import com.cameleonnbss.multiandroid.emulator.Catalogue
import com.cameleonnbss.multiandroid.emulator.Compat as ECompat
import com.cameleonnbss.multiandroid.emulator.DownloadCenter
import com.cameleonnbss.multiandroid.emulator.DownloadTask
import com.cameleonnbss.multiandroid.emulator.FirmwareItem
import com.cameleonnbss.multiandroid.emulator.Source
import com.cameleonnbss.multiandroid.emulator.Sources
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/** Device profile of an Android appliance run by the built-in AEmulator engine. */
data class AemuDeviceType(
    val id: String,
    val nameEn: String,
    val nameFr: String,
    val descEn: String,
    val descFr: String,
    val androidEn: String,
    val androidFr: String,
    val width: Int,
    val height: Int,
    val density: Int,
    val ramMb: Int,
    val gpu: Boolean = true,
    val lowRam: Boolean = false,
    val minFreeGb: Double = 3.0,
    val minRamGb: Double = 3.0,
) {
    fun name(fr: Boolean): String = if (fr) nameFr else nameEn
    fun desc(fr: Boolean): String = if (fr) descFr else descEn
    fun android(fr: Boolean): String = if (fr) androidFr else androidEn
}

object AemuDeviceTypes {
    val all = listOf(
        AemuDeviceType(
            "aosp_gsi", "AOSP GSI phone", "Téléphone AOSP GSI",
            "Generic arm64 Android with the official Google GSI images. 720p screen, 2 GB RAM.",
            "Android arm64 générique avec les images GSI officielles de Google. Écran 720p, 2 Go de RAM.",
            "Android 16/17 (GSI)", "Android 16/17 (GSI)",
            720, 1280, 320, 2048, true, false, 8.0, 6.0,
        ),
        AemuDeviceType(
            "sense", "HTC Sense", "HTC Sense",
            "Classic HTC Sense phone. 800x480 screen, 1 GB RAM.",
            "Téléphone HTC Sense classique. Écran 800x480, 1 Go de RAM.",
            "Android 2.3–4.4", "Android 2.3–4.4",
            480, 800, 240, 1024, true, false, 3.0, 3.0,
        ),
        AemuDeviceType(
            "touchwiz", "Samsung TouchWiz", "Samsung TouchWiz",
            "Classic Samsung Galaxy. 720p screen, 2 GB RAM.",
            "Samsung Galaxy classique. Écran 720p, 2 Go de RAM.",
            "Android 4.x", "Android 4.x",
            720, 1280, 320, 2048, true, false, 4.0, 4.0,
        ),
        AemuDeviceType(
            "miui", "Xiaomi MIUI", "Xiaomi MIUI",
            "Classic Xiaomi MIUI. 720p screen, 2 GB RAM.",
            "Xiaomi MIUI classique. Écran 720p, 2 Go de RAM.",
            "Android 4.x", "Android 4.x",
            720, 1280, 320, 2048, true, false, 4.0, 4.0,
        ),
        AemuDeviceType(
            "tablet", "Android tablet", "Tablette Android",
            "Large screen profile. 1280x800 screen, 3 GB RAM.",
            "Profil grand écran. Écran 1280x800, 3 Go de RAM.",
            "Android 4.x", "Android 4.x",
            800, 1280, 240, 3072, true, false, 4.0, 4.0,
        ),
        AemuDeviceType(
            "light", "Light phone", "Téléphone léger",
            "Software rendering and low RAM for small phones. 800x480 screen, 1 GB RAM.",
            "Rendu logiciel et peu de RAM pour petits téléphones. Écran 800x480, 1 Go de RAM.",
            "Android 4.x", "Android 4.x",
            480, 800, 240, 1024, false, true, 3.0, 3.0,
        ),
    )

    fun of(id: String): AemuDeviceType = all.firstOrNull { it.id == id } ?: all.first()

    fun defaultFor(image: GuestImage?): AemuDeviceType = when {
        image == null -> all.first()
        image.api >= 30 -> all.first()
        image.skin.contains("Sense", true) -> all.firstOrNull { it.id == "sense" } ?: all.first()
        image.skin.contains("TouchWiz", true) || image.brand.contains("samsung", true) ->
            all.firstOrNull { it.id == "touchwiz" } ?: all.first()
        image.skin.contains("MIUI", true) || image.brand.contains("xiaomi", true) ->
            all.firstOrNull { it.id == "miui" } ?: all.first()
        else -> all.firstOrNull { it.id == "touchwiz" } ?: all.first()
    }
}

/** One Android appliance created by the user: its name, device profile and imported AEmulator image. */
data class AemuProfile(
    val id: String,
    val name: String,
    val typeId: String,
    val imageId: String = "",
    val downloadId: String = "",
    val imageTitle: String = "",
    val imageFileName: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

/** Persists AEmulator appliances and mirrors images already present in the engine library. */
object AemuStore {
    private const val PREFS = "aemu_profiles_v1"
    private const val KEY = "items"
    private val lock = Any()

    fun load(c: Context): List<AemuProfile> = synchronized(lock) { read(c) }

    fun find(c: Context, id: String): AemuProfile? = load(c).firstOrNull { it.id == id }

    fun newId(): String = "p" + System.currentTimeMillis().toString(36) + (100..999).random()

    private fun read(c: Context): List<AemuProfile> {
        val raw = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "[]") ?: "[]"
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        val out = ArrayList<AemuProfile>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id")
            if (id.isBlank()) continue
            out.add(
                AemuProfile(
                    id = id,
                    name = o.optString("name").ifBlank { "Android" },
                    typeId = o.optString("typeId").ifBlank { AemuDeviceTypes.all.first().id },
                    imageId = o.optString("imageId"),
                    downloadId = o.optString("downloadId"),
                    imageTitle = o.optString("imageTitle"),
                    imageFileName = o.optString("imageFileName"),
                    createdAt = o.optLong("createdAt", 0L),
                )
            )
        }
        return out.sortedByDescending { it.createdAt }
    }

    private fun write(c: Context, list: List<AemuProfile>) {
        val arr = JSONArray()
        for (p in list) {
            arr.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("name", p.name)
                    put("typeId", p.typeId)
                    put("imageId", p.imageId)
                    put("downloadId", p.downloadId)
                    put("imageTitle", p.imageTitle)
                    put("imageFileName", p.imageFileName)
                    put("createdAt", p.createdAt)
                }
            )
        }
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, arr.toString()).apply()
    }

    fun add(c: Context, p: AemuProfile): List<AemuProfile> = synchronized(lock) {
        val list = read(c).toMutableList()
        list.add(0, p)
        write(c, list)
        list.sortedByDescending { it.createdAt }
    }

    fun update(c: Context, id: String, f: (AemuProfile) -> AemuProfile): List<AemuProfile> = synchronized(lock) {
        val list = read(c).map { if (it.id == id) f(it) else it }
        write(c, list)
        list.sortedByDescending { it.createdAt }
    }

    fun remove(c: Context, id: String): List<AemuProfile> = synchronized(lock) {
        val list = read(c).filterNot { it.id == id }
        write(c, list)
        list.sortedByDescending { it.createdAt }
    }

    /** Deletes the profile record and the AEmulator image directory that belongs to it. */
    fun delete(c: Context, p: AemuProfile): List<AemuProfile> = synchronized(lock) {
        val list = read(c).filterNot { it.id == p.id }
        write(c, list)
        if (p.imageId.isNotBlank()) runCatching { ImageStore.delete(c, p.imageId) }
        list.sortedByDescending { it.createdAt }
    }

    /**
     * Merges the engine library into the profile list: images imported from AEmulator's own library
     * become appliances, and a profile whose image disappeared loses its imageId.
     */
    fun sync(c: Context): List<AemuProfile> = synchronized(lock) {
        val stored = read(c)
        val images = runCatching { ImageStore.list(c) }.getOrDefault(emptyList())
        val byId = images.associateBy { it.id }
        var changed = false
        val cleaned = ArrayList<AemuProfile>()
        for (p in stored) {
            if (p.imageId.isNotBlank() && byId[p.imageId] == null) {
                cleaned.add(p.copy(imageId = ""))
                changed = true
            } else {
                cleaned.add(p)
            }
        }
        val used = cleaned.map { it.imageId }.filter { it.isNotBlank() }.toSet()
        for (img in images) {
            if (img.id in used) continue
            val type = AemuDeviceTypes.defaultFor(img)
            cleaned.add(
                AemuProfile(
                    id = newId(),
                    name = img.name.ifBlank { type.name(false) },
                    typeId = type.id,
                    imageId = img.id,
                    imageTitle = img.sourceName,
                    imageFileName = img.sourceName,
                    createdAt = img.createdAt,
                )
            )
            changed = true
        }
        if (changed) write(c, cleaned)
        cleaned.sortedByDescending { it.createdAt }
    }

    /** True when the profile has an imported engine image that still exists. */
    fun hasImage(c: Context, p: AemuProfile): Boolean =
        p.imageId.isNotBlank() && runCatching { ImageStore.get(c, p.imageId) != null }.getOrDefault(false)

    fun usedBytes(c: Context): Long =
        runCatching { ImageStore.du(ImageStore.imagesDir(c)) }.getOrDefault(0L)

    fun freeBytes(c: Context): Long = c.filesDir.usableSpace
}

/** Compatibility of the Android module, its device profiles and its images with this phone. */
object AemuCompat {
    private fun verdict(s: Support, fr: String, en: String, needsFr: String, needsEn: String): Verdict {
        val label = when (s) {
            Support.WORKS -> "Compatible"
            Support.MAY_WORK -> "Peut fonctionner"
            Support.UNSUPPORTED -> "Incompatible"
        }
        return Verdict(s, label, fr, en, needsFr, needsEn)
    }

    private fun gpuLabel(p: Phone): String = p.gpu.ifBlank { p.kind }

    fun device(type: AemuDeviceType, p: Phone): Verdict {
        val needsFr = "Android 12+, arm64, GPU Adreno ou Mali/Immortalis, ${type.minFreeGb.toInt()} Go libres, ${type.minRamGb.toInt()} Go de RAM. AEmulator (GPL-3.0) est intégré dans l'APK."
        val needsEn = "Android 12+, arm64, Adreno or Mali/Immortalis GPU, ${type.minFreeGb.toInt()} GB free, ${type.minRamGb.toInt()} GB RAM. AEmulator (GPL-3.0) is built into the APK."
        return when {
            !p.arm64 -> verdict(
                Support.UNSUPPORTED,
                "arm64 requis : ce téléphone n'est pas arm64.",
                "arm64 required: this phone is not arm64.",
                needsFr, needsEn,
            )
            p.sdk < 31 -> verdict(
                Support.UNSUPPORTED,
                "Android 12 requis.",
                "Android 12 required.",
                needsFr, needsEn,
            )
            p.kind !in listOf("adreno", "mali") -> verdict(
                Support.UNSUPPORTED,
                "GPU ${gpuLabel(p)} non pris en charge (Adreno ou Mali/Immortalis requis).",
                "GPU ${gpuLabel(p)} not supported (Adreno or Mali/Immortalis required).",
                needsFr, needsEn,
            )
            p.ramGb < type.minRamGb -> verdict(
                Support.UNSUPPORTED,
                "Mémoire insuffisante : %.1f Go de RAM, ${type.minRamGb.toInt()} Go requis.".format(p.ramGb),
                "Not enough memory: %.1f GB RAM, ${type.minRamGb.toInt()} GB required.".format(p.ramGb),
                needsFr, needsEn,
            )
            p.freeGb < type.minFreeGb -> verdict(
                Support.UNSUPPORTED,
                "Espace libre insuffisant : %.1f Go libres, ${type.minFreeGb.toInt()} Go requis.".format(p.freeGb),
                "Not enough free space: %.1f GB free, ${type.minFreeGb.toInt()} GB required.".format(p.freeGb),
                needsFr, needsEn,
            )
            else -> verdict(
                Support.WORKS,
                "Compatible : puce arm64, GPU ${gpuLabel(p)}, %.1f Go libres.".format(p.freeGb),
                "Compatible: arm64 chip, GPU ${gpuLabel(p)}, %.1f GB free.".format(p.freeGb),
                needsFr, needsEn,
            )
        }
    }

    fun image(item: FirmwareItem, type: AemuDeviceType, p: Phone): Verdict {
        val base = device(type, p)
        if (base.support == Support.UNSUPPORTED) return base
        val use = ECompat.aemuUse(item.fileName)
        if (!use.usable) {
            return verdict(
                Support.UNSUPPORTED,
                "Image non prise en charge par AEmulator.",
                "Image not supported by AEmulator.",
                "AEmulator ouvre les ZIP recovery, Odin tar.md5, images d'usine ou GSI/system.img.",
                "AEmulator opens recovery ZIP, Odin tar.md5, factory images or GSI/system.img.",
            )
        }
        val size = item.size ?: 0L
        if (size > 0) {
            val free = (p.freeGb * 1_000_000_000L).toLong()
            if (free in 1 until (size + 512_000_000L)) {
                return verdict(
                    Support.UNSUPPORTED,
                    "Pas assez d'espace pour cette image.",
                    "Not enough space for this image.",
                    "Libérez de l'espace puis réessayez.",
                    "Free some space, then try again.",
                )
            }
        }
        return base
    }
}

/** Official images shown on the AEmulator page (direct files from the Android catalogue). */
object AemuImages {
    fun official(catalogue: Catalogue, lang: String): List<Pair<Source, FirmwareItem>> {
        val out = ArrayList<Pair<Source, FirmwareItem>>()
        for ((_, source) in catalogue.allSources) {
            if (!source.isStaticSource) continue
            for (it in source.items) {
                val fileName = it.fileName ?: continue
                if (it.portal || it.wip) continue
                if (!ECompat.aemuUse(fileName).usable) continue
                out.add(
                    source to FirmwareItem(
                        id = Sources.stableId(it.url),
                        title = it.name.get(lang),
                        sourceId = source.id,
                        sourceName = source.name,
                        fileName = fileName,
                        url = it.url,
                        size = it.size,
                        version = it.version,
                        android = it.android,
                        date = it.date,
                        sha256 = it.sha256,
                        notes = it.notes?.get(lang),
                        portalOnly = false,
                        pageUrl = source.homepage,
                    )
                )
            }
        }
        return out
    }
}

/** Live state of the AEmulator VM process that runs inside the app's :vm process. */
object AemuRuntime {
    enum class Phase { STOPPED, STARTING, BOOTING, RUNNING }

    private const val PREF = "aemu_runtime_v1"
    private const val KEY_RUNNING = "running_image"

    private fun prefs(c: Context) = c.getSharedPreferences(PREF, Context.MODE_PRIVATE)
    private fun remember(c: Context, imageId: String) { prefs(c).edit().putString(KEY_RUNNING, imageId).apply() }
    private fun clear(c: Context) { prefs(c).edit().remove(KEY_RUNNING).apply() }

    private fun ownPid(): Int = Process.myPid()

    private fun pids(): List<Int> = runCatching {
        File("/proc").listFiles()?.mapNotNull { it.name.toIntOrNull() } ?: emptyList()
    }.getOrDefault(emptyList())

    private fun readProc(pid: Int, name: String): String = runCatching {
        val f = File("/proc/$pid/$name")
        if (!f.canRead()) "" else String(f.readBytes(), Charsets.ISO_8859_1).replace('\u0000', ' ')
    }.getOrDefault("")

    private fun vmPid(c: Context): Int? {
        val am = runCatching { c.getSystemService(ActivityManager::class.java) }.getOrNull()
        val procs = runCatching { am?.runningAppProcesses }.getOrNull().orEmpty()
        procs.firstOrNull { it.processName == c.packageName + ":vm" }?.let { return it.pid }
        val tag = c.packageName + ":vm"
        for (pid in pids()) {
            if (pid == ownPid()) continue
            if (readProc(pid, "cmdline").trim().startsWith(tag)) return pid
        }
        return null
    }

    private fun servicePids(c: Context): List<Int> {
        val tags = listOf(c.packageName + ":vm", c.packageName + ":binder", c.packageName + ":gl")
        val out = LinkedHashSet<Int>()
        val am = runCatching { c.getSystemService(ActivityManager::class.java) }.getOrNull()
        runCatching { am?.runningAppProcesses }.getOrNull().orEmpty().forEach {
            if (it.processName in tags) out.add(it.pid)
        }
        for (pid in pids()) {
            if (pid == ownPid() || pid in out) continue
            val cmd = readProc(pid, "cmdline").trim()
            if (tags.any { cmd.startsWith(it) }) out.add(pid)
        }
        return out.toList()
    }

    /** The AEmulator image currently running, or null when no VM process is alive. */
    fun runningImage(c: Context): String? {
        if (vmPid(c) == null) return null
        val root = File(c.filesDir, "images").absolutePath
        for (pid in pids()) {
            if (pid == ownPid()) continue
            val text = readProc(pid, "cmdline") + " " + readProc(pid, "environ")
            val idx = text.indexOf(root + "/")
            if (idx < 0) continue
            val rest = text.substring(idx + root.length + 1)
            val id = rest.takeWhile { it != '/' && it != ' ' && it != '\u0000' && it != '"' }
            if (id.isNotBlank()) return id
        }
        val remembered = prefs(c).getString(KEY_RUNNING, null)
        if (!remembered.isNullOrBlank()) return remembered
        return null
    }

    fun phase(c: Context, imageId: String): Phase {
        if (vmPid(c) == null) return Phase.STOPPED
        if (runningImage(c) != imageId) return Phase.STARTING
        val log = File(c.filesDir, "images/$imageId/run/aemu.log")
        val text = runCatching { if (log.isFile) log.readText().takeLast(40_000) else "" }.getOrDefault("")
        val bootedAt = text.lastIndexOf("★ system booted")
        val stoppedAt = text.lastIndexOf("stopping system")
        val startedAt = text.lastIndexOf("image \"")
        return if (bootedAt >= 0 && bootedAt > stoppedAt && bootedAt > startedAt) Phase.RUNNING else Phase.BOOTING
    }

    /** Starts an imported AEmulator image in the app's :vm process. */
    fun start(c: Context, imageId: String) {
        remember(c, imageId)
        VmActivity.start(c, imageId)
    }

    /** Stops the AEmulator VM and its guest processes (the engine runs them in :vm, :binder and :gl). */
    suspend fun stop(c: Context): Boolean = withContext(Dispatchers.IO) {
        val id = runningImage(c)
        val targets = LinkedHashSet<Int>()
        targets.addAll(servicePids(c))
        if (id != null) {
            val root = File(c.filesDir, "images/$id").absolutePath
            for (pid in pids()) {
                if (pid == ownPid()) continue
                val text = readProc(pid, "cmdline") + " " + readProc(pid, "environ")
                if (text.contains(root)) targets.add(pid)
            }
        }
        for (pid in targets) {
            if (pid == ownPid()) continue
            runCatching { Os.kill(pid, OsConstants.SIGKILL) }
        }
        var waited = 0
        while (waited < 1500) {
            if (vmPid(c) == null) break
            Thread.sleep(100)
            waited += 100
        }
        val stopped = vmPid(c) == null
        if (stopped) clear(c)
        stopped
    }
}

data class AemuImportState(
    val active: Boolean = false,
    val profileId: String = "",
    val sourceKey: String = "",
    val progress: Float = -1f,
    val step: String = "",
    val error: String = "",
    val cancelled: Boolean = false,
)

/** Imports an image into AEmulator on a background scope, with progress and cancellation. */
object AemuImports {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _states = MutableStateFlow<Map<String, AemuImportState>>(emptyMap())
    val states: StateFlow<Map<String, AemuImportState>> = _states
    private val importers = ConcurrentHashMap<String, Importer>()

    private fun put(profileId: String, s: AemuImportState) {
        _states.update { it + (profileId to s) }
    }

    fun isActive(profileId: String): Boolean = _states.value[profileId]?.active == true

    fun cancel(profileId: String) {
        importers[profileId]?.cancelled = true
    }

    fun clearState(profileId: String) {
        _states.update { it - profileId }
    }

    /** Imports the saved file of a finished download and removes the downloaded archive afterwards. */
    fun startSaved(c: Context, profile: AemuProfile, task: DownloadTask) {
        val saved = task.savedUri ?: return
        val app = c.applicationContext
        start(
            app = app,
            profile = profile,
            uri = Uri.parse(saved),
            name = task.fileName.ifBlank { profile.imageFileName.ifBlank { "firmware" } },
            sourceKey = task.id,
            cleanup = {
                runCatching {
                    val u = Uri.parse(saved)
                    if (u.scheme == "content") app.contentResolver.delete(u, null, null)
                }
                val label = task.savedLabel
                if (!label.isNullOrBlank() && label.startsWith("/")) runCatching { File(label).delete() }
            },
        )
    }

    /** Imports a file chosen by the user from the phone. */
    fun startLocal(c: Context, profile: AemuProfile, uri: Uri, name: String) {
        start(
            app = c.applicationContext,
            profile = profile,
            uri = uri,
            name = name,
            sourceKey = "local-" + System.currentTimeMillis().toString(36),
            cleanup = {},
        )
    }

    private fun start(
        app: Context,
        profile: AemuProfile,
        uri: Uri,
        name: String,
        sourceKey: String,
        cleanup: () -> Unit,
    ) {
        if (isActive(profile.id)) return
        val initial = AemuImportState(active = true, profileId = profile.id, sourceKey = sourceKey)
        put(profile.id, initial)
        scope.launch {
            var lastStep = ""
            var lastP = -2f
            var lastUi = 0L
            val res = runCatching {
                val imp = Importer(
                    app,
                    { step, p ->
                        val now = System.currentTimeMillis()
                        if (step != lastStep || (p >= 0f && p - lastP >= 0.01f) || now - lastUi > 500) {
                            lastStep = step
                            lastP = p
                            lastUi = now
                            put(profile.id, initial.copy(progress = p, step = step))
                        }
                    },
                    { _ -> },
                )
                importers[profile.id] = imp
                imp.import(uri, name)
            }
            importers.remove(profile.id)
            res.onSuccess { img ->
                val type = AemuDeviceTypes.of(profile.typeId)
                val settings = img.settings.copy(
                    width = type.width,
                    height = type.height,
                    density = type.density,
                    ramMb = type.ramMb,
                    gpu = type.gpu,
                    lowRam = type.lowRam,
                    showNavBar = true,
                    netProxy = true,
                    keepScreenOn = true,
                )
                runCatching {
                    ImageStore.update(app, img.id) {
                        it.copy(name = profile.name.ifBlank { it.name }, settings = settings)
                    }
                }
                val current = AemuStore.find(app, profile.id)
                if (current == null) {
                    runCatching { ImageStore.delete(app, img.id) }
                    clearState(profile.id)
                } else {
                    AemuStore.update(app, profile.id) {
                        it.copy(imageId = img.id, downloadId = "", imageTitle = name, imageFileName = name)
                    }
                    runCatching { cleanup() }
                    put(
                        profile.id,
                        AemuImportState(
                            active = false,
                            profileId = profile.id,
                            sourceKey = sourceKey,
                            progress = 1f,
                            step = "Done",
                        ),
                    )
                }
            }
            res.onFailure { t ->
                val msg = t.message ?: t.javaClass.simpleName
                val cancelled = msg.contains("cancel", ignoreCase = true)
                put(
                    profile.id,
                    AemuImportState(
                        active = false,
                        profileId = profile.id,
                        sourceKey = sourceKey,
                        error = if (cancelled) "" else msg.take(160),
                        cancelled = cancelled,
                    ),
                )
            }
        }
    }
}

/** Short erase helper for a failed download record. */
fun clearAemuTask(id: String) {
    runCatching { DownloadCenter.remove(id) }
}
