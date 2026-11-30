@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.nuvio.tv.livetv.mui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Icon
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.tv.livetv.model.ChannelGroup
import com.nuvio.tv.livetv.model.EpgProgram
import com.nuvio.tv.livetv.model.LiveChannel
import com.nuvio.tv.livetv.record.LiveTvNotice
import com.nuvio.tv.livetv.ui.KeepScreenAwake
import com.nuvio.tv.livetv.ui.LivePlayerSurface
import com.nuvio.tv.livetv.ui.LiveTvFullscreen
import com.nuvio.tv.livetv.ui.LiveTvViewModel
import com.nuvio.tv.livetv.ui.PauseLiveTvInBackground
import com.nuvio.tv.livetv.ui.aspectModeOf
import com.nuvio.tv.livetv.ui.formatClock
import kotlinx.coroutines.delay

private val SIDE = 40.dp

/**
 * Modern Live TV (Settings > Live TV > Look > Modern Interface). Written from scratch for this
 * design: Channels (categories | numbered channels | preview) and Guide (timeline) tabs, and its
 * own full screen. It only reads Live TV's data (channels, guide, favorites, playback).
 *
 * Remote:
 *   OK on a category: shows it and jumps to its first channel     Long OK on a category: category options
 *   OK on a channel: plays it in the preview; OK again: full screen   Long OK on a channel: channel options
 *   Full screen: see [MuiPlayer].
 */
