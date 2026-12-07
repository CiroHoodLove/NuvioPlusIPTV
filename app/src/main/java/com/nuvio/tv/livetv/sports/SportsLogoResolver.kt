package com.nuvio.tv.livetv.sports

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.nuvio.tv.livetv.data.ForkHttp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.text.Normalizer
import java.util.concurrent.TimeUnit

/*
 * One place that answers "which logo for this team?" (v8.4).
 *
 * Four providers, in this order when the choice is Automatic (the first that has a real logo wins):
 *   1. TheSportsDB       its search API gives a badge; a short table of checked badge URLs covers the teams the API
 *                        answers with nothing for (the badge files exist on its CDN regardless).
 *   2. football-logos    a website, not an API: a club's page embeds its logo URLs, and the file name carries a hash that
 *                        differs per size, so the URL is READ from the page, never built from the name. One club at a
 *                        time, cached; a club whose page can't be read is a miss.
 *   3. SportsDataverse   a CSV manifest on GitHub plus a CDN, keyed by ESPN team id. Downloaded once, boiled down to a
 *                        small index on disk, refreshed once a week.
 *   4. ESPN              the logo the feed already carries: the weakest (limited coverage, some outdated), so last.
 * A provider picked in Sports settings is tried FIRST; the others follow in the order above, so a miss never leaves
 * a black circle while another provider has the crest.
 *
 * Nothing is bundled: every logo stays on its own CDN. Every candidate is checked by what it really is (the bytes
 * decode to an image of a sensible size), never by HTTP status alone, because ESPN answers a missing logo with a
 * 1-byte body. Answers (hits and misses) are kept on disk with a time limit, so outdated badges refresh by themselves,
 * and are dropped when the provider choice changes.
 */
internal object SportsLogoResolver {
    enum class Provider(val id: String, val label: String) {
        TSDB("tsdb", "TheSportsDB"),
        FOOTBALL_LOGOS("footballlogos", "football-logos"),
        SDV("sdv", "SportsDataverse"),
        ESPN("espn", "ESPN"),
    }

    class Hit(val url: String, val provider: Provider)

    private val AUTO_ORDER = listOf(Provider.TSDB, Provider.FOOTBALL_LOGOS, Provider.SDV, Provider.ESPN)

    /** The order for a stored choice: the picked provider first, the rest in the automatic order. */
    fun orderFor(choice: String): List<Provider> {
        val first = AUTO_ORDER.firstOrNull { it.id == choice } ?: return AUTO_ORDER
        return listOf(first) + AUTO_ORDER.filter { it != first }
    }

    /** Bumped when the provider choice changes: composables that resolved a logo resolve it again. */
    var generation by mutableIntStateOf(0)
        private set

    private const val HIT_TTL_MS = 14L * 24 * 3_600_000
    private const val MISS_TTL_MS = 2L * 24 * 3_600_000
    private const val MANIFEST_TTL_MS = 7L * 24 * 3_600_000
    private const val MANIFEST_URL = "https://raw.githubusercontent.com/sportsdataverse/sdv-assets/main/manifest/marks.csv"
    private const val MIN_BYTES = 400
    private const val MAX_BYTES = 1_500_000

    private val http: OkHttpClient by lazy {
        ForkHttp.builder().connectTimeout(8, TimeUnit.SECONDS).readTimeout(15, TimeUnit.SECONDS)
            .callTimeout(25, TimeUnit.SECONDS).followRedirects(true).build()
    }

    // ------------------------------------------------------------------ memory + disk cache of answers

    private class Entry(val url: String?, val provider: String?, val at: Long)

    private val memory = HashMap<String, Entry>()
    private val lock = Any()
    private var loaded = false
    @Volatile private var dirty = false

    private fun cacheFile(ctx: Context) = File(ctx.cacheDir, "sports_logo_answers.json")

