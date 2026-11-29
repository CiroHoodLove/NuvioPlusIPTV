package com.nuvio.tv.livetv.mui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.nuvio.tv.livetv.modern.ModernPrefs
import com.nuvio.tv.livetv.record.LiveTvNotice
import com.nuvio.tv.livetv.sports.CHIP_ALL
import com.nuvio.tv.livetv.sports.CHIP_LIVE
import com.nuvio.tv.livetv.sports.CHIP_MINE
import com.nuvio.tv.livetv.sports.ChannelMatch
import com.nuvio.tv.livetv.sports.GameState
import com.nuvio.tv.livetv.sports.League
import com.nuvio.tv.livetv.sports.Sport
import com.nuvio.tv.livetv.sports.SportsCatalog
import com.nuvio.tv.livetv.sports.SportsEvent
import com.nuvio.tv.livetv.sports.SportsLaunch
import com.nuvio.tv.livetv.sports.SportsPageQuery
import com.nuvio.tv.livetv.sports.SportsRepository
import com.nuvio.tv.livetv.sports.SportsViewModel
import com.nuvio.tv.livetv.sports.Standings
import com.nuvio.tv.livetv.sports.TeamInfo
import com.nuvio.tv.livetv.sports.cornerStatus
import com.nuvio.tv.livetv.sports.isMine
import com.nuvio.tv.livetv.sports.leagueColor
import com.nuvio.tv.livetv.sports.progressOf
import com.nuvio.tv.livetv.sports.sportsPageFor
import com.nuvio.tv.livetv.sports.startLabel
import com.nuvio.tv.livetv.sports.teamColor
import com.nuvio.tv.livetv.ui.formatClock
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val SIDE = 40.dp
private val CARD_H = 150.dp

/**
 * Modern Sports (Settings > Live TV > Look > Modern Interface), written from scratch for the design.
 * Views: My Sports / All Events / Live (games by day), Tables, All leagues; OK on a game opens its
 * drawer (channels that show it, replays and highlights, reminders, follow). It reads the same
 * scores, channel matching, tables, follows and videos as before (SportsViewModel / SportsRepository).
 */
