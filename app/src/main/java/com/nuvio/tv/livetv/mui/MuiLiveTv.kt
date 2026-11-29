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
private val PREVIEW_W = 440.dp
private val PREVIEW_H = 248.dp
private val CONTENT_TOP = 108.dp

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

    Box(Modifier.fillMaxSize().background(if (full) Color.Black else Mui.Bg)) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val previewX = maxWidth - SIDE - PREVIEW_W
            if (!full) {
                MuiBrowse(
                    vm = vm, ui = ui, programs = programs, now = now, use24h = settings.use24HourClock,
                    favorites = user.favorites, playing = playing, tab = tab,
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
                    previewX = previewX,
                )
            }
            val videoModifier = when {
                full -> Modifier.fillMaxSize()
                tab == 0 -> Modifier.offset(previewX, CONTENT_TOP).size(PREVIEW_W, PREVIEW_H)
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
            MuiChannelOptions(vm, ch, isFavorite = ch.key in user.favorites, onClose = { channelMenu = null; focusKey = lastChannel ?: playing?.key })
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

@Composable
private fun MuiBrowse(
    vm: LiveTvViewModel,
    ui: com.nuvio.tv.livetv.ui.LiveTvUiState,
    programs: Map<String, List<EpgProgram>>,
    now: Long,
    use24h: Boolean,
    favorites: List<String>,
    playing: LiveChannel?,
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
    previewX: androidx.compose.ui.unit.Dp,
) {
    val channelState = rememberLazyListState()
    val groupState = rememberLazyListState()
    val channelReq = remember { FocusRequester() }
    val groupReq = remember { FocusRequester() }
    val firstTabReq = remember { FocusRequester() }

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

    Column(Modifier.fillMaxSize().padding(start = SIDE, end = SIDE, top = 24.dp, bottom = 24.dp)) {
        // ---- top bar
        Row(Modifier.fillMaxWidth().height(60.dp), verticalAlignment = Alignment.CenterVertically) {
            MuiText("Live TV", size = 28, weight = FontWeight.Bold)
            Spacer(Modifier.width(28.dp))
            MuiPill("Channels", selected = tab == 0, requester = firstTabReq, onClick = { onTab(0) })
            Spacer(Modifier.width(10.dp))
            MuiPill("Guide", selected = tab == 1, onClick = { onTab(1) })
            Spacer(Modifier.weight(1f))
            MuiPill("Search", selected = false, onClick = onSearch)
            Spacer(Modifier.width(10.dp))
            MuiPill("Tools", selected = false, onClick = onTools)
        }
        Spacer(Modifier.height(20.dp))

        if (tab == 1) {
            MuiGuide(
                vm = vm, channels = ui.channels, programs = programs, now = now, use24h = use24h,
                playingKey = playing?.key, onWatch = onWatch, onChannelMenu = onChannelMenu,
            )
            return@Column
        }

        Row(Modifier.fillMaxSize()) {
            // ---- categories
            LazyColumn(
                Modifier.width(280.dp).fillMaxHeight(), state = groupState,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(ui.groups, key = { it.id }) { g ->
                    val selected = g.id == ui.selectedGroupId
                    CategoryRow(g, selected, if (selected) groupReq else null, onOk = { onPickGroup(g) }, onLong = { onGroupMenu(g) })
                }
            }
            Spacer(Modifier.width(18.dp))

            // ---- channels
            Column(Modifier.weight(1f).fillMaxHeight()) {
                val group = ui.groups.firstOrNull { it.id == ui.selectedGroupId }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 10.dp)) {
                    MuiText(group?.title ?: "Channels", size = 20, weight = FontWeight.Bold, modifier = Modifier.weight(1f, fill = false))
                    Spacer(Modifier.width(10.dp))
                    MuiText("${ui.channels.size}", size = 14, color = Mui.Dim)
                }
                if (ui.channels.isEmpty()) {
                    MuiText(
                        if (!ui.hasSources) "Add a playlist in Live TV settings" else "No channels here",
                        size = 16, color = Mui.Dim, modifier = Modifier.padding(top = 12.dp),
                    )
                }
                LazyColumn(state = channelState, verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
            }
            Spacer(Modifier.width(24.dp))

            // ---- preview + info
            PreviewInfo(
                playing = playing, programs = programs, now = now, use24h = use24h,
                onOptions = { playing?.let(onChannelMenu) },
            )
        }
    }
}