@Composable
internal fun MuiLiveTvScreen(
    onOpenSettings: () -> Unit,
    onOpenRecordings: () -> Unit,
    onOpenMultiview: () -> Unit,
    onOpenClassic: () -> Unit,
    onReturnTo: (String) -> Unit,
    onReturnToSports: () -> Unit,
    viewModel: LiveTvViewModel = hiltViewModel(),
) {
    val vm = viewModel
    val ui by vm.uiState.collectAsStateWithLifecycle()
    val pb by vm.playbackState.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val user by vm.userState.collectAsStateWithLifecycle()
    val programs by vm.programs.collectAsStateWithLifecycle()
    val now by vm.now.collectAsStateWithLifecycle()
    val all by vm.displayChannels.collectAsStateWithLifecycle()
    val shapes by vm.pictureShapes.collectAsStateWithLifecycle()

    var full by remember { mutableStateOf(false) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var channelMenu by remember { mutableStateOf<LiveChannel?>(null) }
    var groupMenu by remember { mutableStateOf<ChannelGroup?>(null) }
    var pinFor by remember { mutableStateOf<ChannelGroup?>(null) }
    var toolsOpen by remember { mutableStateOf(false) }
    var searchOpen by remember { mutableStateOf(false) }
    // Set by the category list: the group whose first channel should take the focus once it has loaded.
    var jumpGroup by remember { mutableStateOf<String?>(null) }
    var focusKey by remember { mutableStateOf<String?>(null) }
    var groupFocusTick by remember { mutableIntStateOf(0) }
    var groupRestoreTick by remember { mutableIntStateOf(0) }
    var lastChannel by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        vm.playback.attach()
        onDispose { vm.playback.detach() }
    }
    PauseLiveTvInBackground(vm.playback)
    KeepScreenAwake(pb.channelKey != null)
    LaunchedEffect(full) { LiveTvFullscreen.active.value = full }
    DisposableEffect(Unit) { onDispose { LiveTvFullscreen.active.value = false } }

    val playing = remember(pb.channelKey, all) { pb.channelKey?.let { k -> all.firstOrNull { it.key == k } } }
    var previewRect by remember { mutableStateOf<Rect?>(null) }
    var rootPos by remember { mutableStateOf(Offset.Zero) }
    val density = LocalDensity.current

    fun goFull() {
        if (playing == null && pb.channelKey == null) return
        vm.markFullscreenOpened()
        full = true
    }

    fun exitFull() {
        full = false
        val recordingReturn = com.nuvio.tv.livetv.record.RecordingLaunch.takeReturn()
        if (recordingReturn != null || vm.catchup.value?.recordingId != null) {
            vm.stopRecordingPlayback()
            if (recordingReturn != null) onReturnTo(recordingReturn)
        } else if (com.nuvio.tv.livetv.sports.SportsLaunch.takeReturnToSports()) {
            onReturnToSports()
        }
    }

    // Opening: a full screen request from Sports / Home / Reminders, a recording or replay, the
    // "start in full screen" setting, or "resume the last channel in the preview".
    LaunchedEffect(Unit) {
        if (LiveTvFullscreen.pending) {
            LiveTvFullscreen.pending = false
            com.nuvio.tv.livetv.record.RecordingLaunch.take()?.let { r ->
                if (!vm.playRecording(r.recordingId, r.fromStart, r.poster)) {
                    LiveTvNotice.show("That recording can't be played")
                    com.nuvio.tv.livetv.record.RecordingLaunch.takeReturn()?.let { onReturnTo(it) }
                    return@LaunchedEffect
                }
            }
            com.nuvio.tv.livetv.sports.SportsLaunch.takeCatchup()?.let { c ->
                vm.channelByKey(c.channelKey)?.let { ch -> vm.playCatchup(ch, c.program) }
            }
            full = true
            return@LaunchedEffect
        }
        com.nuvio.tv.livetv.sports.SportsLaunch.takeCatchup()?.let { c ->
            val ch = vm.channelByKey(c.channelKey)
            if (ch != null && vm.playCatchup(ch, c.program)) { full = true; return@LaunchedEffect }
        }
        if (vm.playbackState.value.channelKey == null) {
            val auto = vm.autoPlayCandidate()
            if (auto != null) { vm.preview(auto); full = true; return@LaunchedEffect }
            vm.resumeCandidate()?.let { vm.preview(it) }
        }
    }
    val requests by LiveTvFullscreen.requests.collectAsStateWithLifecycle()
    LaunchedEffect(requests) {
        if (requests > 0 && LiveTvFullscreen.pending) {
            LiveTvFullscreen.pending = false
            full = true
        }
    }

    MuiScale(designWidthDp = if (full) 1280f else 1200f) {
    Box(Modifier.fillMaxSize().background(if (full) Color.Black else Mui.Bg).onGloballyPositioned { rootPos = it.positionInWindow() }) {
        Box(Modifier.fillMaxSize()) {
            if (!full) {
                MuiBrowse(
                    vm = vm, ui = ui, programs = programs, now = now, use24h = settings.use24HourClock,
                    favorites = user.favorites, playing = playing, videoHeight = pb.videoHeight, tab = tab,
                    focusKey = focusKey, onFocusKeyUsed = { focusKey = null },
                    jumpGroup = jumpGroup, onJumpUsed = { jumpGroup = null },
                    groupFocusTick = groupFocusTick,
                    groupRestoreTick = groupRestoreTick,
                    onChannelFocus = { lastChannel = it },
                    onTab = { tab = it },
                    onSearch = { searchOpen = true },
                    onTools = { toolsOpen = true },
                    onPickGroup = { g ->
                        if (g.locked) pinFor = g else { vm.selectGroup(g.id); jumpGroup = g.id }
                    },
                    onGroupMenu = { groupMenu = it },
                    onChannelOk = { ch -> if (pb.channelKey == ch.key) goFull() else vm.preview(ch) },
                    onChannelMenu = { channelMenu = it },
                    onWatch = { ch -> if (pb.channelKey != ch.key) vm.preview(ch); goFull() },
                    onMounted = { focusKey = playing?.key; groupFocusTick++ },
                    onPreviewRect = { previewRect = it },
                )
            }
            val r = previewRect
            val videoModifier = when {
                full -> Modifier.fillMaxSize()
                tab == 0 && r != null -> Modifier
                    .offset { IntOffset((r.left - rootPos.x).roundToInt(), (r.top - rootPos.y).roundToInt()) }
                    .size(with(density) { r.width.toDp() }, with(density) { r.height.toDp() })
                else -> Modifier.size(1.dp)
            }
            LivePlayerSurface(
                player = vm.playback.player,
                useSurfaceView = true,
                modifier = videoModifier,
                onAttached = { vm.playback.onSurfaceAttached() },
                aspectMode = if (full) aspectModeOf(settings.aspectMode) else null,
                pictureShape = com.nuvio.tv.livetv.player.PictureShape.of(pb.channelKey?.let { shapes[it] }),
            )
            if (full) {
                MuiPlayer(
                    vm = vm, channel = playing, pb = pb, programs = programs, now = now,
                    isFavorite = playing?.key in user.favorites,
                    menuOpen = channelMenu != null,
                    barStyle = settings.modernFullBar, use24h = settings.use24HourClock,
                    onExit = { exitFull() },
                    onGuide = { full = false; tab = 1 },
                    onOptions = { channelMenu = it },
                )
            }
        }

        channelMenu?.let { ch ->
            MuiChannelOptions(vm, ch, isFavorite = ch.key in user.favorites, channels = ui.channels, groupId = ui.selectedGroupId,
                onWatchFull = { goFull() }, onClose = { channelMenu = null; focusKey = lastChannel ?: playing?.key })
        }
        groupMenu?.let { g -> MuiCategoryOptions(vm, g, onClose = { groupMenu = null; groupRestoreTick++ }) }
        pinFor?.let { g ->
            MuiTextPrompt(
                title = "Enter PIN", initial = "", numeric = true, secret = true,
                hint = g.title,
                onDone = { pin ->
                    if (vm.unlockGroup(g, pin)) { vm.selectGroup(g.id); jumpGroup = g.id; pinFor = null }
                    else LiveTvNotice.show("Wrong PIN")
                },
                onClose = { pinFor = null },
            )
        }
        if (searchOpen) {
            MuiTextPrompt(
                title = "Search channels", initial = ui.searchQuery,
                onDone = { q ->
                    searchOpen = false
                    if (q.isBlank()) vm.leaveSearch() else { vm.setSearchQuery(q); jumpGroup = ChannelGroup.SEARCH }
                },
                onClose = { searchOpen = false },
            )
        }
        if (toolsOpen) {
            MuiMenu(
                title = "Live TV", subtitle = "Tools", onClose = { toolsOpen = false },
                items = listOf(
                    MuiItem("Live TV settings") { toolsOpen = false; onOpenSettings() },
                    MuiItem("Recordings") { toolsOpen = false; onOpenRecordings() },
                    MuiItem("Multiview") { toolsOpen = false; onOpenMultiview() },
                    MuiItem("Refresh playlists and guide") { toolsOpen = false; vm.refresh() },
                    MuiItem("Classic Live TV", hint = "The original screen, with every old tool") { toolsOpen = false; onOpenClassic() },
                ),
            )
        }
    }
    }
}

