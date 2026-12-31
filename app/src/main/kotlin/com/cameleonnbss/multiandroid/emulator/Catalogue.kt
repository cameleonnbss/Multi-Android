package com.cameleonnbss.multiandroid.emulator

import com.cameleonnbss.multiandroid.R

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class LocalizedText(val en: String = "", val fr: String = "") {
    fun get(lang: String): String = if (lang == "fr") fr.ifBlank { en } else en.ifBlank { fr }
}

data class PortalItem(
    val name: LocalizedText,
    val url: String,
    val instructions: LocalizedText? = null,
    val note: LocalizedText? = null,
    val fileName: String? = null,
    val size: Long? = null,
    val sha256: String? = null,
    val version: String? = null,
    val android: String? = null,
    val date: String? = null,
    val notes: LocalizedText? = null,
    val portal: Boolean = false,
    val wip: Boolean = false
)

data class DeviceEntry(val codename: String, val name: String, val extra: String = "")

data class Source(
    val id: String,
    val name: String,
    val kind: String,
    val description: LocalizedText,
    val homepage: String,
    val api: String? = null,
    val repo: String? = null,
    val branch: String? = null,
    val devicesPage: String? = null,
    val packageName: String? = null,
    val assetFilter: String? = null,
    val requirements: LocalizedText? = null,
    val note: LocalizedText? = null,
    val verified: String? = null,
    val devices: List<DeviceEntry> = emptyList(),
    val items: List<PortalItem> = emptyList()
) {
    val isDeviceSource: Boolean get() = kind == "lineage" || kind == "evox" || kind == "eos" || kind == "graphene" || kind == "crdroid"
    val isReleaseSource: Boolean get() = kind == "github_releases" || kind == "fdroid"
    val isStaticSource: Boolean get() = !isDeviceSource && !isReleaseSource
}

data class Category(
    val id: String,
    val icon: String,
    val name: LocalizedText,
    val description: LocalizedText,
    val sources: List<Source>
)

data class Catalogue(
    val version: Int,
    val updated: String,
    val categories: List<Category>
) {
    val allSources: List<Pair<Category, Source>>
        get() = categories.flatMap { c -> c.sources.map { c to it } }

    fun category(id: String): Category? = categories.firstOrNull { it.id == id }

    fun source(id: String): Source? = allSources.firstOrNull { it.second.id == id }?.second
}

data class FirmwareItem(
    val id: String,
    val title: String,
    val sourceId: String,
    val sourceName: String,
    val fileName: String?,
    val url: String,
    val size: Long?,
    val version: String?,
    val android: String?,
    val date: String?,
    val sha256: String?,
    val notes: String? = null,
    val portalOnly: Boolean = false,
    val pageUrl: String? = null
)

object CatalogueStore {
    private const val ASSET_NAME = "catalogue.json"
    private const val EXTRA_NAME = "catalogue-extra.json"
    private const val CACHE_NAME = "catalogue-cache.json"
    private const val PREF = "catalogue"

    // Remote refresh: the asset file in the repository on main.
    const val REMOTE_URL =
        "https://raw.githubusercontent.com/cameleonnbss/Multi-Android/main/app/src/main/assets/catalogue.json"

    /** Empty catalogue used when neither the cache nor the bundled assets can be read. */
    fun empty(): Catalogue = Catalogue(0, "", emptyList())

    /** Never throws: a bad cache or asset falls back to the bundled catalogue, then to empty. */
    fun load(ctx: Context): Catalogue = try {
        val cache = File(ctx.filesDir, CACHE_NAME)
        if (cache.exists()) {
            try {
                merge(parse(cache.readText(Charsets.UTF_8)), extra(ctx))
            } catch (_: Throwable) {
                bundled(ctx)
            }
        } else {
            bundled(ctx)
        }
    } catch (_: Throwable) {
        empty()
    }

    fun bundled(ctx: Context): Catalogue = try { merge(parse(bundledText(ctx)), extra(ctx)) } catch (_: Throwable) { empty() }

    private fun bundledText(ctx: Context): String =
        ctx.assets.open(ASSET_NAME).bufferedReader(Charsets.UTF_8).use { it.readText() }

    fun refresh(ctx: Context): Catalogue {
        val text = Http.getText(REMOTE_URL)
        val parsed = merge(parse(text), extra(ctx))
        File(ctx.filesDir, CACHE_NAME).writeText(text, Charsets.UTF_8)
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
            .putLong("refreshed_at", System.currentTimeMillis()).apply()
        return parsed
    }