@Composable
internal fun MuiSportsScreen(
    onOpenLive: () -> Unit,
    onReturnTo: (String) -> Unit,
    onOpenClassic: () -> Unit,
    viewModel: SportsViewModel = hiltViewModel(),
) {
    val vm = viewModel
    val events by vm.events.collectAsStateWithLifecycle()
    val known by vm.known.collectAsStateWithLifecycle()
    val matches by vm.matches.collectAsStateWithLifecycle()
    val follows by vm.follows.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val now by vm.now.collectAsStateWithLifecycle()
    val use24h by vm.use24h.collectAsStateWithLifecycle()
    val loading by vm.loading.collectAsStateWithLifecycle()
    val problem by vm.problem.collectAsStateWithLifecycle()
    val raw by vm.pageData.collectAsStateWithLifecycle()

    var day by rememberSaveable { mutableIntStateOf(0) }
    var chipSaved by rememberSaveable { mutableStateOf<String?>(null) }
    var sportPick by rememberSaveable { mutableStateOf<String?>(null) }
    var leaguePick by rememberSaveable { mutableStateOf<String?>(null) }
    var view by rememberSaveable { mutableStateOf("home") }
    var tableLeague by rememberSaveable { mutableStateOf<String?>(null) }
    var drawer by remember { mutableStateOf<SportsEvent?>(null) }
    var followOpen by remember { mutableStateOf(false) }

    val chip = chipSaved ?: if (follows.isEmpty) CHIP_ALL else CHIP_MINE
    val query = SportsPageQuery(day, chip, sportPick, null, leaguePick)
    LaunchedEffect(query) { vm.setPageQuery(query) }
    val data = sportsPageFor(query, raw)

    DisposableEffect(Unit) {
        vm.repo.setViewing(true)
        onDispose { vm.repo.setViewing(false) }
    }
    // A game opened from another page (the Calendar, a reminder): its drawer opens straight away.
    var origin by remember { mutableStateOf<SportsLaunch.Origin?>(null) }
    LaunchedEffect(known) {
        val id = SportsLaunch.takeOpenEvent()
        if (id != null) {
            origin = SportsLaunch.takeOpenFrom()
            drawer = known.firstOrNull { it.id == id } ?: events.firstOrNull { it.id == id }
        }
    }
    BackHandler(enabled = origin != null && drawer == null) { origin?.let { onReturnTo(it.route) } }

    fun watch(ev: SportsEvent, m: ChannelMatch) {
        SportsLaunch.openedFromSports(ev.id)
        vm.watch(m)
        onOpenLive()
    }

    MuiInstantScroll {
        Column(Modifier.fillMaxSize().background(Mui.Bg).padding(start = SIDE, end = SIDE, top = 24.dp, bottom = 16.dp)) {
            // ---- top bar
            LazyRow(Modifier.fillMaxWidth().height(60.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                item { MuiText("Sports", size = 28, weight = FontWeight.Bold, modifier = Modifier.padding(end = 18.dp)) }
                item { MuiPill("My Sports", view == "home" && chip == CHIP_MINE, onClick = { chipSaved = CHIP_MINE; view = "home"; sportPick = null; leaguePick = null }) }
                item { MuiPill("All Events", view == "home" && chip == CHIP_ALL, onClick = { chipSaved = CHIP_ALL; view = "home"; leaguePick = null }) }
                item {
                    val n = data?.sections?.liveCount ?: 0
                    MuiPill(if (n > 0) "Live · $n" else "Live", view == "home" && chip == CHIP_LIVE, onClick = { chipSaved = CHIP_LIVE; view = "home"; sportPick = null; leaguePick = null })
                }
                item { MuiPill("Tables", view == "tables", onClick = { view = "tables" }) }
                item { MuiPill("All leagues", view == "leagues", onClick = { view = "leagues" }) }
                item { MuiPill("Follow", false, onClick = { followOpen = true }) }
                item { MuiPill("Classic", false, onClick = onOpenClassic) }
            }
            Spacer(Modifier.height(12.dp))

            when (view) {
                "tables" -> MuiTables(vm, tableLeague, follows) { tableLeague = it }
                "leagues" -> MuiLeagues(vm, settings, follows,
                    onOpen = { l -> chipSaved = CHIP_ALL; sportPick = l.sport.name; leaguePick = l.id; view = "home" })
                else -> {
                    // sport tabs and league circles (All Events)
                    if (chip == CHIP_ALL && data != null && data.allSports.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                            item { MuiPill("All sports", data.allSport == null, onClick = { sportPick = null; leaguePick = null }) }
                            items(data.allSports) { s -> MuiPill(s.label, data.allSport == s.name, icon = s.icon, onClick = { sportPick = s.name; leaguePick = null }) }
                        }
                    }
                    if (chip == CHIP_ALL && data != null && data.sportLeagues.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                            item { LeagueCircle("All", null, data.league == null, onClick = { leaguePick = null }) }
                            items(data.sportLeagues) { l -> LeagueCircle(l.short, l, data.league == l.id, onClick = { leaguePick = l.id }) }
                            if (data.league != null) item { MuiPill("Table", false, onClick = { tableLeague = data.league; view = "tables" }) }
                        }
                    }
                    if (chip != CHIP_MINE) DayPills(vm.repo, day) { day = it }

                    val d = data
                    when {
                        d == null -> Note(if (loading) "Loading scores…" else (problem ?: "Loading…"))
                        chip == CHIP_MINE -> MyRows(d, follows, matches, now, use24h, settings.hideScores, onOpen = { drawer = it }, onFollow = { followOpen = true })
                        else -> Sections(d, follows, matches, now, use24h, settings.hideScores, problem, onOpen = { drawer = it })
                    }
                }
            }
        }
    }

    drawer?.let { ev ->
        MuiMatchDrawer(vm, ev, now, use24h, settings.hideScores,
            onClose = { drawer = null },
            onWatch = { m -> watch(ev, m) },
            onWatchHighlight = { m -> SportsLaunch.openedFromSports(ev.id); vm.playReplay(m) { onOpenLive() } })
    }
    if (followOpen) MuiFollow(vm, onClose = { followOpen = false })
}

// ------------------------------------------------------------------ small pieces

@Composable
private fun Note(text: String) {
    MuiText(text, size = 16, color = Mui.Dim, modifier = Modifier.padding(top = 24.dp))
}