@Composable
private fun MuiBrowse(
    vm: LiveTvViewModel,
    ui: com.nuvio.tv.livetv.ui.LiveTvUiState,
    programs: Map<String, List<EpgProgram>>,
    now: Long,
    use24h: Boolean,
    favorites: List<String>,
    playing: LiveChannel?,
    videoHeight: Int,
    tab: Int,
    focusKey: String?,
    onFocusKeyUsed: () -> Unit,
    jumpGroup: String?,
    onJumpUsed: () -> Unit,
    groupFocusTick: Int,
    groupRestoreTick: Int,
    onChannelFocus: (String) -> Unit,
    onTab: (Int) -> Unit,
    onSearch: () -> Unit,
    onTools: () -> Unit,
    onPickGroup: (ChannelGroup) -> Unit,
    onGroupMenu: (ChannelGroup) -> Unit,
    onChannelOk: (LiveChannel) -> Unit,
    onChannelMenu: (LiveChannel) -> Unit,
    onWatch: (LiveChannel) -> Unit,
    onMounted: () -> Unit,
    onPreviewRect: (Rect) -> Unit,
) {
    val channelState = rememberLazyListState()
    val groupState = rememberLazyListState()
    val channelReq = remember { FocusRequester() }
    val groupReq = remember { FocusRequester() }
    val tabReq0 = remember { FocusRequester() }
    val tabReq1 = remember { FocusRequester() }

    // On arriving (also when coming back from full screen): show the playing channel's group and
    // put the focus on that channel, or on the current category when nothing plays.
    LaunchedEffect(Unit) {
        playing?.let { ch -> vm.groupToShow(ch)?.let { vm.selectGroup(it) } }
        onMounted()
    }
    // OK on a category: once its channels are in, jump to the first one.
    LaunchedEffect(jumpGroup, ui.selectedGroupId, ui.channels) {
        if (jumpGroup != null && ui.selectedGroupId == jumpGroup && ui.channels.isNotEmpty()) {
            channelState.scrollToItem(0)
            onJumpUsed()
            delay(60)
            repeat(6) {
                if (runCatching { channelReq.requestFocus() }.isSuccess) return@LaunchedEffect
                delay(60)
            }
        }
    }
    LaunchedEffect(jumpGroup) { if (jumpGroup != null) channelState.scrollToItem(0) }
    // Focus a given channel (the playing one on arrival).
    LaunchedEffect(focusKey, ui.channels) {
        val key = focusKey ?: return@LaunchedEffect
        val idx = ui.channels.indexOfFirst { it.key == key }
        if (idx < 0) return@LaunchedEffect
        channelState.scrollToItem((idx - 3).coerceAtLeast(0))
        delay(80)
        repeat(6) {
            if (runCatching { channelReq.requestFocus() }.isSuccess) { onFocusKeyUsed(); return@LaunchedEffect }
            delay(60)
        }
        onFocusKeyUsed()
    }
    LaunchedEffect(groupFocusTick) {
        if (groupFocusTick > 0 && playing == null) {
            val idx = ui.groups.indexOfFirst { it.id == ui.selectedGroupId }.coerceAtLeast(0)
            groupState.scrollToItem((idx - 2).coerceAtLeast(0))
            delay(100)
            runCatching { groupReq.requestFocus() }
        }
    }

    LaunchedEffect(groupRestoreTick) {
        if (groupRestoreTick > 0) {
            delay(80)
            runCatching { groupReq.requestFocus() }
        }
    }

    val clock = remember(now / 60_000L, use24h) {
        SimpleDateFormat(if (use24h) "EEE d MMM · HH:mm" else "EEE d MMM · h:mm a", Locale.getDefault()).format(Date(now))
    }
    val groups = remember(ui.groups, ui.selectedGroupId) {
        ui.groups.filter { it.id != ChannelGroup.SEARCH || it.id == ui.selectedGroupId }
    }
    // Design frame: content starts 12 after the rail and stops 48 before the right edge; the pills
    // sit 27 from the top and the three cards run from y=106 to 28 above the bottom.
    Column(Modifier.fillMaxSize().padding(start = 12.dp, end = 48.dp, top = 27.dp, bottom = 28.dp)) {
        // ---- top bar: coming up from the lists always lands on the tab you are on
        Row(
            Modifier.fillMaxWidth().height(50.dp)
                .focusProperties { enter = { if (tab == 1) tabReq1 else tabReq0 } }
                .focusGroup(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MuiPill("Channels", selected = tab == 0, requester = tabReq0, vector = Icons.Filled.Tv, onClick = { onTab(0) })
            Spacer(Modifier.width(10.dp))
            MuiPill("Guide", selected = tab == 1, requester = tabReq1, vector = Icons.Filled.CalendarMonth, onClick = { onTab(1) })
            Spacer(Modifier.weight(1f))
            MuiRoundButton(Icons.Filled.Search, size = 44.dp, onClick = onSearch)
            Spacer(Modifier.width(8.dp))
            MuiRoundButton(Icons.Filled.Tune, size = 44.dp, onClick = onTools)
            Spacer(Modifier.width(20.dp))
            MuiText(clock, size = 17, weight = FontWeight.SemiBold, color = Mui.Dim)
        }
        Spacer(Modifier.height(if (tab == 1) 16.dp else 29.dp))

        if (tab == 1) {
            MuiGuide(
                vm = vm, channels = ui.channels, programs = programs, now = now, use24h = use24h,
                playingKey = playing?.key,
                groupTitle = groups.firstOrNull { it.id == ui.selectedGroupId }?.title ?: "",
                onWatch = onWatch, onChannelMenu = onChannelMenu,
            )
            return@Column
        }

        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(17.dp)) {
            // ---- categories
            Box(Modifier.weight(260f).fillMaxHeight().clip(RoundedCornerShape(26.dp)).background(Mui.Card)) {
                LazyColumn(
                    Modifier.fillMaxSize(), state = groupState,
                    contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 7.dp, bottom = 40.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    items(groups, key = { it.id }) { g ->
                        val selected = g.id == ui.selectedGroupId
                        CategoryRow(g, selected, if (selected) groupReq else null, onOk = { onPickGroup(g) }, onLong = { onGroupMenu(g) })
                    }
                }
                ListFade(Modifier.align(Alignment.BottomCenter))
            }

            // ---- channels
            Box(Modifier.weight(458f).fillMaxHeight().clip(RoundedCornerShape(26.dp)).background(Mui.Card)) {
                if (ui.channels.isEmpty()) {
                    MuiText(
                        if (!ui.hasSources) "Add a playlist in Live TV settings" else "No channels here",
                        size = 17, color = Mui.Dim, modifier = Modifier.padding(24.dp),
                    )
                }
                LazyColumn(
                    Modifier.fillMaxSize(), state = channelState,
                    contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 40.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    items(ui.channels, key = { it.key }) { ch ->
                        val isFirstOrTarget = if (focusKey != null) ch.key == focusKey else ch.key == ui.channels.first().key
                        ChannelRow(
                            ch = ch, list = programs[ch.key], now = now,
                            playing = ch.key == playing?.key, favorite = ch.key in favorites,
                            requester = if (isFirstOrTarget) channelReq else null,
                            onOk = { onChannelOk(ch) }, onLong = { onChannelMenu(ch) },
                            onFocus = { onChannelFocus(ch.key) },
                        )
                    }
                }
                ListFade(Modifier.align(Alignment.BottomCenter))
            }

            // ---- preview + info
            Box(Modifier.weight(387f).fillMaxHeight().clip(RoundedCornerShape(26.dp)).background(Mui.Card)) {
                PreviewInfo(
                    playing = playing, programs = programs, now = now, use24h = use24h,
                    quality = qualityLabel(videoHeight),
                    onOptions = { playing?.let(onChannelMenu) }, onRect = onPreviewRect,
                )
            }
        }
    }
}

