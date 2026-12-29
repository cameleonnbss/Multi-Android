package com.cameleonnbss.multiandroid.emulator

import com.cameleonnbss.multiandroid.R

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object Http {
    const val UA =
        "Mozilla/5.0 (Linux; Android 16; Pixel 9) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Mobile Safari/537.36"

    fun open(url: String, headers: Map<String, String> = emptyMap(), timeoutMs: Int = 25000): HttpURLConnection {
        var current = url
        var redirects = 0
        while (true) {
            val conn = (URL(current).openConnection() as HttpURLConnection)
            conn.connectTimeout = timeoutMs
            conn.readTimeout = timeoutMs
            conn.instanceFollowRedirects = false
            conn.setRequestProperty("User-Agent", UA)
            conn.setRequestProperty("Accept", "*/*")
            for ((k, v) in headers) conn.setRequestProperty(k, v)
            val code = conn.responseCode
            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                val loc = conn.getHeaderField("Location")
                conn.disconnect()
                if (loc.isNullOrBlank() || redirects >= 6) return conn
                current = if (loc.startsWith("http://") || loc.startsWith("https://")) loc else URL(URL(current), loc).toString()
                redirects++
                continue
            }
            return conn
        }
    }

    fun getText(url: String, headers: Map<String, String> = emptyMap()): String {
        val conn = open(url, headers)
        try {
            val code = conn.responseCode
            if (code !in 200..299) throw RuntimeException("HTTP $code")
            return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    /** Size of a remote file when the server tells it. Null when unknown. */
    fun remoteSize(url: String): Long? {
        try {
            val conn = (URL(url).openConnection() as HttpURLConnection)
            conn.connectTimeout = 15000
            conn.readTimeout = 15000
            conn.requestMethod = "HEAD"
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("User-Agent", UA)
            val code = conn.responseCode
            val len = conn.contentLengthLong
            conn.disconnect()
            if (code in 200..299 && len > 0) return len
        } catch (_: Exception) {
            // ignore: size stays unknown
        }
        return null
    }
}

object Sources {
    private val cache = HashMap<String, String>()

    // ---------- helpers ----------

    fun mapSdk(sdk: Int?): String? {
        if (sdk == null || sdk <= 0) return null
        val name = when (sdk) {
            37 -> "17"
            36 -> "16"
            35 -> "15"
            34 -> "14"
            33 -> "13"
            32, 31 -> "12"
            30 -> "11"
            29 -> "10"
            28 -> "9"
            27 -> "8.1"
            26 -> "8.0"
            else -> null
        }
        return if (name != null) "Android $name (API $sdk)" else "API $sdk"
    }

    private fun dateFromEpoch(sec: Long): String? {
        if (sec <= 0) return null
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date(sec * 1000))
    }

    private fun safeName(url: String): String? {
        val path = url.substringBefore('?').substringBefore('#')
        val name = path.substringAfterLast('/').trim()
        if (name.isEmpty() || !name.contains('.')) return null
        return name
    }

    fun stableId(url: String): String {
        val md = MessageDigest.getInstance("MD5")
        val bytes = md.digest(url.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }.substring(0, 16)
    }

    // ---------- device lists ----------

    fun listDevices(src: Source): List<DeviceEntry> {
        return when (src.kind) {
            "lineage" -> fetchLineageDevices(src)
            "evox" -> src.devices
            "eos" -> fetchEosDevices(src)
            "graphene" -> parseGraphene(src).map { it.first }
            "crdroid" -> fetchCrDroidDevices(src)
            else -> emptyList()
        }
    }

    private fun fetchLineageDevices(src: Source): List<DeviceEntry> {
        val url = src.devicesPage ?: "https://wiki.lineageos.org/devices/"
        val html = Http.getText(url)
        val re = Regex(
            "data-codename=\"([^\"]+)\"[^>]*>.*?<span class=\"devicename\">([^<]+)</span>",
            RegexOption.DOT_MATCHES_ALL
        )
        val seen = HashMap<String, String>()
        for (m in re.findAll(html)) {
            val codename = m.groupValues[1].trim()
            val name = m.groupValues[2].trim()
            if (!Regex("[a-z0-9_]+").matches(codename) || codename == name || codename.length < 2) continue
            if (!seen.containsKey(codename)) seen[codename] = name
        }
        // the wiki can list several variants: one entry per codename is enough
        return seen.map { DeviceEntry(it.key, it.value) }.sortedBy { it.name.lowercase() }
    }

    private fun fetchEosDevices(src: Source): List<DeviceEntry> {
        val base = (src.api ?: "https://images.ecloud.global/api/v2").trimEnd('/')
        val out = ArrayList<DeviceEntry>()
        var page = 1
        while (page <= 8) {
            val text = Http.getText("$base/devices?page_size=100&page=$page", mapOf("Accept" to "application/json"))
            val root = JSONObject(text)
            val results = root.optJSONArray("results") ?: break
            for (i in 0 until results.length()) {
                val d = results.getJSONObject(i)
                val device = d.optString("device")
                if (device.isBlank()) continue
                val channels = d.optJSONArray("channels")
                var extra = ""
                if (channels != null && channels.length() > 0) {
                    val ch = channels.getJSONObject(0)
                    val latest = ch.optJSONObject("latest")
                    val ver = latest?.optString("version").orEmpty()
                    val date = latest?.optString("date").orEmpty()
                    extra = listOf(ver, ch.optString("type"), date).filter { it.isNotBlank() }.joinToString(" · ")
                }
                out.add(DeviceEntry(device, device, extra))
            }
            val next = if (root.isNull("next")) null else root.optString("next").ifBlank { null }
            if (next == null) break
            page++
        }
        return out.sortedBy { it.codename }
    }

    private fun fetchCrDroidDevices(src: Source): List<DeviceEntry> {
        val base = (src.api ?: "https://crdroid.net").trimEnd('/')
        val html = Http.getText("$base/devices")
        val cardStart = Regex("<div class='card border-secondary shadow' id='([^']+)'>")
        val starts = cardStart.findAll(html).toList()
        val out = ArrayList<DeviceEntry>()
        for ((index, m) in starts.withIndex()) {
            val codename = m.groupValues[1]
            val from = m.range.first
            val to = if (index + 1 < starts.size) starts[index + 1].range.first else minOf(html.length, from + 4000)
            val block = html.substring(from, to)
            val name = Regex("<h5 class='card-text devicename'>([^<]+)</h5>").find(block)?.groupValues?.get(1)?.trim() ?: codename
            val versions = Regex("href='([A-Za-z0-9_\\-]+/\\d+)'>([^<]+)</a>").findAll(block)
                .map { it.groupValues[1] + "|" + it.groupValues[2].trim() }.toList()
            out.add(DeviceEntry(codename, name, versions.joinToString("\n")))
        }
        // some landing blocks are not devices: keep cards that have a download dropdown
        return out.filter { it.extra.isNotBlank() }.sortedBy { it.name.lowercase() }
    }

    // ---------- graphene ----------

    private data class GrapheneRelease(val label: String, val url: String, val version: String)

    private fun parseGraphene(src: Source): List<Pair<DeviceEntry, List<GrapheneRelease>>> {
        val url = src.api ?: "https://grapheneos.org/releases"
        val html = synchronized(cache) { cache.getOrPut("graphene") { Http.getText(url) } }
        val sectionRe = Regex("<section id=([a-z0-9_]+)><h3><a href=#\\1>([^<]+)</a></h3>(.*?)</section>", RegexOption.DOT_MATCHES_ALL)
        val out = ArrayList<Pair<DeviceEntry, List<GrapheneRelease>>>()
        for (m in sectionRe.findAll(html)) {
            val codename = m.groupValues[1]
            val name = m.groupValues[2].trim()
            val body = m.groupValues[3]
            val releases = ArrayList<GrapheneRelease>()
            val seen = HashSet<String>()
            val rowRe = Regex("<tr id=" + Regex.escape(codename) + "-(stable|beta|alpha)>(.*?)</tr>", RegexOption.DOT_MATCHES_ALL)
            for (row in rowRe.findAll(body)) {
                val channel = row.groupValues[1]
                val rowHtml = row.groupValues[2]
                val hrefRe = Regex("href=(https://releases\\.grapheneos\\.org/[^>\\s]+)>([^<]+)<")
                for (h in hrefRe.findAll(rowHtml)) {
                    val link = h.groupValues[1]
                    val text = h.groupValues[2].trim()
                    if (link.endsWith(".sig")) continue
                    val version = Regex("-(\\d+)\\.zip$").find(link)?.groupValues?.get(1) ?: ""
                    val label = "$channel · $text"
                    if (seen.add(link)) releases.add(GrapheneRelease(label, link, version))
                }
            }
            out.add(DeviceEntry(codename, name) to releases)
        }
        return out
    }

    // ---------- builds ----------

    fun loadBuilds(src: Source, device: DeviceEntry, lang: String): List<FirmwareItem> {
        return when (src.kind) {
            "lineage" -> fetchLineageBuilds(src, device)
            "evox" -> fetchEvoxBuilds(src, device)
            "eos" -> fetchEosBuilds(src, device)
            "graphene" -> fetchGrapheneBuilds(src, device)
            "crdroid" -> fetchCrDroidBuilds(src, device)
            else -> emptyList()
        }
    }

    private fun item(
        src: Source, title: String, fileName: String?, url: String, size: Long?,
        version: String?, android: String?, date: String?, sha256: String?, notes: String?, pageUrl: String?
    ): FirmwareItem = FirmwareItem(
        id = stableId(url),
        title = title,
        sourceId = src.id,
        sourceName = src.name,
        fileName = fileName,
        url = url,
        size = size,
        version = version,
        android = android,
        date = date,
        sha256 = sha256,
        notes = notes,
        pageUrl = pageUrl ?: src.homepage
    )

    private fun fetchLineageBuilds(src: Source, device: DeviceEntry): List<FirmwareItem> {
        val base = (src.api ?: "https://download.lineageos.org/api/v2").trimEnd('/')
        val arr = JSONArray(Http.getText("$base/devices/${device.codename}/builds", mapOf("Accept" to "application/json")))
        val out = ArrayList<FirmwareItem>()
        for (i in 0 until arr.length()) {
            val build = arr.getJSONObject(i)
            val version = build.optString("version").ifBlank { null }
            val buildDate = build.optString("date").ifBlank { null }
            val files = build.optJSONArray("files") ?: continue
            for (j in 0 until files.length()) {
                val f = files.getJSONObject(j)
                val url = f.optString("url").ifBlank {
                    "https://mirrorbits.lineageos.org" + f.optString("filepath")
                }
                val name = f.optString("filename").ifBlank { safeName(url) ?: "lineage-${device.codename}.zip" }
                val sha = f.optString("sha256").ifBlank { null }
                val size = if (f.has("size") && !f.isNull("size")) f.optLong("size") else null
                val sdkLevel = if (f.has("os_sdk_level")) f.optInt("os_sdk_level") else null
                val type = f.optString("type").ifBlank { build.optString("type") }
                val date = f.optString("date").ifBlank { buildDate }
                out.add(
                    item(
                        src, "LineageOS ${version ?: ""} ($type) · $name".trim(), name, url, size, version,
                        mapSdk(sdkLevel), date, sha,
                        "os_patch_level: " + f.optString("os_patch_level").ifBlank { "?" } + " · " + device.name + " (" + device.codename + ")",
                        "$base/devices/${device.codename}"
                    )
                )
            }
        }
        return out
    }

    private fun fetchEvoxBuilds(src: Source, device: DeviceEntry): List<FirmwareItem> {
        val base = (src.api ?: "https://raw.githubusercontent.com/Evolution-X/OTA/cnb/builds").trimEnd('/')
        val fileCodename = device.extra.ifBlank { device.codename }
        val obj = JSONObject(Http.getText("$base/$fileCodename.json"))
        val arr = obj.optJSONArray("response") ?: return emptyList()
        val out = ArrayList<FirmwareItem>()
        for (i in 0 until arr.length()) {
            val r = arr.getJSONObject(i)
            val url = r.optString("download")
            if (url.isBlank()) continue
            val filename = r.optString("filename").ifBlank { safeName(url) ?: "EvolutionX-${device.codename}.zip" }
            val version = r.optString("version").ifBlank { null }
            val date = dateFromEpoch(r.optLong("timestamp"))
            val size = if (r.has("size")) r.optLong("size") else null
            val sha = r.optString("sha256").ifBlank { null }
            val maintained = r.optBoolean("currently_maintained", true)
            val android = Regex("-(\\d+\\.\\d+)-\\d{8}-").find(filename)?.groupValues?.get(1)?.let { "Android $it" }
            out.add(
                item(
                    src, "Evolution X ${version ?: ""} · $filename".trim(), filename, url, size, version,
                    android, date, sha,
                    (if (maintained) "maintained" else "not maintained") + " · " + r.optString("oem") + " " + r.optString("device"),
                    r.optString("forum").ifBlank { src.homepage }
                )
            )
        }
        return out
    }

    private fun fetchEosBuilds(src: Source, device: DeviceEntry): List<FirmwareItem> {
        val base = (src.api ?: "https://images.ecloud.global/api/v2").trimEnd('/')
        val root = JSONObject(Http.getText("$base/devices/${device.codename}/downloads", mapOf("Accept" to "application/json")))
        val builds = root.optJSONArray("builds") ?: return emptyList()
        val out = ArrayList<FirmwareItem>()
        for (i in 0 until builds.length()) {
            val b = builds.getJSONObject(i)
            val version = b.optString("version").ifBlank { null }
            val display = b.optString("display_version").ifBlank { version.orEmpty() }
            val date = b.optString("date").ifBlank { null }
            val androidVersion = b.optInt("android_version", 0).takeIf { it > 0 }?.let { "Android $it" }
            val type = b.optString("type")
            val files = b.optJSONArray("files") ?: continue
            for (j in 0 until files.length()) {
                val f = files.getJSONObject(j)
                val url = f.optString("url")
                if (url.isBlank()) continue
                val filename = f.optString("filename").ifBlank { safeName(url) ?: "e-${device.codename}.zip" }
                val size = if (f.has("size")) f.optLong("size") else null
                val sha = f.optString("sha256").ifBlank { null }
                out.add(
                    item(
                        src, "/e/OS $display ($type) · $filename".trim(), filename, url, size, version,
                        androidVersion, date, sha,
                        f.optString("ftype").ifBlank { type } + " · " + device.codename,
                        src.homepage
                    )
                )
            }
        }
        return out
    }

    private fun fetchGrapheneBuilds(src: Source, device: DeviceEntry): List<FirmwareItem> {
        val all = parseGraphene(src)
        val releases = all.firstOrNull { it.first.codename == device.codename }?.second ?: return emptyList()
        return releases.map { r ->
            val label = r.label
            val ota = r.url.contains("-ota_update-")
            val title = "GrapheneOS ${r.version} (${if (ota) "OTA update" else "install"}) · $label"
            item(
                src, title, safeName(r.url), r.url, null, r.version, "Android 16/17 (Pixel)",
                if (r.version.length >= 8) r.version.substring(0, 4) + "-" + r.version.substring(4, 6) + "-" + r.version.substring(6, 8) else null,
                null, "Detached signature: ${r.url}.sig · ${device.name} (${device.codename})", src.homepage
            )
        }
    }

    private fun fetchCrDroidBuilds(src: Source, device: DeviceEntry): List<FirmwareItem> {
        val base = (src.api ?: "https://crdroid.net").trimEnd('/')
        val out = ArrayList<FirmwareItem>()
        val seen = HashSet<String>()
        val entries = device.extra.split("\n").filter { it.contains("|") }.map { it.substringBefore("|") to it.substringAfter("|") }
        for ((href, label) in entries) {
            val pageUrl = "$base/$href"
            val html = try {
                Http.getText(pageUrl)
            } catch (_: Exception) {
                continue
            }
            val dirUrl = Regex("https://sourceforge\\.net/projects/crdroid/files/[^\"'\\s<>]+\\.zip/download").find(html)?.value
            val version = Regex("crDroid\\s+([0-9.]+)").find(label)?.groupValues?.get(1)
            val android = Regex("Android\\s+([0-9.]+)").find(label)?.groupValues?.get(1)?.let { "Android $it" }
            val urls = ArrayList<String>()
            if (dirUrl != null) urls.add(dirUrl)
            // the page can also show a direct mirror link
            Regex("https://[^\"'\\s<>]+crDroidAndroid-[^\"'\\s<>]+\\.zip").findAll(html).forEach { urls.add(it.value) }
            for (url in urls.distinct()) {
                if (!seen.add(url)) continue
                val filename = safeName(url) ?: "crdroid-${device.codename}-${version ?: ""}.zip"
                out.add(
                    item(
                        src, "crDroid ${version ?: ""} ($label) · $filename".trim(), filename, url, null, version,
                        android, null, null, "$label · ${device.name} (${device.codename})", pageUrl
                    )
                )
            }
        }
        return out
    }

    // ---------- releases and static items ----------

    fun loadReleaseItems(src: Source, lang: String): List<FirmwareItem> {
        return when (src.kind) {
            "github_releases" -> fetchGitHubReleases(src)
            "fdroid" -> fetchFdroid(src)
            else -> src.items.filter { !it.portal && it.fileName != null }.map { it.toFirmware(src, lang) }
        }
    }

    private fun fetchGitHubReleases(src: Source): List<FirmwareItem> {
        val repo = src.repo ?: return emptyList()
        val text = Http.getText(
            "https://api.github.com/repos/$repo/releases?per_page=3",
            mapOf("Accept" to "application/vnd.github+json")
        )
        val arr = JSONArray(text)
        val filter = src.assetFilter?.let { Regex(it) }
        val out = ArrayList<FirmwareItem>()
        for (i in 0 until arr.length()) {
            val rel = arr.getJSONObject(i)
            val tag = rel.optString("tag_name")
            val published = rel.optString("published_at").take(10).ifBlank { null }
            val releasePage = rel.optString("html_url").ifBlank { src.homepage }
            val assets = rel.optJSONArray("assets") ?: continue
            for (j in 0 until assets.length()) {
                val a = assets.getJSONObject(j)
                val name = a.optString("name")
                if (filter != null && !filter.containsMatchIn(name)) continue
                val url = a.optString("browser_download_url")
                val size = if (a.has("size")) a.optLong("size") else null
                val digest = a.optString("digest").removePrefix("sha256:").ifBlank { null }
                val prerelease = rel.optBoolean("prerelease", false)
                out.add(
                    item(
                        src, "${src.name} $tag · $name", name, url, size, tag, null, published, digest,
                        if (prerelease) "pre-release" else null, releasePage
                    )
                )
            }
        }
        return out
    }

    private fun fetchFdroid(src: Source): List<FirmwareItem> {
        val pkg = src.packageName ?: return emptyList()
        val root = JSONObject(Http.getText("https://f-droid.org/api/v1/packages/$pkg"))
        val suggested = root.optInt("suggestedVersionCode", 0)
        val packages = root.optJSONArray("packages") ?: return emptyList()
        var versionName: String? = null
        var versionCode = suggested
        for (i in 0 until packages.length()) {
            val p = packages.getJSONObject(i)
            if (p.optInt("versionCode") == suggested) {
                versionName = p.optString("versionName").ifBlank { null }
                break
            }
        }
        if (versionCode <= 0 && packages.length() > 0) {
            val p = packages.getJSONObject(0)
            versionCode = p.optInt("versionCode")
            versionName = p.optString("versionName").ifBlank { null }
        }
        if (versionCode <= 0) return emptyList()
        val url = "https://f-droid.org/repo/${pkg}_${versionCode}.apk"
        return listOf(
            item(
                src, "${src.name} $versionName (F-Droid) · ${pkg}_$versionCode.apk", "${pkg}_$versionCode.apk", url,
                null, versionName, null, null, null, "Official F-Droid build", "https://f-droid.org/packages/$pkg/"
            )
        )
    }

    fun PortalItem.toFirmware(src: Source, lang: String): FirmwareItem = FirmwareItem(
        id = stableId(url),
        title = name.get(lang),
        sourceId = src.id,
        sourceName = src.name,
        fileName = fileName ?: safeName(url),
        url = url,
        size = size,
        version = version,
        android = android,
        date = date,
        sha256 = sha256,
        notes = notes?.get(lang) ?: (if (portal) instructions?.get(lang) else null),
        portalOnly = portal,
        pageUrl = src.homepage
    )
}
