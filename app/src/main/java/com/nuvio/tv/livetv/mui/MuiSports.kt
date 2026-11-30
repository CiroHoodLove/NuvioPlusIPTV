@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.nuvio.tv.livetv.mui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.delay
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SportsBaseball
import androidx.compose.material.icons.filled.SportsBasketball
import androidx.compose.material.icons.filled.SportsCricket
import androidx.compose.material.icons.filled.SportsFootball
import androidx.compose.material.icons.filled.SportsGolf
import androidx.compose.material.icons.filled.SportsHockey
import androidx.compose.material.icons.filled.SportsMma
import androidx.compose.material.icons.filled.SportsMotorsports
import androidx.compose.material.icons.filled.SportsRugby
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.SportsTennis
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.graphics.lerp
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Leaderboard
import androidx.compose.material.icons.filled.Star
import com.nuvio.tv.livetv.sports.SportsFeeds
import com.nuvio.tv.livetv.sports.SportsLogoImage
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

private val CARD_H = 148.dp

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

    val sportsInBar = remember(settings, follows) {
        val active = vm.repo.activeLeagues(settings, follows).filter { !it.guideOnly }.map { it.sport }.toSet()
        SportsCatalog.sportsOrder(settings).filter { it in active }.take(5)
    }
    val clock = remember(now / 60_000L, use24h) {
        SimpleDateFormat(if (use24h) "EEE d MMM · HH:mm" else "EEE d MMM · h:mm a", Locale.getDefault()).format(Date(now))
    }

    MuiInstantScroll {
        MuiScale {
        // Design frame: content 12 after the rail, 48 before the right edge, pills 27 from the top.
        Column(Modifier.fillMaxSize().background(Mui.Bg).padding(start = 12.dp, end = 48.dp, top = 27.dp)) {
            // ---- top bar
            Row(Modifier.fillMaxWidth().height(50.dp), verticalAlignment = Alignment.CenterVertically) {
                LazyRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
                    item { MuiPill("My Sports", view == "home" && chip == CHIP_MINE, vector = Icons.Filled.Star, onClick = { chipSaved = CHIP_MINE; view = "home"; sportPick = null; leaguePick = null }) }
                    item { MuiPill("All Events", view == "home" && chip == CHIP_ALL && sportPick == null, vector = Icons.Filled.Schedule, onClick = { chipSaved = CHIP_ALL; view = "home"; sportPick = null; leaguePick = null }) }
                    item { MuiPill("Tables", view == "tables", vector = Icons.Filled.EmojiEvents, onClick = { view = "tables" }) }
                    items(sportsInBar, key = { it.name }) { sp ->
                        MuiPill(sp.label, view != "tables" && chip == CHIP_ALL && sportPick == sp.name, vector = sportVector(sp),
                            onClick = { chipSaved = CHIP_ALL; view = "home"; sportPick = sp.name; leaguePick = null })
                    }
                    item { MuiPill("Follow", false, vector = Icons.Filled.Edit, onClick = { followOpen = true }) }
                }
                Spacer(Modifier.width(16.dp))
                MuiText(clock, size = 17, weight = FontWeight.SemiBold, color = Mui.Dim)
                Spacer(Modifier.width(12.dp))
                MuiRoundButton(Icons.Filled.Tv, size = 44.dp, onClick = onOpenClassic)
            }
            Spacer(Modifier.height(24.dp))

            when (view) {
                "tables" -> MuiTables(vm, tableLeague, follows) { tableLeague = it }
                "leagues" -> MuiLeagues(vm, settings, follows, sportPick,
                    onOpen = { l -> chipSaved = CHIP_ALL; sportPick = l.sport.name; leaguePick = l.id; view = "home" })
                else -> {
                    if (chip != CHIP_MINE) DayPills(vm.repo, day) { day = it }

                    val d = data
                    when {
                        d == null -> Note(if (loading) "Loading scores…" else (problem ?: "Loading…"))
                        chip == CHIP_MINE -> MyRows(d, follows, matches, now, use24h, settings.hideScores, onOpen = { drawer = it }, onFollow = { followOpen = true },
                            onLeague = { l -> chipSaved = CHIP_ALL; sportPick = l.sport.name; leaguePick = l.id })
                        else -> Sections(d, matches, now, use24h, settings.hideScores, problem, onOpen = { drawer = it },
                            onLeague = { leaguePick = it.id },
                            onSeeAll = { view = "leagues" },
                            onTable = { id -> tableLeague = id; view = "tables" })
                    }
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
    LazyRow(horizontalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        items((-1..SportsRepository.DAYS_AHEAD).toList()) { off ->
            val label = when (off) { 0 -> "Today"; 1 -> "Tomorrow"; -1 -> "Yesterday"; else -> fmt.format(Date(repo.dayStart(off))) }
            MuiPill(label, off == day, height = 40.dp, onClick = { onDay(off) })
        }
    }
}

private fun sportVector(sp: Sport): ImageVector = when (sp) {
    Sport.FOOTBALL -> Icons.Filled.SportsSoccer
    Sport.AMERICAN_FOOTBALL -> Icons.Filled.SportsFootball
    Sport.BASKETBALL -> Icons.Filled.SportsBasketball
    Sport.HOCKEY -> Icons.Filled.SportsHockey
    Sport.BASEBALL -> Icons.Filled.SportsBaseball
    Sport.RUGBY, Sport.AUSSIE_RULES -> Icons.Filled.SportsRugby
    Sport.FIGHTING, Sport.WRESTLING -> Icons.Filled.SportsMma
    Sport.RACING -> Icons.Filled.SportsMotorsports
    Sport.GOLF -> Icons.Filled.SportsGolf
    Sport.TENNIS -> Icons.Filled.SportsTennis
    Sport.CRICKET -> Icons.Filled.SportsCricket
    else -> Icons.Filled.EmojiEvents
}

/** A league as the design's round badge: its colour, the logo (or its short name) and the name under it. */
@Composable
private fun LeagueBubble(league: League?, label: String, size: Dp, modifier: Modifier = Modifier, icon: ImageVector? = null, onLong: (() -> Unit)? = null, onClick: () -> Unit) {
    val base = if (league != null) leagueColor(league) else Mui.Raised
    val logo = league?.let { SportsFeeds.leagueLogos[it.id] }
    MuiFocusBox(modifier, shape = RoundedCornerShape(22.dp), scale = 1f, ring = false, onClick = onClick, onLong = onLong) { focused ->
        Column(
            Modifier.clip(RoundedCornerShape(22.dp)).background(if (focused) Mui.Raised else Color.Transparent).padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier.size(size).clip(CircleShape).background(
                    if (icon != null) Brush.verticalGradient(listOf(Mui.Raised, Mui.Raised))
                    else Brush.verticalGradient(listOf(lerp(base, Color.White, 0.12f), lerp(base, Color.Black, 0.35f)))
                ),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    icon != null -> Icon(icon, null, tint = Color.White, modifier = Modifier.size(size * 0.4f))
                    logo != null -> SportsLogoImage(logo, size * 0.62f, league?.name)
                    else -> MuiText(league?.short?.take(4) ?: label.take(3), size = if ((league?.short?.length ?: 3) > 3) 24 else 30, weight = FontWeight.Black)
                }
            }
            MuiText(label, size = 16, weight = FontWeight.SemiBold, color = if (icon != null || focused) Mui.Text else Color(0xFFB3B3B3),
                modifier = Modifier.padding(top = 10.dp).width(size + 36.dp), maxLines = 2)
        }
    }
}

@Composable
private fun LeagueCircle(text: String, league: League?, selected: Boolean, onClick: () -> Unit) {
    val logo = league?.let { SportsFeeds.leagueLogos[it.id] }
    MuiFocusBox(Modifier.size(56.dp), shape = CircleShape, scale = 1f, onClick = onClick) { focused ->
        Box(
            Modifier.fillMaxSize().clip(CircleShape)
                .background(if (league != null) leagueColor(league) else Mui.Raised)
                .drawBehind { if (selected && !focused) drawCircle(Color.White, radius = size.minDimension / 2f - 1.5.dp.toPx(), style = androidx.compose.ui.graphics.drawscope.Stroke(2.5.dp.toPx())) },
            contentAlignment = Alignment.Center,
        ) {
            if (logo != null) SportsLogoImage(logo, 34.dp, league?.name)
            else MuiText(text.take(5), size = if (text.length > 3) 12 else 16, weight = FontWeight.Black, modifier = Modifier.padding(4.dp))
        }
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

/**
 * The design's game gradient: the two team colours blend smoothly across the card (no dark band
 * in the middle), a little darker along the top and the bottom.
 */
internal fun Modifier.sportsGradient(c1: Color, c2: Color): Modifier = drawBehind {
    val w = size.width
    val h = size.height
    drawRect(
        Brush.linearGradient(
            listOf(lerp(c1, Color.Black, 0.12f), lerp(c2, Color.Black, 0.12f)),
            start = Offset(0f, h * 0.45f), end = Offset(w, h * 0.55f),
        )
    )
    drawRect(Brush.verticalGradient(colorStops = arrayOf(0f to Color.Black.copy(alpha = 0.4f), 0.5f to Color.Transparent, 0.78f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.28f))))
}

private fun channelNameOf(matches: Map<String, List<ChannelMatch>>, ev: SportsEvent): String? =
    matches[ev.id]?.firstOrNull()?.channel?.name

@Composable
private fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    MuiText(text, size = 24, weight = FontWeight.Bold, modifier = modifier)
}

@Composable
private fun LeagueHeader(league: League, onTable: (String) -> Unit) {
    val base = leagueColor(league)
    val logo = SportsFeeds.leagueLogos[league.id]
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(96.dp).clip(CircleShape).background(Brush.verticalGradient(listOf(lerp(base, Color.White, 0.12f), lerp(base, Color.Black, 0.35f)))),
            contentAlignment = Alignment.Center,
        ) {
            if (logo != null) SportsLogoImage(logo, 60.dp, league.name)
            else MuiText(league.short.take(4), size = 28, weight = FontWeight.Black)
        }
        Spacer(Modifier.width(22.dp))
        Column(Modifier.weight(1f)) {
            MuiText(league.name, size = 38, weight = FontWeight.Bold)
            MuiText(league.sport.label, size = 20, color = Mui.Dim)
        }
        MuiPill("Table", false, vector = Icons.Filled.EmojiEvents, onClick = { onTable(league.id) })
    }
}