@Composable
private fun DayPills(repo: SportsRepository, day: Int, onDay: (Int) -> Unit) {
    val fmt = remember { SimpleDateFormat("EEE d", Locale.getDefault()) }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        items((-1..SportsRepository.DAYS_AHEAD).toList()) { off ->
            val label = when (off) { 0 -> "Today"; 1 -> "Tomorrow"; -1 -> "Yesterday"; else -> fmt.format(Date(repo.dayStart(off))) }
            MuiPill(label, off == day, onClick = { onDay(off) })
        }
    }
}

@Composable
private fun LeagueCircle(text: String, league: League?, selected: Boolean, onClick: () -> Unit) {
    val accent = Mui.accent
    MuiFocusBox(Modifier.size(64.dp), shape = CircleShape, scale = 1.08f, onClick = onClick) { focused ->
        Box(
            Modifier.fillMaxSize().clip(CircleShape).background(if (league != null) leagueColor(league) else Mui.Raised)
                .drawBehind { if (selected && !focused) drawCircle(accent, radius = size.minDimension / 2f - 1.5.dp.toPx(), style = androidx.compose.ui.graphics.drawscope.Stroke(3.dp.toPx())) },
            contentAlignment = Alignment.Center,
        ) { MuiText(text.take(5), size = if (text.length > 3) 12 else 15, weight = FontWeight.Black, modifier = Modifier.padding(4.dp)) }
    }
}

@Composable
internal fun MuiTeamLogo(team: TeamInfo, size: Dp) {
    val c = teamColor(team)
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        if (!team.logo.isNullOrBlank()) {
            AsyncImage(model = team.logo, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
        } else {
            Box(Modifier.fillMaxSize().clip(CircleShape).background(c), contentAlignment = Alignment.Center) {
                MuiText(team.abbr.take(3), size = (size.value / 3.2f).toInt().coerceAtLeast(10), weight = FontWeight.Black)
            }
        }
    }
}

// ------------------------------------------------------------------ the games