@Composable
private fun CategoryRow(
    g: ChannelGroup,
    selected: Boolean,
    requester: FocusRequester?,
    onOk: () -> Unit,
    onLong: () -> Unit,
) {
    val accent = Mui.accent
    MuiFocusBox(
        Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), scale = 1f,
        requester = requester, onClick = onOk, onLong = onLong,
    ) { focused ->
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                .background(if (focused) Mui.Raised else if (selected) Mui.Card else Color.Transparent)
                .drawBehind { if (selected) drawRect(accent, Offset(0f, 14.dp.toPx()), Size(4.dp.toPx(), size.height - 28.dp.toPx())) }
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(26.dp), contentAlignment = Alignment.Center) {
                when (g.id) {
                    ChannelGroup.FAVORITES -> MuiText("★", size = 18, color = Mui.accent)
                    ChannelGroup.RECENT -> MuiText("↺", size = 18, color = Mui.Dim)
                    ChannelGroup.ALL -> MuiText("▦", size = 17, color = Mui.Dim)
                    else -> MuiFlagFor(g.title, 24.dp)
                }
            }
            Spacer(Modifier.width(10.dp))
            MuiText(g.title, size = 16, weight = if (selected || focused) FontWeight.SemiBold else FontWeight.Medium,
                modifier = Modifier.weight(1f))
            MuiText("${g.count}", size = 13, color = Mui.Dim)
            if (g.locked) MuiText("  ⚿", size = 13, color = Mui.Dim)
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
    val accent = Mui.accent
    MuiFocusBox(
        Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), scale = 1f,
        requester = requester, onClick = onOk, onLong = onLong,
        onFocusChange = { if (it) onFocus() },
    ) { focused ->
        Row(
            Modifier.fillMaxWidth().height(70.dp).clip(RoundedCornerShape(16.dp))
                .background(if (focused) Mui.Raised else Mui.Card)
                .drawBehind { if (playing) drawRect(accent, Offset(0f, 12.dp.toPx()), Size(4.dp.toPx(), size.height - 24.dp.toPx())) }
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MuiText("${ch.number}", size = 14, color = Mui.Dim, modifier = Modifier.width(46.dp))
            MuiLogo(ch.logo, 44.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                MuiText(ch.name, size = 17, weight = FontWeight.SemiBold)
                if (cur != null) {
                    MuiText(cur.title, size = 13, color = Mui.Dim, modifier = Modifier.padding(top = 1.dp))
                    MuiProgress(cur.progress(now), Modifier.padding(top = 5.dp, end = 30.dp), height = 3.dp)
                }
            }
            if (favorite) MuiText("★", size = 15, color = Mui.accent, modifier = Modifier.padding(end = 8.dp))
            if (playing) MuiText("PLAYING", size = 11, weight = FontWeight.Bold, color = Mui.accent)
        }
    }
}

@Composable
private fun PreviewInfo(
    playing: LiveChannel?,
    programs: Map<String, List<EpgProgram>>,
    now: Long,
    use24h: Boolean,
    onOptions: () -> Unit,
) {
    Column(Modifier.width(PREVIEW_W).fillMaxHeight()) {
        // The video sits here (drawn by the screen on top of this gap).
        Spacer(Modifier.height(PREVIEW_H))
        Spacer(Modifier.height(16.dp))
        if (playing == null) {
            MuiText("Pick a channel to watch", size = 18, weight = FontWeight.SemiBold)
            MuiText("OK plays it here. OK again opens it full screen.", size = 14, color = Mui.Dim, maxLines = 2, modifier = Modifier.padding(top = 6.dp))
            return@Column
        }
        val list = programs[playing.key]
        val cur = list?.firstOrNull { now >= it.startMs && now < it.stopMs }
        val next = list?.firstOrNull { it.startMs >= now && it !== cur }
        Row(verticalAlignment = Alignment.CenterVertically) {
            MuiLogo(playing.logo, 34.dp)
            Spacer(Modifier.width(12.dp))
            MuiText(playing.name, size = 16, color = Mui.Dim, modifier = Modifier.weight(1f))
            MuiLiveTag()
        }
        MuiText(cur?.title ?: "No guide for this channel", size = 22, weight = FontWeight.Bold, maxLines = 2, modifier = Modifier.padding(top = 10.dp))
        if (cur != null) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                MuiText(formatClock(cur.startMs, use24h), size = 13, color = Mui.Dim)
                MuiProgress(cur.progress(now), Modifier.weight(1f).padding(horizontal = 10.dp))
                MuiText(formatClock(cur.stopMs, use24h), size = 13, color = Mui.Dim)
            }
            if (!cur.description.isNullOrBlank()) MuiText(cur.description, size = 13, color = Mui.Dim, maxLines = 3, modifier = Modifier.padding(top = 8.dp))
        }
        if (next != null) {
            MuiText("NEXT · ${formatClock(next.startMs, use24h)}", size = 12, color = Mui.Dim, weight = FontWeight.SemiBold, modifier = Modifier.padding(top = 12.dp))
            MuiText(next.title, size = 15)
        }
        Spacer(Modifier.weight(1f))
        MuiText("Hold OK on a channel for channel options", size = 12, color = Mui.Dim, modifier = Modifier.padding(bottom = 8.dp))
        MuiPill("Channel options", selected = false, onClick = onOptions)
    }
}