@Composable
private fun LeagueTile(l: League, onClick: () -> Unit) {
    val base = leagueColor(l)
    val logo = SportsFeeds.leagueLogos[l.id]
    MuiFocusBox(Modifier.size(width = 182.dp, height = 74.dp), shape = RoundedCornerShape(18.dp), scale = 1f, onClick = onClick) { _ ->
        Box(
            Modifier.fillMaxSize().clip(RoundedCornerShape(18.dp))
                .background(Brush.linearGradient(listOf(lerp(base, Color.White, 0.1f), lerp(base, Color.Black, 0.4f)))),
            contentAlignment = Alignment.Center,
        ) {
            if (logo != null) SportsLogoImage(logo, 38.dp, l.name)
            else MuiText(l.short, size = 22, weight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp))
        }
    }
}

@Composable
private fun Sections(
    d: com.nuvio.tv.livetv.sports.SportsPageData,
    matches: Map<String, List<ChannelMatch>>,
    now: Long,
    use24h: Boolean,
    hideScores: Boolean,
    problem: String?,
    onOpen: (SportsEvent) -> Unit,
    onLeague: (League) -> Unit,
    onSeeAll: () -> Unit,
    onTable: (String) -> Unit,
) {
    val s = d.sections
    val groups = listOf(
        "Live matches" to s.live,
        "This week" to s.weekLong,
        "Upcoming events" to s.upcoming,
        "Finished" to s.finished,
    ).filter { it.second.isNotEmpty() }
    val leagueObj = d.league?.let { SportsCatalog.league(it) }
    val circles = d.allSport == Sport.FOOTBALL.name
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(18.dp), contentPadding = PaddingValues(bottom = 60.dp)) {
        if (leagueObj != null) item(key = "league-head") { LeagueHeader(leagueObj, onTable) }
        if (leagueObj == null && circles && d.sportLeagues.isNotEmpty()) item(key = "league-circles") {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(start = 6.dp)) {
                items(d.sportLeagues.take(7), key = { it.id }) { l -> LeagueBubble(l, l.name, 106.dp, Modifier.width(146.dp)) { onLeague(l) } }
                item { LeagueBubble(null, "See all", 106.dp, Modifier.width(146.dp), icon = Icons.Filled.ChevronRight, onClick = onSeeAll) }
            }
        }
        if (groups.isEmpty()) item(key = "none") { Note(problem ?: "Nothing on for this day") }
        groups.forEach { (title, list) ->
            item(key = "h:$title") {
                Column {
                    SectionTitle(title)
                    Spacer(Modifier.height(10.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                        items(list, key = { it.id }) { ev ->
                            MuiMatchCard(ev, now, use24h, hideScores, channelNameOf(matches, ev), Modifier.width(267.dp)) { onOpen(ev) }
                        }
                    }
                }
            }
        }
        if (leagueObj == null && !circles && d.sportLeagues.isNotEmpty()) item(key = "leagues") {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SectionTitle("Leagues", Modifier.weight(1f))
                    MuiPill("All leagues", false, height = 40.dp, onClick = onSeeAll)
                }
                Spacer(Modifier.height(10.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    items(d.sportLeagues, key = { it.id }) { l -> LeagueTile(l) { onLeague(l) } }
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
    onLeague: (League) -> Unit,
) {
    val page = d.rows
    val followed = remember(follows) {
        (follows.pins + follows.leagues.toList()).distinct().mapNotNull { SportsCatalog.league(it) }
    }
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(bottom = 60.dp)) {
        item(key = "followed") {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(start = 6.dp)) {
                items(followed, key = { it.id }) { l -> LeagueBubble(l, l.name, 106.dp, Modifier.width(146.dp)) { onLeague(l) } }
                item { LeagueBubble(null, "Follow more", 106.dp, Modifier.width(146.dp), icon = Icons.Filled.Add, onClick = onFollow) }
            }
        }
        if (page == null || (page.heroes.isEmpty() && page.rows.isEmpty())) {
            item(key = "empty") {
                Column(Modifier.padding(top = 10.dp)) {
                    MuiText("Follow teams and leagues to build My Sports", size = 20, weight = FontWeight.SemiBold)
                    MuiText("Their games, results and tables show up here.", size = 16, color = Mui.Dim, modifier = Modifier.padding(top = 4.dp, bottom = 14.dp))
                }
            }
            return@LazyColumn
        }
        if (page.heroes.isNotEmpty()) {
            item(key = "hero") {
                Column {
                    SectionTitle("Live matches")
                    Spacer(Modifier.height(10.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                        items(page.heroes, key = { it.id }) { ev ->
                            MuiMatchCard(ev, now, use24h, hideScores, channelNameOf(matches, ev), Modifier.width(267.dp)) { onOpen(ev) }
                        }
                    }
                }
            }
        }
        items(page.rows, key = { it.key }) { row ->
            Column {
                SectionTitle(row.title)
                Spacer(Modifier.height(10.dp))
                val state = rememberLazyListState(initialFirstVisibleItemIndex = row.startIndex)
                LazyRow(state = state, horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    items(row.events, key = { it.id }) { ev ->
                        MuiMatchCard(ev, now, use24h, hideScores, channelNameOf(matches, ev), Modifier.width(267.dp)) { onOpen(ev) }
                    }
                }
            }
        }
    }
}

/**
 * A game as the design's card: both team colours blended across, the league mark on top, both
 * crests, a LIVE tag while it is on; the name and the time and channel sit under the card.
 */
@Composable
internal fun MuiMatchCard(
    ev: SportsEvent,
    now: Long,
    use24h: Boolean,
    hideScores: Boolean,
    channelName: String?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val league = SportsCatalog.league(ev.leagueId)
    val sport = league?.sport ?: Sport.OTHER
    val sides = ev.ordered(sport)
    val two = sides.size == 2
    val c1 = if (two) teamColor(sides[0].team) else leagueColor(league)
    val c2 = if (two) teamColor(sides[1].team) else leagueColor(league)
    val logo = league?.let { SportsFeeds.leagueLogos[it.id] }
    val caption = if (two) "${sides[0].team.name} ${if (sport.homeFirst) "vs" else "at"} ${sides[1].team.name}" else ev.title
    val sub = listOfNotNull(startLabel(ev, use24h), channelName).joinToString(" · ")
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        MuiFocusBox(Modifier.fillMaxWidth().height(CARD_H), shape = RoundedCornerShape(22.dp), scale = 1f, onClick = onClick) { focused ->
            Box(
                Modifier.fillMaxSize().clip(RoundedCornerShape(22.dp)).background(Mui.Raised).sportsGradient(c1, c2)
            ) {
                if (focused && ModernPrefs.cardGradient && ModernPrefs.scaleOn) MeshGlow(c1, c2)
                if (ev.state == GameState.LIVE) MuiLiveTag(Modifier.align(Alignment.TopStart).padding(12.dp))
                if (logo != null) SportsLogoImage(logo, 28.dp, league?.name, Modifier.align(Alignment.TopCenter).padding(top = 12.dp).size(28.dp))
                else if (league != null) MuiText(league.short, size = 13, weight = FontWeight.Black, modifier = Modifier.align(Alignment.TopCenter).padding(top = 14.dp))
                if (two) {
                    Row(Modifier.fillMaxSize().padding(top = 30.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { MuiTeamLogo(sides[0].team, 78.dp) }
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { MuiTeamLogo(sides[1].team, 78.dp) }
                    }
                } else {
                    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp).padding(top = 30.dp), verticalArrangement = Arrangement.Center) {
                        MuiText(ev.title, size = 22, weight = FontWeight.Bold, maxLines = 2)
                        if (!ev.subtitle.isNullOrBlank()) MuiText(ev.subtitle, size = 15, color = Color(0xFFE6E8EC))
                    }
                }
            }
        }
        MuiText(caption, size = 19, weight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp), maxLines = 1)
        MuiText(sub, size = 15, color = Mui.Dim, modifier = Modifier.padding(top = 2.dp), maxLines = 1)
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
private fun StatusChip(text: String, color: Color) {
    Box(Modifier.clip(RoundedCornerShape(6.dp)).background(color.copy(alpha = 0.18f)).padding(horizontal = 9.dp, vertical = 2.dp)) {
        MuiText(text, size = 14, weight = FontWeight.Bold, color = color)
    }
}