    private fun ensureLoaded(ctx: Context) = synchronized(lock) {
        if (loaded) return@synchronized
        loaded = true
        runCatching {
            val f = cacheFile(ctx)
            if (!f.exists()) return@runCatching
            val o = JSONObject(f.readText())
            val now = System.currentTimeMillis()
            for (k in o.keys()) {
                val e = o.getJSONObject(k)
                val at = e.optLong("at")
                val url = e.optString("url").takeIf { it.isNotBlank() }
                if (now - at < (if (url != null) HIT_TTL_MS else MISS_TTL_MS)) memory[k] = Entry(url, e.optString("p").takeIf { it.isNotBlank() }, at)
            }
        }
    }

    private fun save(ctx: Context) {
        if (!dirty) return
        dirty = false
        runCatching {
            val o = JSONObject()
            synchronized(lock) {
                for ((k, e) in memory) o.put(k, JSONObject().put("url", e.url ?: "").put("p", e.provider ?: "").put("at", e.at))
            }
            cacheFile(ctx).writeText(o.toString())
        }
    }

    /** The provider choice changed: forget the answers (they came from the old order) and tell the cards to ask again. */
    fun providerChanged() {
        synchronized(lock) { memory.clear(); dirty = false }
        generation++
    }

    /** Which provider supplied a logo (kept next to the URL; shown wherever the UI already has room for it). */
    fun providerOf(team: TeamInfo): String? = synchronized(lock) { memory[cacheKey(team)]?.provider }

    private fun cacheKey(t: TeamInfo) = "${SportsLookPrefs.logoProvider}|${t.leagueId}|${t.id}|${norm(t.name)}"

    // ------------------------------------------------------------------ the public call

    private val inflight = Mutex()

    /**
     * The best logo for [team], trying the providers in order. Returns null if none has one (the card then shows the
     * crest the feed gave, or its letters as the very last resort).
     */
    suspend fun resolve(ctx: Context, team: TeamInfo): Hit? {
        val app = ctx.applicationContext
        ensureLoaded(app)
        val key = cacheKey(team)
        val now = System.currentTimeMillis()
        synchronized(lock) { memory[key] }?.let { e ->
            if (now - e.at < (if (e.url != null) HIT_TTL_MS else MISS_TTL_MS)) {
                return e.url?.let { u -> Provider.values().firstOrNull { it.id == e.provider }?.let { Hit(u, it) } }
            }
        }
        // One lookup at a time: the sources are public sites, and a page of cards asks for a dozen teams at once.
        val hit = inflight.withLock { withContext(Dispatchers.IO) { lookup(app, team) } }
        synchronized(lock) { memory[key] = Entry(hit?.url, hit?.provider?.id, System.currentTimeMillis()) }
        dirty = true
        withContext(Dispatchers.IO) { save(app) }
        return hit
    }

    private suspend fun lookup(ctx: Context, team: TeamInfo): Hit? {
        for (p in orderFor(SportsLookPrefs.logoProvider)) {
            val url = runCatching {
                when (p) {
                    Provider.TSDB -> fromTsdb(team)
                    Provider.FOOTBALL_LOGOS -> fromFootballLogos(team)
                    Provider.SDV -> fromSdv(ctx, team)
                    Provider.ESPN -> team.logo
                }
            }.getOrNull()
            if (!url.isNullOrBlank() && looksLikeLogo(url)) return Hit(url, p)
        }
        return null
    }

    // ------------------------------------------------------------------ checking a candidate by its bytes

    /** True when [url] really is an image of a sensible size. Never trusts the status code alone. */
    private fun looksLikeLogo(url: String): Boolean = runCatching {
        http.newCall(Request.Builder().url(url).header("User-Agent", UA).build()).execute().use { r ->
            if (!r.isSuccessful) return@use false
            val body = r.body ?: return@use false
            val len = body.contentLength()
            if (len in 0 until MIN_BYTES || len > MAX_BYTES) return@use false
            val bytes = body.source().let { src -> src.request(MAX_BYTES.toLong() + 1); src.buffer.snapshot().toByteArray() }
            if (bytes.size < MIN_BYTES || bytes.size > MAX_BYTES) return@use false
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
            o.outWidth >= 24 && o.outHeight >= 24
        }
    }.getOrDefault(false)

    private const val UA = "NuvioTV-Sports/1.0"

