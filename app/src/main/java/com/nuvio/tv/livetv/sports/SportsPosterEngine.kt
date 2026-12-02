package com.nuvio.tv.livetv.sports

import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap

/**
 * Event artwork from TheSportsDB (free v1 API) for the Sports page, matched to an ESPN event by name
 * and date. This file is the whole decision-making and has no Android in it: [PosterEngine] asks a
 * [fetch] function for events and keeps what it finds in a [ArtStore], so it can be tested on its
 * own. [SportsPosters] connects it to the network, the app's cache folder and the API key.
 */

/** The pictures TheSportsDB has for one event. Any of them can be missing. */
internal data class EventArt(
    val poster: String? = null,
    val thumb: String? = null,
    val fanart: String? = null,
    val banner: String? = null,
) {
    val hasAny: Boolean get() = poster != null || thumb != null || fanart != null || banner != null

    /** For a landscape card: the 16:9 pictures first. A tall poster is only used when nothing else exists. */
    val cardImage: String? get() = thumb ?: fanart ?: banner ?: poster

    /** A wide picture behind a header. */
    val backdrop: String? get() = fanart ?: thumb ?: banner

    companion object {
        val NONE = EventArt()
    }
}

/** One event of TheSportsDB's answer. [dateMs] is its start in UTC, when the answer says. */
internal data class TsdbEvent(
    val id: String,
    val name: String,
    val alt: String?,
    val dateMs: Long?,
    val art: EventArt,
)

/** What we know about the ESPN event we want a picture for. */
internal data class PosterQuery(
    /** Unique per ESPN event (league + id): the cache key. */
    val key: String,
    /** The event's name ("UFC 310", "US Open"), or null for a game of two sides. */
    val title: String?,
    val home: String?,
    val away: String?,
    val startMs: Long,
    /** TheSportsDB's name for the sport ("Fighting", "Tennis"), or null when unknown. */
    val sport: String?,
    /** Tournaments, tours and fight cards: TheSportsDB dates them by their first day, not today's. */
    val multiDay: Boolean,
)

/** Where found (and not found) artwork is kept between runs. */
internal interface ArtStore {
    fun get(key: String): Entry?
    fun put(key: String, art: EventArt, at: Long)

    /** [art] is [EventArt.NONE] for "looked, and there is none". */
    data class Entry(val art: EventArt, val at: Long)
}