/** 1080 / 720 / 4K label from the stream's height, or null when it is not known yet. */
internal fun qualityLabel(height: Int): String? = when {
    height >= 2000 -> "4K"
    height >= 1000 -> "1080p"
    height >= 700 -> "720p"
    height > 0 -> "${height}p"
    else -> null
}

/** The soft fade where the lists run off the bottom of their card. */
@Composable
private fun ListFade(modifier: Modifier = Modifier) {
    Box(
        modifier.fillMaxWidth().height(70.dp)
            .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Transparent, Mui.Card))),
    )
}

@Composable
private fun CategoryRow(
    g: ChannelGroup,
    selected: Boolean,
    requester: FocusRequester?,
    onOk: () -> Unit,
    onLong: () -> Unit,
) {
    MuiFocusBox(
        Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), scale = 1f, ring = false,
        requester = requester, onClick = onOk, onLong = onLong, fill = Mui.Raised,
    ) { focused ->
        val lit = selected || focused
        Row(
            Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(14.dp))
                .background(if (selected) Mui.Raised else Color.Transparent)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // The design keeps a 24 px slot here: a flag for countries, a globe for International,
            // and empty for Recents / Favorites so every name lines up.
            Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                when (g.id) {
                    ChannelGroup.FAVORITES, ChannelGroup.RECENT, ChannelGroup.ALL, ChannelGroup.SEARCH -> Unit
                    else -> MuiFlagFor(g.title, 24.dp)
                }
            }
            Spacer(Modifier.width(15.dp))
            MuiText(if (g.id == ChannelGroup.RECENT) "Recents" else g.title, size = 17, weight = FontWeight.SemiBold,
                color = if (lit) Mui.Text else Mui.Dim, modifier = Modifier.weight(1f))
            if (g.locked) Icon(Icons.Filled.Lock, null, tint = Mui.Dim, modifier = Modifier.padding(end = 6.dp).size(15.dp))
            MuiText("${g.count}", size = 16, weight = FontWeight.SemiBold, color = Mui.Dim)
        }
    }
}