@Composable
private fun Sections(
    d: com.nuvio.tv.livetv.sports.SportsPageData,
    follows: com.nuvio.tv.livetv.sports.SportsFollows,
    matches: Map<String, List<ChannelMatch>>,
    now: Long,
    use24h: Boolean,
    hideScores: Boolean,
    problem: String?,
    onOpen: (SportsEvent) -> Unit,
) {
    val s = d.sections
    val groups = listOf(
        "Live now" to s.live,
        "This week" to s.weekLong,
        "Coming up" to s.upcoming,
        "Finished" to s.finished,
    ).filter { it.second.isNotEmpty() }
    if (groups.isEmpty()) {
        Note(problem ?: "Nothing on for this day")
        return
    }
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        groups.forEach { (title, list) ->
            item(key = "h:$title") { MuiText("$title · ${list.size}", size = 20, weight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp)) }
            items(list.chunked(3), key = { "$title:${it.first().id}" }) { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    row.forEach { ev ->
                        MuiMatchCard(ev, now, use24h, hideScores, isMine(ev, follows), !matches[ev.id].isNullOrEmpty(), Modifier.weight(1f)) { onOpen(ev) }
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun MyRows(
    d: com.nuvio.tv.livetv.sports.SportsPageData,
    follows: com.nuvio.tv.livetv.sports.SportsFollows,
    matches: Map<String, List<ChannelMatch>>,
    now: Long,
    use24h: Boolean,
    hideScores: Boolean,
    onOpen: (SportsEvent) -> Unit,
    onFollow: () -> Unit,
) {
    val page = d.rows
    if (page == null || (page.heroes.isEmpty() && page.rows.isEmpty())) {
        Column(Modifier.padding(top = 24.dp)) {
            MuiText("Follow teams and leagues to build My Sports", size = 18, weight = FontWeight.SemiBold)
            MuiText("Their games, results and tables show up here.", size = 14, color = Mui.Dim, modifier = Modifier.padding(top = 4.dp, bottom = 14.dp))
            MuiPill("Follow teams", true, onClick = onFollow)
        }
        return
    }
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (page.heroes.isNotEmpty()) {
            item(key = "hero") {
                Column {
                    MuiText("On now and next", size = 20, weight = FontWeight.Bold)
                    Spacer(Modifier.height(10.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        items(page.heroes, key = { it.id }) { ev ->
                            MuiMatchCard(ev, now, use24h, hideScores, true, !matches[ev.id].isNullOrEmpty(), Modifier.width(380.dp)) { onOpen(ev) }
                        }
                    }
                }
            }
        }
        items(page.rows, key = { it.key }) { row ->
            Column {
                MuiText(row.title, size = 20, weight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                val state = rememberLazyListState(initialFirstVisibleItemIndex = row.startIndex)
                LazyRow(state = state, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(row.events, key = { it.id }) { ev ->
                        MuiMatchCard(ev, now, use24h, hideScores, true, !matches[ev.id].isNullOrEmpty(), Modifier.width(380.dp)) { onOpen(ev) }
                    }
                }
            }
        }
    }
}

/** A game as a card: team colours as a soft glow, both logos, the score (or the time), and a time bar while live. */
@Composable
internal fun MuiMatchCard(
    ev: SportsEvent,
    now: Long,
    use24h: Boolean,
    hideScores: Boolean,
    mine: Boolean,
    onChannels: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val league = SportsCatalog.league(ev.leagueId)
    val sport = league?.sport ?: Sport.OTHER
    val sides = ev.ordered(sport)
    val two = sides.size == 2
    val c1 = if (two) teamColor(sides[0].team) else leagueColor(league)
    val c2 = if (two) teamColor(sides[1].team) else leagueColor(league)
    MuiFocusBox(modifier.height(CARD_H), shape = RoundedCornerShape(18.dp), scale = 1.03f, onClick = onClick) { focused ->
        Box(
            Modifier.fillMaxSize().clip(RoundedCornerShape(18.dp)).background(if (focused) Mui.Raised else Mui.Card)
                .drawBehind {
                    if (ModernPrefs.cardGradient) {
                        drawRect(Brush.horizontalGradient(listOf(c1.copy(alpha = 0.5f), Color.Transparent, c2.copy(alpha = 0.5f))))
                    }
                }
        ) {
            if (focused && ModernPrefs.scaleOn && ModernPrefs.cardGradient) MeshGlow(c1, c2)
            Column(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.clip(RoundedCornerShape(6.dp)).background(leagueColor(league)).padding(horizontal = 7.dp, vertical = 2.dp)) {
                        MuiText(league?.short ?: "", size = 11, weight = FontWeight.Black)
                    }
                    if (mine) MuiText("  ★", size = 13, color = Mui.accent)
                    Spacer(Modifier.weight(1f))
                    if (ev.state == GameState.LIVE) { MuiLiveTag(); Spacer(Modifier.width(6.dp)) }
                    MuiText(cornerStatus(ev, use24h, hideScores), size = 12, color = Mui.Dim)
                }
                if (two) {
                    Row(Modifier.weight(1f).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        TeamBlock(sides[0].team, Modifier.weight(1f))
                        val score = ev.hasScore && !hideScores
                        MuiText(
                            if (score) "${sides[0].score} - ${sides[1].score}" else if (ev.state == GameState.PRE) startLabel(ev, use24h) else "vs",
                            size = if (score) 26 else 18, weight = FontWeight.Black, modifier = Modifier.padding(horizontal = 6.dp),
                        )
                        TeamBlock(sides[1].team, Modifier.weight(1f))
                    }
                } else {
                    Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.Center) {
                        MuiText(ev.title, size = 20, weight = FontWeight.Bold, maxLines = 2)
                        if (!ev.subtitle.isNullOrBlank()) MuiText(ev.subtitle, size = 13, color = Mui.Dim)
                        MuiText(listOfNotNull(sport.icon + " " + sport.label, ev.note).joinToString(" · "), size = 12, color = Mui.Dim)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (ev.state == GameState.LIVE) MuiProgress(progressOf(ev, now), Modifier.weight(1f), height = 3.dp)
                    else Spacer(Modifier.weight(1f))
                    if (onChannels) MuiText("  ● On your channels", size = 11, color = Color(0xFF4CD08A))
                }
            }
        }
    }
}

@Composable
private fun TeamBlock(team: TeamInfo, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        MuiTeamLogo(team, 54.dp)
        MuiText(team.name, size = 12, color = Color(0xFFE6E8EC), modifier = Modifier.padding(top = 2.dp))
    }
}

/** The optional animated glow behind the focused card: two soft colour spots drifting. Drawn only for the card in focus. */
@Composable
private fun MeshGlow(c1: Color, c2: Color) {
    val t = rememberInfiniteTransition(label = "mesh")
    val p by t.animateFloat(0f, 1f, infiniteRepeatable(tween(5200, easing = LinearEasing), RepeatMode.Reverse), label = "meshP")
    Box(
        Modifier.fillMaxSize().drawBehind {
            val r = size.width * 0.55f
            val a = Offset(size.width * (0.15f + 0.3f * p), size.height * (0.25f + 0.2f * p))
            val b = Offset(size.width * (0.85f - 0.3f * p), size.height * (0.75f - 0.2f * p))
            drawCircle(Brush.radialGradient(listOf(c1.copy(alpha = 0.38f), Color.Transparent), center = a, radius = r), r, a)
            drawCircle(Brush.radialGradient(listOf(c2.copy(alpha = 0.38f), Color.Transparent), center = b, radius = r), r, b)
        }
    )
}

// ------------------------------------------------------------------ the game drawer

@Composable
private fun MuiMatchDrawer(
    vm: SportsViewModel,
    ev: SportsEvent,
    now: Long,
    use24h: Boolean,
    hideScores: Boolean,
    onClose: () -> Unit,
    onWatch: (ChannelMatch) -> Unit,
    onWatchHighlight: (ChannelMatch) -> Unit,
) {
    val matches by vm.matches.collectAsStateWithLifecycle()
    val vod by vm.repo.vodMatches.collectAsStateWithLifecycle()
    val vids by vm.repo.videoMatches.collectAsStateWithLifecycle()
    val follows by vm.follows.collectAsStateWithLifecycle()
    DisposableEffect(ev.id) {
        vm.repo.openGame(ev)
        onDispose { vm.repo.closeGame(ev.id) }
    }
    val league = SportsCatalog.league(ev.leagueId)
    val sport = league?.sport ?: Sport.OTHER
    val sides = ev.ordered(sport)
    val live = matches[ev.id].orEmpty().sortedByDescending { it.score }
    val replays = (vod[ev.id].orEmpty() + vids[ev.id].orEmpty())
    val best = live.firstOrNull()
    val reminded = follows.reminders.any { it.eventId == ev.id }

    MuiMenu(
        title = if (sides.size == 2) "${sides[0].team.name} ${if (sport.homeFirst) "v" else "at"} ${sides[1].team.name}" else ev.title,
        subtitle = listOfNotNull(league?.name, cornerStatus(ev, use24h, hideScores)).joinToString(" · "),
        onClose = onClose,
        wide = true,
        header = {
            Column(Modifier.padding(bottom = 10.dp)) {
                if (sides.size == 2) {
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Mui.Card).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        TeamBlock(sides[0].team, Modifier.weight(1f))
                        val score = ev.hasScore && !hideScores
                        MuiText(if (score) "${sides[0].score} - ${sides[1].score}" else startLabel(ev, use24h), size = if (score) 30 else 20, weight = FontWeight.Black)
                        TeamBlock(sides[1].team, Modifier.weight(1f))
                    }
                } else {
                    if (!ev.subtitle.isNullOrBlank()) MuiText(ev.subtitle, size = 14, color = Mui.Dim)
                    if (!ev.about.isNullOrBlank()) MuiText(ev.about, size = 13, color = Mui.Dim, maxLines = 4, modifier = Modifier.padding(top = 4.dp))
                    ev.sessions.take(6).forEach { s ->
                        MuiText("${s.label} · ${formatClock(s.startMs, use24h)}", size = 13, color = if (s.race) Mui.accent else Mui.Dim, modifier = Modifier.padding(top = 2.dp))
                    }
                    ev.standings.take(8).forEach { st ->
                        MuiText("${st.pos}  ${st.name}  ${st.detail ?: ""}", size = 13, color = Color(0xFFE6E8EC), modifier = Modifier.padding(top = 2.dp))
                    }
                }
            }
        },
        items = buildList {
            if (ev.state != GameState.POST) {
                add(MuiItem("On your channels", header = true))
                if (live.isEmpty()) add(MuiItem("None of your channels show this yet", header = true))
                live.take(12).forEach { m ->
                    add(MuiItem(m.channel.name, hint = listOfNotNull(m.how, m.quality).joinToString(" · "), logo = m.channel.logo) { onWatch(m) })
                }
                if (best != null && best.catchup && ev.state == GameState.LIVE) {
                    add(MuiItem("Watch from the start", hint = best.channel.name) {
                        if (vm.watchFromStart(ev, best)) { SportsLaunch.openedFromSports(ev.id); onWatch(best) }
                    })
                }
                if (best != null) {
                    add(MuiItem("Record", hint = best.channel.name) { LiveTvNotice.show(vm.record(ev, best, league?.minutes ?: 180)); onClose() })
                }
                if (ev.state == GameState.PRE) {
                    add(MuiItem(if (reminded) "Reminder on · tap to remove" else "Remind me") { vm.repo.toggleReminder(ev) })
                }
            } else {
                add(MuiItem("Replays and highlights", header = true))
                if (replays.isEmpty()) add(MuiItem("Looking for videos…", header = true))
                replays.take(14).forEach { m ->
                    add(MuiItem(m.channel.name, hint = m.how) { onWatchHighlight(m) })
                }
            }
            if (sides.size == 2) {
                sides.forEach { s ->
                    val on = follows.followedTeam(s.team) != null
                    add(MuiItem(if (on) "Unfollow ${s.team.name}" else "Follow ${s.team.name}", selected = on) { vm.repo.toggleTeam(s.team) })
                }
            }
        },
    )
}