internal class PosterEngine(
    /**
     * Asks TheSportsDB (the part of the address after the API key). Null: the request failed, so
     * nothing may be concluded from it. An empty list: it answered, and there is nothing.
     */
    private val fetch: suspend (path: String) -> List<TsdbEvent>?,
    private val store: ArtStore,
    private val now: () -> Long = { System.currentTimeMillis() },
    /** The free API allows about 30 requests a minute: keep at least this long between two. */
    private val gapMs: Long = 2_200L,
    private val pause: suspend (Long) -> Unit = { delay(it) },
) {
    private val gate = Mutex()
    private var lastCallAt = 0L
    private val days = ConcurrentHashMap<String, Pair<Long, List<TsdbEvent>>>()
    private val failedUntil = ConcurrentHashMap<String, Long>()

    /** What the cache already knows, with no waiting: a [EventArt] (possibly [EventArt.NONE]), or null if unknown. */
    fun cached(key: String): EventArt? = store.get(key)?.takeIf { fresh(it) }?.art

    /** The artwork for [q], or null when TheSportsDB has none we are sure belongs to the event. */
    suspend fun artFor(q: PosterQuery): EventArt? {
        cached(q.key)?.let { return it.takeIf(EventArt::hasAny) }
        if ((failedUntil[q.key] ?: 0L) > now()) return null

        val day = utcDay(q.startMs)
        val found = ArrayList<TsdbEvent>()
        var reached = true

        if (q.sport != null) {
            val list = eventsOn(q.sport, day)
            if (list == null) reached = false else found += list
        }
        var best = pick(q, found)
        if (best == null) {
            for (name in searchNames(q)) {
                val list = network("searchevents.php?e=" + underscored(name))
                if (list == null) { reached = false; continue }
                found += list
                best = pick(q, found)
                if (best != null) break
            }
        }

        val art = best?.art?.takeIf { it.hasAny }
        when {
            art != null -> store.put(q.key, art, now())
            // Only a real answer is remembered as "none". A failed request is simply tried again in a couple of minutes.
            reached -> store.put(q.key, EventArt.NONE, now())
            else -> failedUntil[q.key] = now() + RETRY_AFTER_FAILURE_MS
        }
        return art
    }

    private fun fresh(e: ArtStore.Entry): Boolean =
        now() - e.at < if (e.art.hasAny) FOUND_TTL_MS else NONE_TTL_MS

    /** Everything TheSportsDB lists for one sport on one day. One request serves every card of that sport and day. */
    private suspend fun eventsOn(sport: String, day: String): List<TsdbEvent>? {
        val key = "$sport|$day"
        days[key]?.takeIf { now() - it.first < DAY_TTL_MS }?.let { return it.second }
        val list = network("eventsday.php?d=$day&s=" + underscored(sport)) ?: return null
        if (days.size > 60) days.clear()
        days[key] = now() to list
        return list
    }

    /** One paced request: never two at once, never closer together than [gapMs]. */
    private suspend fun network(path: String): List<TsdbEvent>? = gate.withLock {
        val wait = lastCallAt + gapMs - now()
        if (wait > 0) pause(wait)
        val answer = fetch(path)
        lastCallAt = now()
        answer
    }

    // ------------------------------------------------------------------ matching

    private fun searchNames(q: PosterQuery): List<String> {
        val names = ArrayList<String>(2)
        if (!q.home.isNullOrBlank() && !q.away.isNullOrBlank()) names += "${q.home} vs ${q.away}"
        q.title?.let { cleanTitle(it) }?.takeIf { it.isNotBlank() }?.let { if (it !in names) names += it }
        return names.take(2)
    }

    /** The best of [candidates] for [q], or null. Name and date must both fit; a picture-less duplicate loses to one with pictures. */
    internal fun pick(q: PosterQuery, candidates: List<TsdbEvent>): TsdbEvent? {
        val window = if (q.multiDay) WIDE_WINDOW_MS else NARROW_WINDOW_MS
        val wanted = buildList {
            q.title?.let { add(it) }
            if (!q.home.isNullOrBlank() && !q.away.isNullOrBlank()) add("${q.home} vs ${q.away}")
        }
        if (wanted.isEmpty()) return null
        var best: TsdbEvent? = null
        var bestScore = 0.0
        for (c in candidates.distinctBy { it.id }) {
            val near = c.dateMs?.let { Math.abs(it - q.startMs) } ?: if (q.multiDay) window else Long.MAX_VALUE
            if (near > window) continue
            val name = wanted.maxOf { w -> listOfNotNull(c.name, c.alt).maxOf { nameScore(w, it) } }
            if (name < MIN_NAME_SCORE) continue
            val score = name + 0.15 * (1.0 - near.toDouble() / window) + (if (c.art.hasAny) 0.05 else 0.0)
            if (score > bestScore) { best = c; bestScore = score }
        }
        return best
    }

    companion object {
        const val FOUND_TTL_MS = 7 * 24 * 3_600_000L
        const val NONE_TTL_MS = 12 * 3_600_000L
        const val DAY_TTL_MS = 30 * 60_000L
        const val RETRY_AFTER_FAILURE_MS = 2 * 60_000L
        const val NARROW_WINDOW_MS = 36 * 3_600_000L
        const val WIDE_WINDOW_MS = 16 * 24 * 3_600_000L
        const val MIN_NAME_SCORE = 0.7

        private val STOP = setOf("vs", "v", "versus", "at", "the", "of", "and", "fc", "afc", "cf", "sc", "presented", "by")

        /** The words that identify an event or team: no accents, case, punctuation, years or filler. */
        internal fun words(text: String): List<String> =
            Normalizer.normalize(text, Normalizer.Form.NFD)
                .replace(Regex("\\p{M}+"), "")
                .lowercase(Locale.ROOT)
                .replace("&", " and ")
                .replace("'", "")
                .replace("’", "")
                .replace(Regex("[^a-z0-9]+"), " ")
                .trim().split(' ')
                .filter { it.isNotEmpty() && it !in STOP && !isYear(it) }

        private fun isYear(w: String) = w.length == 4 && w.all { it.isDigit() } && (w.startsWith("19") || w.startsWith("20"))
        private fun isNumber(w: String) = w.all { it.isDigit() }

        /** Two words are the same word, or one is the start of the other ("man" and "manchester"). Numbers must be equal. */
        private fun same(a: String, b: String): Boolean = when {
            a == b -> true
            isNumber(a) || isNumber(b) -> false
            else -> minOf(a.length, b.length) >= 3 && (a.startsWith(b) || b.startsWith(a))
        }

        /**
         * How well two names are the same event: 1.0 for the same words, 0.9 when all the words of the
         * shorter name are in the longer ("UFC 310" in "UFC 310 Pantoja vs Asakura"), 0 when they differ.
         * Numbers never mix: "UFC 310" is not "UFC 311".
         */
        internal fun nameScore(a: String, b: String): Double {
            val wa = words(a)
            val wb = words(b)
            if (wa.isEmpty() || wb.isEmpty()) return 0.0
            val (small, large) = if (wa.size <= wb.size) wa to wb else wb to wa
            val numbersS = small.filter(::isNumber)
            val numbersL = large.filter(::isNumber)
            if (numbersS.isNotEmpty() && numbersL.isNotEmpty() && numbersS.none { it in numbersL }) return 0.0
            val free = large.toMutableList()
            var matched = 0
            for (w in small) {
                val i = free.indexOfFirst { same(w, it) }
                if (i >= 0) { free.removeAt(i); matched++ }
            }
            if (matched < small.size) {
                // A long name with a word or two different ("Gentlemen's" and "Men's"): most of it must still agree.
                return if (matched >= 3 && matched.toDouble() / small.size >= 0.75) 0.75 else 0.0
            }
            // One short word alone is too little to go on ("open", "cup"): it must be a real word of its own.
            if (small.size == 1 && small[0].length < 5) return 0.0
            return if (small.size == large.size) 1.0 else 0.9
        }

        /** An ESPN title as a search: no brackets, no sponsors' "presented by". */
        internal fun cleanTitle(t: String): String =
            t.replace(Regex("\\(.*?\\)"), " ").replace(Regex("(?i)\\bpresented by\\b.*"), " ")
                .replace(Regex("\\s+"), " ").trim()

        /** TheSportsDB's search wants words joined by underscores. */
        internal fun underscored(text: String): String =
            Normalizer.normalize(text, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
                .replace(Regex("[^A-Za-z0-9]+"), " ").trim().replace(' ', '_')

        internal fun utcDay(ms: Long): String =
            SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(java.util.Date(ms))

        /** "2025-05-18T19:00:00" (UTC), or just the day "2025-05-18" (taken as noon), or null. */
        internal fun parseTime(timestamp: String?, date: String?): Long? {
            fun parse(pattern: String, text: String): Long? = try {
                SimpleDateFormat(pattern, Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.parse(text)?.time
            } catch (_: Exception) { null }
            timestamp?.takeIf { it.length >= 19 }?.let { parse("yyyy-MM-dd'T'HH:mm:ss", it.substring(0, 19)) }?.let { return it }
            date?.takeIf { it.length >= 10 }?.let { parse("yyyy-MM-dd HH", it.substring(0, 10) + " 12") }?.let { return it }
            return null
        }
    }
}