    fun lastRefreshed(ctx: Context): Long =
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).getLong("refreshed_at", 0L)

    // ---------- bundled extras (AEmulator category, Windows complete row, notes) ----------

    fun extra(ctx: Context): Catalogue? = try {
        val text = ctx.assets.open(EXTRA_NAME).bufferedReader(Charsets.UTF_8).use { it.readText() }
        parse(text)
    } catch (_: Throwable) {
        null
    }

    /**
     * Merges catalogue-extra.json into a parsed catalogue. Extra categories replace or get
     * inserted (the "emulator" category goes first, others last). Extra sources with an
     * existing id patch that source; new sources are added to their category. The category
     * id "patches" is never shown: its sources only patch entries in other categories.
     */
    fun merge(base: Catalogue, extra: Catalogue?): Catalogue {
        if (extra == null) return base
        val cats = base.categories.toMutableList()
        for (ec in extra.categories) {
            if (ec.id == "patches") continue
            val idx = cats.indexOfFirst { it.id == ec.id }
            if (idx >= 0) {
                val bc = cats[idx]
                val sources = bc.sources.toMutableList()
                for (es in ec.sources) {
                    val si = sources.indexOfFirst { it.id == es.id }
                    if (si >= 0) sources[si] = mergeSource(sources[si], es) else sources.add(es)
                }
                cats[idx] = bc.copy(
                    name = if (ec.name.en.isNotBlank() || ec.name.fr.isNotBlank()) ec.name else bc.name,
                    description = if (ec.description.en.isNotBlank() || ec.description.fr.isNotBlank()) ec.description else bc.description,
                    sources = sources
                )
            } else if (ec.id == "emulator") {
                cats.add(0, ec)
            } else {
                cats.add(ec)
            }
        }
        val extraSources = extra.allSources.map { it.second }
        val result = cats.map { c ->
            c.copy(sources = c.sources.map { s ->
                val es = extraSources.firstOrNull { it.id == s.id }
                if (es != null) mergeSource(s, es) else s
            })
        }
        return base.copy(
            version = maxOf(base.version, extra.version),
            updated = extra.updated.ifBlank { base.updated },
            categories = result
        )
    }

    private fun mergeSource(base: Source, extra: Source): Source = base.copy(
        name = extra.name.ifBlank { base.name },
        description = if (extra.description.en.isNotBlank() || extra.description.fr.isNotBlank()) extra.description else base.description,
        requirements = extra.requirements?.takeIf { it.en.isNotBlank() || it.fr.isNotBlank() } ?: base.requirements,
        note = extra.note?.takeIf { it.en.isNotBlank() || it.fr.isNotBlank() } ?: base.note,
        verified = extra.verified ?: base.verified
    )

    fun parse(json: String): Catalogue {
        val root = JSONObject(json)
        val cats = root.optJSONArray("categories") ?: JSONArray()
        val out = ArrayList<Category>(cats.length())
        for (i in 0 until cats.length()) {
            val c = cats.getJSONObject(i)
            val srcArr = c.optJSONArray("sources") ?: JSONArray()
            val sources = ArrayList<Source>(srcArr.length())
            for (j in 0 until srcArr.length()) {
                sources.add(parseSource(srcArr.getJSONObject(j)))
            }
            out.add(
                Category(
                    id = c.optString("id"),
                    icon = c.optString("icon"),
                    name = parseText(c.optJSONObject("name")),
                    description = parseText(c.optJSONObject("description")),
                    sources = sources
                )
            )
        }
        return Catalogue(root.optInt("version", 1), root.optString("updated"), out)
    }

    private fun parseText(o: JSONObject?): LocalizedText {
        if (o == null) return LocalizedText()
        return LocalizedText(o.optString("en"), o.optString("fr"))
    }

    private fun parseSource(o: JSONObject): Source {
        val devices = ArrayList<DeviceEntry>()
        o.optJSONArray("devices")?.let { arr ->
            for (i in 0 until arr.length()) {
                val d = arr.getJSONObject(i)
                devices.add(
                    DeviceEntry(
                        codename = d.optString("codename"),
                        name = d.optString("name"),
                        extra = d.optString("extra")
                    )
                )
            }
        }
        val items = ArrayList<PortalItem>()
        o.optJSONArray("items")?.let { arr ->
            for (i in 0 until arr.length()) {
                val it = arr.getJSONObject(i)
                items.add(
                    PortalItem(
                        name = parseText(it.optJSONObject("name")),
                        url = it.optString("url"),
                        instructions = it.optJSONObject("instructions")?.let { x -> parseText(x) },
                        note = it.optJSONObject("note")?.let { x -> parseText(x) },
                        fileName = it.optString("fileName").ifBlank { null },
                        size = if (it.has("size") && !it.isNull("size")) it.optLong("size") else null,
                        sha256 = it.optString("sha256").ifBlank { null },
                        version = it.optString("version").ifBlank { null },
                        android = it.optString("android").ifBlank { null },
                        date = it.optString("date").ifBlank { null },
                        notes = it.optJSONObject("notes")?.let { x -> parseText(x) },
                        portal = it.optBoolean("portal", false),
                        wip = it.optBoolean("wip", false)
                    )
                )
            }
        }
        return Source(
            id = o.optString("id"),
            name = o.optString("name"),
            kind = o.optString("kind"),
            description = parseText(o.optJSONObject("description")),
            homepage = o.optString("homepage"),
            api = o.optString("api").ifBlank { null },
            repo = o.optString("repo").ifBlank { null },
            branch = o.optString("branch").ifBlank { null },
            devicesPage = o.optString("devicesPage").ifBlank { null },
            packageName = o.optString("packageName").ifBlank { null },
            assetFilter = o.optString("assetFilter").ifBlank { null },
            requirements = o.optJSONObject("requirements")?.let { parseText(it) },
            note = o.optJSONObject("note")?.let { parseText(it) },
            verified = o.optString("verified").ifBlank { null },
            devices = devices,
            items = items
        )
    }
}