@Composable
private fun ChannelRow(
    ch: LiveChannel,
    list: List<EpgProgram>?,
    now: Long,
    playing: Boolean,
    favorite: Boolean,
    requester: FocusRequester?,
    onOk: () -> Unit,
    onLong: () -> Unit,
    onFocus: () -> Unit,
) {
    val cur = list?.firstOrNull { now >= it.startMs && now < it.stopMs }
    MuiFocusBox(
        Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), scale = 1f, ring = false,
        requester = requester, onClick = onOk, onLong = onLong, fill = Mui.Raised,
        onFocusChange = { if (it) onFocus() },
    ) { focused ->
        Row(
            Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(14.dp))
                .background(if (playing) Mui.Raised else Color.Transparent)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MuiText("${ch.number}", size = 16, weight = FontWeight.Medium, color = Mui.Dim, modifier = Modifier.width(57.dp))
            MuiLogo(ch.logo, 42.dp)
            Spacer(Modifier.width(15.dp))
            Column(Modifier.weight(1f)) {
                MuiText(ch.name, size = 17, weight = FontWeight.SemiBold)
                if (cur != null) MuiText(cur.title, size = 15, color = Mui.Dim)
            }
            if (favorite) Icon(Icons.Filled.Star, null, tint = Mui.Star, modifier = Modifier.padding(start = 8.dp).size(20.dp))
            if (playing) Icon(Icons.Filled.Equalizer, null, tint = Mui.Text, modifier = Modifier.padding(start = 8.dp).size(24.dp))
        }
    }
}