/** One channel (or replay) that shows the game: logo tile, name and tag, details, and the Play pill. */
@Composable
private fun ChannelPlayRow(m: ChannelMatch, tag: String?, tagColor: Color, requester: FocusRequester?, onClick: () -> Unit) {
    MuiFocusBox(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), scale = 1f, ring = false, requester = requester, onClick = onClick) { focused ->
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Mui.Raised).padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MuiLogo(m.channel.logo, 48.dp, wide = 1.7f)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MuiText(m.channel.name, size = 21, weight = FontWeight.Bold, modifier = Modifier.weight(1f, fill = false))
                    if (tag != null) { Spacer(Modifier.width(10.dp)); StatusChip(tag, tagColor) }
                }
                MuiText(listOfNotNull(m.quality, m.how).joinToString(" · "), size = 17, color = Mui.Dim)
            }
            Spacer(Modifier.width(10.dp))
            Row(
                Modifier.height(46.dp).clip(RoundedCornerShape(50)).background(if (focused) Color.White else Color(0xFF383838)).padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.PlayArrow, null, tint = if (focused) Color.Black else Mui.Dim, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                MuiText("Play", size = 19, weight = FontWeight.Bold, color = if (focused) Color.Black else Mui.Dim)
            }
        }
    }
}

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
    val two = sides.size == 2
    val live = matches[ev.id].orEmpty().sortedByDescending { it.score }
    val replays = (vod[ev.id].orEmpty() + vids[ev.id].orEmpty())
    val best = live.firstOrNull()
    val reminded = follows.reminders.any { it.eventId == ev.id }
    val st by produceState<Standings?>(null, league?.id) { value = league?.let { runCatching { vm.repo.standings(it.id) }.getOrNull() } }
    val tableLine = remember(st, ev.id) {
        val t = st
        if (t == null || !two) null else {
            val rows = t.groups.flatMap { it.rows }
            val key = t.columns.lastOrNull()?.key
            sides.mapNotNull { sd -> rows.firstOrNull { it.name == sd.team.name || it.shortName == sd.team.name }?.let { r -> "${r.pos} ${r.shortName.ifBlank { r.name }}" + (key?.let { k -> r.values[k]?.let { v -> " $v" } } ?: "") } }
                .takeIf { it.size == 2 }?.joinToString(" · ")
        }
    }

    BackHandler(onBack = onClose)
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(40)
        runCatching { first.requestFocus() }
    }
    val slide = remember { Animatable(if (ModernPrefs.animationsOn) 1f else 0f) }
    LaunchedEffect(Unit) { if (slide.value > 0f) slide.animateTo(0f, tween(170)) }

    MuiScale {
    Box(Modifier.fillMaxSize().background(Mui.Scrim)) {
        LazyColumn(
            Modifier.align(Alignment.CenterEnd).graphicsLayer { translationX = slide.value * size.width }
                .fillMaxHeight().width(610.dp)
                .clip(RoundedCornerShape(topStart = 26.dp, bottomStart = 26.dp)).background(Mui.Card)
                .focusProperties { exit = { FocusRequester.Cancel } }
                .focusGroup(),
            contentPadding = PaddingValues(horizontal = 28.dp, vertical = 26.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                if (two) {
                    val c1 = teamColor(sides[0].team)
                    val c2 = teamColor(sides[1].team)
                    val logo = league?.let { SportsFeeds.leagueLogos[it.id] }
                    Box(Modifier.fillMaxWidth().height(138.dp).clip(RoundedCornerShape(22.dp)).sportsGradient(c1, c2)) {
                        Row(Modifier.fillMaxSize().padding(horizontal = 30.dp), verticalAlignment = Alignment.CenterVertically) {
                            MuiTeamLogo(sides[0].team, 70.dp)
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                if (ev.state == GameState.LIVE) MuiLiveTag(text = listOf("LIVE", ev.status).filter { !it.isNullOrBlank() }.joinToString(" · "))
                                else if (ev.state == GameState.PRE) MuiText(startLabel(ev, use24h), size = 17, weight = FontWeight.SemiBold, color = Color(0xFFE6E8EC))
                                if (ev.hasScore && !hideScores) MuiText("${sides[0].score} – ${sides[1].score}", size = 46, weight = FontWeight.Black)
                                else MuiText("vs", size = 30, weight = FontWeight.Black)
                                Row(
                                    Modifier.clip(RoundedCornerShape(50)).background(Color(0xCC000000)).padding(horizontal = 14.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (logo != null) { SportsLogoImage(logo, 20.dp, league?.name); Spacer(Modifier.width(8.dp)) }
                                    MuiText(league?.name ?: "", size = 17, weight = FontWeight.SemiBold)
                                }
                            }
                            MuiTeamLogo(sides[1].team, 70.dp)
                        }
                    }
                }
            }
            item {
                Column(Modifier.padding(top = 6.dp)) {
                    MuiText(if (two) "${sides[0].team.name} ${if (sport.homeFirst) "vs" else "at"} ${sides[1].team.name}" else ev.title, size = 32, weight = FontWeight.Bold, maxLines = 2)
                    MuiText(listOfNotNull(league?.name, ev.subtitle, cornerStatus(ev, use24h, hideScores).takeIf { !two }).joinToString(" · "), size = 19, color = Mui.Dim, modifier = Modifier.padding(top = 4.dp))
                    if (!two) {
                        if (!ev.about.isNullOrBlank()) MuiText(ev.about, size = 16, color = Mui.Dim, maxLines = 4, modifier = Modifier.padding(top = 6.dp))
                        ev.sessions.take(6).forEach { se ->
                            MuiText("${se.label} · ${formatClock(se.startMs, use24h)}", size = 16, color = if (se.race) Mui.Live else Mui.Dim, modifier = Modifier.padding(top = 2.dp))
                        }
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (ev.state == GameState.PRE) {
                        MuiPill(if (reminded) "Reminder on" else "Remind me", false, off = Mui.Raised, height = 46.dp, onClick = { vm.repo.toggleReminder(ev) })
                    }
                    if (best != null && ev.state != GameState.POST) {
                        MuiPill("Record", false, off = Mui.Raised, height = 46.dp, onClick = { LiveTvNotice.show(vm.record(ev, best, league?.minutes ?: 180)); onClose() })
                    }
                    if (best != null && best.catchup && ev.state == GameState.LIVE) {
                        MuiPill("From the start", false, off = Mui.Raised, height = 46.dp, onClick = {
                            if (vm.watchFromStart(ev, best)) { SportsLaunch.openedFromSports(ev.id); onWatch(best) }
                        })
                    }
                }
            }
            if (ev.state != GameState.POST) {
                item { MuiText("Watch on your channels", size = 22, weight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp)) }
                if (live.isEmpty()) item { MuiText("None of your channels show this yet", size = 17, color = Mui.Dim) }
                itemsIndexed(live.take(12)) { i, m ->
                    val sure = ev.state == GameState.LIVE && (m.sure || m.score >= (best?.score ?: 0) - 10)
                    ChannelPlayRow(
                        m, if (ev.state == GameState.LIVE) (if (sure) "BROADCASTING" else "MAYBE") else null,
                        if (sure) Color(0xFF3DDC84) else Color(0xFFF5B041),
                        if (i == 0) first else null,
                    ) { onWatch(m) }
                }
            } else {
                item { MuiText("Replays and highlights", size = 22, weight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp)) }
                if (replays.isEmpty()) item { MuiText("Looking for videos…", size = 17, color = Mui.Dim) }
                itemsIndexed(replays.take(14)) { i, m -> ChannelPlayRow(m, null, Mui.Dim, if (i == 0) first else null) { onWatchHighlight(m) } }
            }
            if (tableLine != null) item {
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Mui.Raised).padding(horizontal = 18.dp, vertical = 14.dp)) {
                    MuiText("Table", size = 18, color = Mui.Dim, modifier = Modifier.weight(1f))
                    MuiText(tableLine, size = 18, weight = FontWeight.Bold)
                }
            }
            if (two) item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 4.dp)) {
                    sides.forEach { sd ->
                        val on = follows.followedTeam(sd.team) != null
                        MuiPill(if (on) "Following ${sd.team.name}" else "Follow ${sd.team.name}", on, off = Mui.Raised, height = 42.dp, onClick = { vm.repo.toggleTeam(sd.team) })
                    }
                }
            }
            item { MuiText("Play starts the match in Live TV · Hold OK on a channel to preview in a window", size = 16, color = Mui.Dim, maxLines = 2, modifier = Modifier.padding(top = 8.dp)) }
        }
    }
    }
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
    sportName: String?,
    onOpen: (League) -> Unit,
) {
    val grouped = remember(settings, follows) {
        val order = SportsCatalog.sportsOrder(settings)
        vm.repo.activeLeagues(settings, follows).filter { !it.guideOnly }.groupBy { it.sport }.toList()
            .sortedBy { order.indexOf(it.first).let { i -> if (i < 0) 99 else i } }
    }
    val shown = remember(grouped, sportName) { grouped.filter { sportName == null || it.first.name == sportName } }
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp), contentPadding = PaddingValues(bottom = 60.dp)) {
        shown.forEach { (sport, leagues) ->
            item(key = "s:${sport.name}") {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp, bottom = 6.dp)) {
                    MuiText(if (sportName != null) "All ${sport.label.lowercase()} leagues" else sport.label, size = 24, weight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    MuiText("Hold OK to pin a league to the top bar", size = 16, color = Mui.Dim)
                }
            }
            val rows = leagues.chunked(7)
            rows.forEachIndexed { ri, row ->
                item(key = "l:${sport.name}:${row.first().id}") {
                    Column {
                        if (sportName != null) {
                            val label = when (ri) { 0 -> "Top leagues"; 1 -> if (sport == Sport.FOOTBALL) "Cups and Europe" else "More leagues"; else -> "More leagues" }
                            if (ri <= 1 || ri == 2) MuiText(label, size = 16, weight = FontWeight.SemiBold, color = Mui.Dim, modifier = Modifier.padding(top = 6.dp, bottom = 4.dp))
                        }
                        Row(Modifier.fillMaxWidth()) {
                            row.forEach { l ->
                                LeagueBubble(l, l.name, 92.dp, Modifier.weight(1f), onLong = { vm.repo.togglePin(l.id) }) { onOpen(l) }
                            }
                            repeat(7 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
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