// ------------------------------------------------------------------ tables

@Composable
private fun MuiTables(
    vm: SportsViewModel,
    selected: String?,
    follows: com.nuvio.tv.livetv.sports.SportsFollows,
    onSelect: (String) -> Unit,
) {
    val leagues = remember(follows) {
        vm.repo.tableLeagues(follows).ifEmpty { vm.repo.activeLeagues().filter { vm.repo.mayHaveTable(it) }.take(30) }
    }
    val current = selected?.takeIf { id -> leagues.any { it.id == id } } ?: leagues.firstOrNull()?.id
    if (leagues.isEmpty()) { Note("No tables for your leagues yet. Follow a league or team first."); return }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        items(leagues, key = { it.id }) { l -> LeagueCircle(l.short, l, current == l.id, onClick = { onSelect(l.id) }) }
    }
    if (current == null) return
    val league = SportsCatalog.league(current)
    val st by produceState<Standings?>(null, current) {
        value = null
        value = vm.repo.standings(current)
    }
    MuiText(league?.name ?: "", size = 20, weight = FontWeight.Bold, modifier = Modifier.padding(bottom = 8.dp))
    val table = st
    if (table == null) { Note("Loading the table…"); return }
    val cols = table.columns.take(8)
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        table.groups.forEach { g ->
            if (table.groups.size > 1) item(key = "g:${g.name}") { MuiText(g.name, size = 15, color = Mui.Dim, weight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp, bottom = 2.dp)) }
            item(key = "c:${g.name}") {
                Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp)) {
                    Spacer(Modifier.width(120.dp)); Spacer(Modifier.weight(1f))
                    cols.forEach { MuiText(it.label, size = 12, color = Mui.Dim, modifier = Modifier.width(58.dp), weight = FontWeight.SemiBold) }
                }
            }
            items(g.rows, key = { "r:${g.name}:${it.id}" }) { r ->
                MuiFocusBox(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), scale = 1f) { focused ->
                    Row(
                        Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(12.dp)).background(if (focused) Mui.Raised else Mui.Card)
                            .drawBehind { r.zone?.let { drawRect(Color(it.color), size = androidx.compose.ui.geometry.Size(4.dp.toPx(), size.height)) } }
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MuiText("${r.pos}", size = 15, weight = FontWeight.Bold, modifier = Modifier.width(36.dp))
                        Box(Modifier.size(28.dp)) {
                            if (!r.logo.isNullOrBlank()) AsyncImage(model = r.logo, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                        }
                        Spacer(Modifier.width(12.dp))
                        MuiText(r.name, size = 15, weight = FontWeight.Medium, modifier = Modifier.weight(1f))
                        cols.forEach { c -> MuiText(r.values[c.key] ?: "", size = 14, modifier = Modifier.width(58.dp)) }
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------ all leagues

@Composable
private fun MuiLeagues(
    vm: SportsViewModel,
    settings: com.nuvio.tv.livetv.sports.SportsSettings,
    follows: com.nuvio.tv.livetv.sports.SportsFollows,
    onOpen: (League) -> Unit,
) {
    val grouped = remember(settings, follows) {
        val order = SportsCatalog.sportsOrder(settings)
        vm.repo.activeLeagues(settings, follows).filter { !it.guideOnly }.groupBy { it.sport }.toList()
            .sortedBy { order.indexOf(it.first).let { i -> if (i < 0) 99 else i } }
    }
    MuiText("OK opens a league · hold OK to pin it to your top bar", size = 13, color = Mui.Dim, modifier = Modifier.padding(bottom = 8.dp))
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        grouped.forEach { (sport, leagues) ->
            item(key = "s:${sport.name}") { MuiText("${sport.icon}  ${sport.label}", size = 20, weight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp)) }
            items(leagues.chunked(5), key = { "l:${it.first().id}" }) { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    row.forEach { l ->
                        val pinned = l.id in follows.pins
                        MuiFocusBox(Modifier.weight(1f).height(96.dp), shape = RoundedCornerShape(16.dp), scale = 1.04f,
                            onClick = { onOpen(l) }, onLong = { vm.repo.togglePin(l.id) }) { focused ->
                            Row(
                                Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp)).background(if (focused) Mui.Raised else Mui.Card).padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(Modifier.size(52.dp).clip(CircleShape).background(leagueColor(l)), contentAlignment = Alignment.Center) {
                                    MuiText(l.short.take(5), size = if (l.short.length > 3) 12 else 15, weight = FontWeight.Black)
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    MuiText(l.name, size = 14, weight = FontWeight.SemiBold, maxLines = 2)
                                    if (pinned) MuiText("★ Pinned", size = 11, color = Mui.accent)
                                }
                            }
                        }
                    }
                    repeat(5 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

// ------------------------------------------------------------------ follow

@Composable
private fun MuiFollow(vm: SportsViewModel, onClose: () -> Unit) {
    val follows by vm.follows.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    var league by remember { mutableStateOf<League?>(null) }
    val l = league
    if (l == null) {
        val order = remember(settings) { SportsCatalog.sportsOrder(settings) }
        val groups = remember(settings, follows) {
            vm.repo.activeLeagues(settings, follows).filter { it.espnPath != null }.groupBy { it.sport }.toList()
                .sortedBy { order.indexOf(it.first).let { i -> if (i < 0) 99 else i } }
        }
        MuiMenu(
            title = "Follow", subtitle = "Pick a league, then its teams", onClose = onClose, wide = true,
            items = buildList {
                groups.forEach { (sport, leagues) ->
                    add(MuiItem("${sport.icon}  ${sport.label}", header = true))
                    leagues.forEach { lg ->
                        val on = lg.id in follows.pins || follows.teams.any { it.leagueId == lg.id }
                        add(MuiItem(lg.name, hint = if (lg.id in follows.pins) "Pinned" else null, selected = on) { league = lg })
                    }
                }
            },
        )
        return
    }
    val teams by produceState<List<TeamInfo>?>(null, l.id) { value = runCatching { vm.teams(l) }.getOrDefault(emptyList()) }
    MuiMenu(
        title = l.name, subtitle = "Tap a team to follow it", onClose = { league = null }, wide = true,
        items = buildList {
            val pinned = l.id in follows.pins
            add(MuiItem(if (pinned) "Unpin ${l.short} from the top bar" else "Pin ${l.short} (follow every game)", selected = pinned) { vm.repo.togglePin(l.id) })
            val list = teams
            if (list == null) add(MuiItem("Loading teams…", header = true))
            list?.forEach { t ->
                val on = follows.followedTeam(t) != null
                add(MuiItem(t.name, logo = null, selected = on) { vm.repo.toggleTeam(t) })
            }
        },
    )
}