@Composable
private fun PreviewInfo(
    playing: LiveChannel?,
    programs: Map<String, List<EpgProgram>>,
    now: Long,
    use24h: Boolean,
    quality: String?,
    onOptions: () -> Unit,
    onRect: (Rect) -> Unit,
) {
    Column(Modifier.fillMaxSize().padding(12.dp)) {
        // The video sits here (the screen draws it into this box).
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(14.dp)).background(Color.Black)
            .onGloballyPositioned { onRect(it.boundsInWindow()) }) {
            if (playing != null) MuiLiveTag(Modifier.align(Alignment.TopStart).padding(10.dp), dot = true, solid = true)
            if (playing != null && quality != null) {
                Box(Modifier.align(Alignment.BottomEnd).padding(10.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xCC000000))
                    .padding(horizontal = 9.dp, vertical = 3.dp)) { MuiText(quality, size = 16, weight = FontWeight.SemiBold) }
            }
        }
        Spacer(Modifier.height(14.dp))
        if (playing == null) {
            Column(Modifier.padding(horizontal = 6.dp)) {
                MuiText("Pick a channel to watch", size = 19, weight = FontWeight.Bold)
                MuiText("OK plays it here. OK again opens it full screen.", size = 16, color = Mui.Dim, maxLines = 2, modifier = Modifier.padding(top = 6.dp))
            }
            return@Column
        }
        val list = programs[playing.key]
        val cur = list?.firstOrNull { now >= it.startMs && now < it.stopMs }
        val next = list?.firstOrNull { it.startMs >= now && it !== cur }
        Row(Modifier.padding(horizontal = 0.dp), verticalAlignment = Alignment.Top) {
            Column(Modifier.width(75.dp).padding(start = 0.dp)) {
                if (cur != null) {
                    MuiText(formatClock(cur.startMs, use24h), size = 17, weight = FontWeight.SemiBold)
                    MuiLiveTag(Modifier.padding(top = 6.dp))
                }
            }
            Column(Modifier.weight(1f)) {
                MuiText(cur?.title ?: "No guide for this channel", size = 20, weight = FontWeight.Bold, maxLines = 2)
                MuiText(listOfNotNull(cur?.category, playing.name).joinToString(" · "), size = 16, color = Mui.Dim, modifier = Modifier.padding(top = 2.dp))
                if (cur != null) {
                    MuiProgress(cur.progress(now), Modifier.padding(top = 10.dp), height = 4.dp)
                    MuiText("${((cur.stopMs - now) / 60_000L).coerceAtLeast(0)} min left", size = 16, color = Mui.Dim, modifier = Modifier.padding(top = 6.dp))
                }
            }
        }
        if (next != null) {
            Box(Modifier.padding(top = 14.dp, bottom = 14.dp, start = 75.dp).fillMaxWidth().height(1.dp).background(Mui.Line))
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.width(75.dp)) {
                    MuiText(formatClock(next.startMs, use24h), size = 17, color = Mui.Dim, weight = FontWeight.SemiBold)
                    MuiNextTag(Modifier.padding(top = 6.dp))
                }
                Column(Modifier.weight(1f)) {
                    MuiText(next.title, size = 20, weight = FontWeight.Bold, color = Mui.Dim)
                    MuiText(next.category ?: "", size = 16, color = Mui.Dim, modifier = Modifier.padding(top = 2.dp))
                }
            }
        }
        Spacer(Modifier.weight(1f))
        Row(Modifier.padding(start = 6.dp, end = 4.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            MuiText("Hold OK for channel options", size = 16, color = Mui.Dim, maxLines = 2, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(12.dp))
            MuiPill("Options", selected = false, vector = Icons.Filled.MoreHoriz, height = 46.dp, off = Mui.Raised, onClick = onOptions)
        }
    }
}