    private fun get(url: String): String? = runCatching {
        http.newCall(Request.Builder().url(url).header("User-Agent", UA).build()).execute().use { r ->
            if (r.isSuccessful) r.body?.string() else null
        }
    }.getOrNull()

    // ------------------------------------------------------------------ names

    private fun norm(s: String): String =
        Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
            .replace(Regex("[^a-z0-9]+"), " ").trim()

    private fun slug(s: String) = norm(s).replace(' ', '-')

    // ------------------------------------------------------------------ 1. TheSportsDB

    /**
     * Badges checked by hand for teams the search API answers with nothing for. The files exist on the CDN.
     * (Keyed by the normalised team name.)
     */
    private val TSDB_DIRECT = mapOf(
        "black bulls" to "https://r2.thesportsdb.com/images/media/team/badge/jrrbkt1732237858.png",
        "usm alger" to "https://r2.thesportsdb.com/images/media/team/badge/8tf8my1776275531.png",
    )

    private fun fromTsdb(team: TeamInfo): String? {
        val n = norm(team.name)
        TSDB_DIRECT[n]?.let { return it }
        TSDB_DIRECT[norm(team.fullName)]?.let { return it }
        // The search is for football clubs and national teams of the games the app shows; one request per team.
        val body = get("https://www.thesportsdb.com/api/v1/json/${SportsPosters.apiKeyForLogos()}/searchteams.php?t=" +
            java.net.URLEncoder.encode(team.fullName.ifBlank { team.name }, "UTF-8")) ?: return null
        val teams = runCatching { JSONObject(body).optJSONArray("teams") }.getOrNull() ?: return null
        var best: String? = null
        for (i in 0 until teams.length()) {
            val t = teams.optJSONObject(i) ?: continue
            if (!t.optString("strSport").equals("Soccer", true)) continue
            val tn = norm(t.optString("strTeam"))
            if (tn != norm(team.fullName) && tn != n) continue
            best = t.optString("strBadge").takeIf { it.isNotBlank() } ?: best
            if (best != null) break
        }
        return best
    }

    // ------------------------------------------------------------------ 2. football-logos

    /** Clubs whose page address and logo were checked by hand (keyed by the normalised name). */
    private val FL_DIRECT = mapOf(
        "usm alger" to "https://assets.football-logos.cc/logos/algeria/512x512/usm-alger.8fa7f7e1.png",
    )

    /** The site groups clubs by country; the league id of the game says which. */
    private val FL_COUNTRY = mapOf(
        "eng" to "england", "esp" to "spain", "ita" to "italy", "ger" to "germany", "fra" to "france",
        "ned" to "netherlands", "por" to "portugal", "bel" to "belgium", "tur" to "turkey", "sco" to "scotland",
        "gre" to "greece", "aut" to "austria", "den" to "denmark", "swe" to "sweden", "nor" to "norway",
        "bra" to "brazil", "arg" to "argentina", "mex" to "mexico", "usa" to "united-states", "alg" to "algeria",
        "mar" to "morocco", "rsa" to "south-africa", "ksa" to "saudi-arabia",
    )

    private val FL_URL = Regex("""https://assets\.football-logos\.cc/logos/[a-z0-9-]+/(\d+)x\1/[a-z0-9-]+\.[0-9a-f]{8}\.png""")

    private fun fromFootballLogos(team: TeamInfo): String? {
        FL_DIRECT[norm(team.name)]?.let { return it }
        val code = team.leagueId.substringAfter('/', "").substringBefore('.')
        val country = FL_COUNTRY[code] ?: return null
        val page = get("https://football-logos.cc/$country/${slug(team.fullName.ifBlank { team.name })}/") ?: return null
        // The page embeds the logo's URLs (a hash per size): read them, take the size nearest 512.
        val found = FL_URL.findAll(page).map { it.value to it.groupValues[1].toInt() }.toList()
        if (found.isEmpty()) return null
        return found.minByOrNull { kotlin.math.abs(it.second - 512) }?.first
    }

    // ------------------------------------------------------------------ 3. SportsDataverse

    private var sdvIndex: Map<String, String>? = null
    private val sdvLock = Mutex()

    private fun sdvFile(ctx: Context) = File(ctx.cacheDir, "sdv_soccer_index.tsv")

    private suspend fun sdv(ctx: Context): Map<String, String> {
        sdvIndex?.let { return it }
        return sdvLock.withLock {
            sdvIndex?.let { return@withLock it }
            val f = sdvFile(ctx)
            val fresh = f.exists() && System.currentTimeMillis() - f.lastModified() < MANIFEST_TTL_MS
            if (!fresh) runCatching { downloadManifest(f) }
            val map = HashMap<String, String>()
            if (f.exists()) runCatching {
                f.forEachLine { line -> val i = line.indexOf('\t'); if (i > 0) map[line.substring(0, i)] = line.substring(i + 1) }
            }
            sdvIndex = map
            map
        }
    }

    /**
     * Streams the manifest (about 20 MB) and keeps only what is needed: one line per soccer team,
     * "espnId TAB archive_url", the default logo that is still current. Written to a temp file and renamed, so a
     * half-finished download never replaces a good index. Nothing but this small index stays on the device.
     */
    private fun downloadManifest(target: File) {
        val tmp = File(target.parentFile, target.name + ".tmp")
        http.newCall(Request.Builder().url(MANIFEST_URL).header("User-Agent", UA).build()).execute().use { r ->
            if (!r.isSuccessful) return
            val reader = (r.body ?: return).charStream().buffered()
            val header = readCsvRow(reader) ?: return
            fun col(n: String) = header.indexOf(n)
            val cLevel = col("level"); val cLeague = col("league"); val cId = col("entity_id"); val cType = col("mark_type")
            val cVar = col("variant"); val cUrl = col("archive_url"); val cTo = col("valid_to"); val cSeen = col("last_seen")
            if (listOf(cLevel, cLeague, cId, cType, cVar, cUrl).any { it < 0 }) return
            // espnId -> (url, last_seen, current)
            val best = HashMap<String, Triple<String, String, Boolean>>()
            while (true) {
                val row = readCsvRow(reader) ?: break
                if (row.size <= cUrl || row[cLevel] != "team" || row[cLeague] != "soccer" || row[cType] != "logo" || row[cVar] != "default") continue
                val id = row[cId]; val url = row[cUrl]
                if (id.isBlank() || url.isBlank()) continue
                val current = cTo < 0 || row.getOrNull(cTo).isNullOrBlank()
                val seen = row.getOrNull(cSeen).orEmpty()
                val old = best[id]
                if (old == null || (current && !old.third) || (current == old.third && seen > old.second)) best[id] = Triple(url, seen, current)
            }
            if (best.isEmpty()) return
            tmp.bufferedWriter().use { w -> for ((id, v) in best) { w.write(id); w.write("\t"); w.write(v.first); w.write("\n") } }
            tmp.renameTo(target)
        }
    }

    /** One CSV row (quotes and commas inside quotes handled); null at the end of the stream. */
    private fun readCsvRow(r: java.io.BufferedReader): List<String>? {
        val out = ArrayList<String>(24)
        val sb = StringBuilder()
        var quoted = false
        var any = false
        while (true) {
            val c = r.read()
            if (c < 0) { if (!any) return null; out.add(sb.toString()); return out }
            any = true
            val ch = c.toChar()
            when {
                quoted -> if (ch == '"') { r.mark(1); val n = r.read(); if (n == '"'.code) sb.append('"') else { quoted = false; if (n >= 0) r.reset() } } else sb.append(ch)
                ch == '"' -> quoted = true
                ch == ',' -> { out.add(sb.toString()); sb.setLength(0) }
                ch == '\n' -> { out.add(sb.toString()); return out }
                ch == '\r' -> {}
                else -> sb.append(ch)
            }
        }
    }

    private suspend fun fromSdv(ctx: Context, team: TeamInfo): String? {
        if (!team.leagueId.startsWith("soccer/")) return null
        return sdv(ctx)[team.id]
    }
}
