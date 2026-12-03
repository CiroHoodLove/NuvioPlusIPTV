package com.nuvio.tv.livetv.mui

import androidx.compose.ui.res.stringResource
import com.nuvio.tv.R
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Replay30
import androidx.compose.material.icons.filled.Forward30
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.layout.fillMaxHeight
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nuvio.tv.livetv.modern.ModernPrefs
import com.nuvio.tv.livetv.model.EpgProgram
import com.nuvio.tv.livetv.model.LiveChannel
import com.nuvio.tv.livetv.player.LivePlaybackState
import com.nuvio.tv.livetv.record.LiveTvNotice
import com.nuvio.tv.livetv.ui.LiveTvViewModel
import com.nuvio.tv.livetv.ui.formatClock
import kotlinx.coroutines.delay

private enum class MuiPanel { NONE, CHANNELS, AUDIO }

private class BarAction(
    val label: String, val icon: ImageVector, val tint: Color?, val showLabel: Boolean,
    /** Pushes this button and the ones after it to the right end of the bar. */
    val gapBefore: Boolean = false,
    /** The picture quality tag sits just before this button. */
    val qualityBefore: Boolean = false,
    val run: () -> Unit,
)

/**
 * Full screen. One screen, one set of rules:
 *   - the info bar shows when you arrive, on any key, and goes away by itself after a few seconds
 *   - Up / Down: previous / next channel          Left / Right: move through the bar's buttons
 *   - OK on a button: do it                        OK with the bar showing and nothing picked: hide the bar
 *   - OK with the bar hidden: back to the channel list, on this channel          Back: same
 * Bar styles (Settings > Live TV > Look): Fade (fades in and out, the only animated one), Panel, Full width.
 */
@Composable
internal fun MuiPlayer(
    vm: LiveTvViewModel,
    channel: LiveChannel?,
    pb: LivePlaybackState,
    programs: Map<String, List<EpgProgram>>,
    now: Long,
    isFavorite: Boolean,
    menuOpen: Boolean,
    barStyle: String,
    use24h: Boolean,
    onExit: () -> Unit,
    onGuide: () -> Unit,
    onOptions: (LiveChannel) -> Unit,
    onOpenSports: () -> Unit = {},
) {
    val root = remember { FocusRequester() }
    var barVisible by remember { mutableStateOf(true) }
    var barTick by remember { mutableIntStateOf(0) }
    var option by remember { mutableIntStateOf(-1) }
    var panel by remember { mutableStateOf(MuiPanel.NONE) }
    // The player's other sheets (more options, subtitles, backups, recent channels...): see MuiPlayerPanels.
    var sheet by remember { mutableStateOf<PlayerSheet?>(null) }
    val anyPanel = panel != MuiPanel.NONE || sheet != null
    val enteredAt = remember { System.currentTimeMillis() }

    LaunchedEffect(barTick, anyPanel) {
        barVisible = true
        if (!anyPanel) {
            delay(4_500)
            barVisible = false
            option = -1
        }
    }
    LaunchedEffect(anyPanel, menuOpen) {
        if (!anyPanel && !menuOpen) {
            delay(40)
            runCatching { root.requestFocus() }
        }
    }

    val audioLabel = remember(channel?.key, pb.isPlaying) {
        runCatching { vm.playback.audioTracks().firstOrNull { it.selected }?.label }.getOrNull()
    }
    val nowMs = now
    val upcomingShow = remember(channel?.key, nowMs / 60_000L, programs) {
        channel?.let { c -> programs[c.key]?.firstOrNull { it.startMs > nowMs } }
    }
    val hasBackups = remember(channel?.key) { channel?.let { vm.backupsFor(it).size > 1 } ?: false }
    val sportsChannel = remember(channel?.key, nowMs / 60_000L) {
        channel != null && runCatching {
            com.nuvio.tv.livetv.data.LiveTvPosterResolver.isSports(channel, programs[channel.key]?.firstOrNull { nowMs >= it.startMs && nowMs < it.stopMs })
        }.getOrDefault(false)
    }
    val bellNone = stringResource(R.string.mui7_bell_none)
    val noLangs = stringResource(R.string.mui7_no_other_langs)
    val actions = remember(channel?.key, isFavorite, audioLabel, pb.isPlaying, hasBackups, sportsChannel, upcomingShow?.startMs) {
        buildList {
            add(BarAction("Back", Icons.Filled.ChevronLeft, null, false) { onExit() })
            add(BarAction("Channels", Icons.Filled.Tv, null, true) { panel = MuiPanel.CHANNELS })
            add(BarAction("Favorite", if (isFavorite) Icons.Filled.Star else Icons.Filled.StarBorder, if (isFavorite) Mui.Star else null, true) {
                channel?.let { vm.toggleFavorite(it) }
            })
            add(BarAction(audioLabel?.take(9) ?: "Languages", Icons.Filled.Headphones, null, true) {
                if (vm.playback.audioTracks().size > 1) panel = MuiPanel.AUDIO else LiveTvNotice.show(noLangs)
            })
            add(BarAction("Guide", Icons.Filled.Layers, null, true, qualityBefore = true) { onGuide() })
            // Transport: 30 seconds back / play or pause / 30 seconds forward.
            add(BarAction("Back 30 seconds", Icons.Filled.Replay30, null, false, gapBefore = true) { vm.playback.seekBy(-30_000L) })
            add(BarAction(if (pb.isPlaying) "Pause" else "Play", if (pb.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow, null, false) { vm.playback.togglePause() })
            add(BarAction("Forward 30 seconds", Icons.Filled.Forward30, null, false) { vm.playback.seekBy(30_000L) })
            if (hasBackups) add(BarAction("Backup feeds", Icons.Filled.SwapHoriz, null, false) { sheet = PlayerSheet.BACKUPS })
            add(BarAction("Remind me", Icons.Filled.Notifications, null, false) {
                val c = channel
                if (c != null && upcomingShow != null) vm.toggleReminder(c, upcomingShow) else LiveTvNotice.show(bellNone)
            })
            if (sportsChannel) add(BarAction("Sports", Icons.Filled.SportsSoccer, null, false) { onOpenSports() })
            add(BarAction("Recent channels", Icons.Filled.History, null, false) { sheet = PlayerSheet.QUICK })
            add(BarAction("More", Icons.Filled.MoreHoriz, null, false) { sheet = PlayerSheet.GEAR })
        }
    }
    val clock = remember(now / 60_000L, use24h) {
        SimpleDateFormat(if (use24h) "EEE d MMM · HH:mm" else "EEE d MMM · h:mm a", Locale.getDefault()).format(Date(now))
    }
    val quality = qualityLabel(pb.videoHeight)

    fun zap(delta: Int) {
        val list = vm.zapList()
        if (list.isEmpty()) return
        val i = list.indexOfFirst { it.key == channel?.key }
        val next = list[if (i < 0) 0 else (i + delta).mod(list.size)]
        vm.preview(next)
    }

    // Back: hides the info bar at once when it is showing; Back again (bar hidden) leaves full screen.
    BackHandler(enabled = !anyPanel) {
        if (barVisible) { barVisible = false; option = -1 } else onExit()
    }

    val keyRepeat = remember { MuiKeyRepeat() }
    Box(
        Modifier.fillMaxSize()
            .focusRequester(root)
            .onPreviewKeyEvent { e ->
                if (anyPanel) return@onPreviewKeyEvent false
                val code = e.key
                val handled = code in HANDLED_KEYS
                if (!handled) return@onPreviewKeyEvent false
                if (e.type == KeyEventType.KeyUp) { keyRepeat.up(code); return@onPreviewKeyEvent true }
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent true
                val repeat = keyRepeat.isRepeat(code)
                when (code) {
                    Key.DirectionUp, Key.ChannelUp -> { zap(-1); barTick++ }
                    Key.DirectionDown, Key.ChannelDown -> { zap(1); barTick++ }
                    Key.DirectionLeft -> {
                        option = if (!barVisible || option < 0) 0 else (option - 1).coerceAtLeast(0)
                        barTick++
                    }
                    Key.DirectionRight -> {
                        option = if (!barVisible || option < 0) 0 else (option + 1).coerceAtMost(actions.size - 1)
                        barTick++
                    }
                    Key.MediaPlayPause, Key.MediaPlay, Key.MediaPause -> vm.playback.togglePause()
                    else -> if (!repeat) { // OK
                        when {
                            barVisible && option >= 0 -> actions[option].run()
                            barVisible -> barTick++ // OK never hides the bar (that is Back)
                            System.currentTimeMillis() - enteredAt > 600L -> onExit()
                        }
                    }
                }
                true
            }
            .focusable()
    ) {
        if (pb.isBuffering && !pb.isPlaying) {
            CircularProgressIndicator(Modifier.align(Alignment.Center).size(46.dp), color = Mui.accent, strokeWidth = 4.dp)
        }
        if (pb.error != null && !pb.isBuffering) {
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                MuiText(stringResource(R.string.mui_this_channel_isn_t_playing), size = 22, weight = FontWeight.Bold)
                MuiText(stringResource(R.string.mui_press_up_or_down_for_another_channel), size = 15, color = Mui.Dim)
            }
        }

        val body: @Composable () -> Unit = {
            BarBody(channel, programs, now, use24h, pb, actions, if (barVisible) option else -1, quality, barStyle == "full")
        }
        if (barVisible) {
            MuiText(clock, size = 17, weight = FontWeight.SemiBold, color = Color(0xFFBDBDC7),
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 47.dp, end = 63.dp))
        }
        when (barStyle) {
            // Floating panel: the same 24 gap on the left, right and bottom, wider and a little shorter.
            "panel" -> if (barVisible) Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 24.dp)
                    .clip(RoundedCornerShape(26.dp)).background(Mui.Bg.copy(alpha = 0.95f)).padding(start = 32.dp, end = 32.dp, top = 28.dp, bottom = 24.dp)
            ) { body() }
            "full" -> if (barVisible) Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Mui.Bg.copy(alpha = 0.96f))
            ) { body() }
            else -> {
                // Pure black along the bottom edge, fading upwards into the picture.
                val gradient = Modifier.drawBehind {
                    drawRect(Brush.verticalGradient(0f to Color.Transparent, 0.45f to Color(0xA6000000), 0.8f to Color(0xF2000000), 1f to Color.Black))
                }
                if (ModernPrefs.animationsOn) {
                    AnimatedVisibility(
                        visible = barVisible,
                        modifier = Modifier.align(Alignment.BottomCenter),
                        enter = fadeIn(tween(220)),
                        exit = fadeOut(tween(320)),
                    ) {
                        Box(Modifier.fillMaxWidth().then(gradient).padding(start = 63.dp, end = 63.dp, top = 130.dp, bottom = 40.dp)) { body() }
                    }
                } else if (barVisible) {
                    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().then(gradient).padding(start = 63.dp, end = 63.dp, top = 130.dp, bottom = 40.dp)) { body() }
                }
            }
        }

        when (panel) {
            MuiPanel.CHANNELS -> {
                val list = remember(channel?.key) { vm.zapList().take(400) }
                MuiMenu(
                    title = stringResource(R.string.mui_channels),
                    subtitle = "${list.size} channels",
                    onClose = { panel = MuiPanel.NONE },
                    wide = true,
                    focusIndex = list.indexOfFirst { it.key == channel?.key }.coerceAtLeast(0),
                    items = list.map { c ->
                        val p = programs[c.key]?.firstOrNull { now >= it.startMs && now < it.stopMs }
                        MuiItem("${c.number}  ${c.name}", hint = p?.title, logo = c.logo, selected = c.key == channel?.key) {
                            vm.preview(c); panel = MuiPanel.NONE; barTick++
                        }
                    },
                )
            }
            MuiPanel.AUDIO -> {
                val tracks = remember { vm.playback.audioTracks() }
                MuiMenu(
                    title = stringResource(R.string.mui_languages),
                    subtitle = stringResource(R.string.mui_audio_tracks),
                    onClose = { panel = MuiPanel.NONE },
                    items = tracks.map { t ->
                        MuiItem(t.label, hint = t.language, selected = t.selected) {
                            vm.playback.selectTrack(androidx.media3.common.C.TRACK_TYPE_AUDIO, t); panel = MuiPanel.NONE
                        }
                    },
                )
            }
            MuiPanel.NONE -> Unit
        }
        sheet?.let { sh ->
            if (channel != null) MuiPlayerSheet(
                sheet = sh, vm = vm, channel = channel, pb = pb, isFavorite = isFavorite,
                open = { sheet = it; if (it == null) barTick++ },
                onAudio = { sheet = null; panel = MuiPanel.AUDIO },
                onOptions = { sheet = null; onOptions(channel) },
                onPickChannel = { c -> vm.preview(c); sheet = null; barTick++ },
            )
        }
    }
}

private val HANDLED_KEYS: Set<Key> = setOf(
    Key.DirectionUp, Key.DirectionDown, Key.DirectionLeft, Key.DirectionRight,
    Key.DirectionCenter, Key.Enter, Key.NumPadEnter,
    Key.ChannelUp, Key.ChannelDown,
    Key.MediaPlayPause, Key.MediaPlay, Key.MediaPause,
)

@Composable
private fun BarBody(
    channel: LiveChannel?,
    programs: Map<String, List<EpgProgram>>,
    now: Long,
    use24h: Boolean,
    pb: LivePlaybackState,
    actions: List<BarAction>,
    option: Int,
    quality: String?,
    wide: Boolean,
) {
    val list = channel?.let { programs[it.key] }
    val cur = list?.firstOrNull { now >= it.startMs && now < it.stopMs }
    val next = list?.firstOrNull { it.startMs >= now && it !== cur }
    val title = pb.catchupTitle ?: cur?.title ?: "No guide for this channel"
    if (wide) {
        // Full-width bar: channel + two guide lines on top, a line, then the buttons spread across.
        Column(Modifier.fillMaxWidth()) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(Mui.Line))
            Box(Modifier.padding(start = 48.dp, end = 48.dp, top = 22.dp, bottom = 14.dp)) {
                BarHeader(channel, cur, next, title, pb, use24h, logoSize = 56.dp, stacked = true)
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Mui.Line))
            Row(Modifier.fillMaxWidth().padding(horizontal = 48.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                actions.forEachIndexed { i, a ->
                    if (a.qualityBefore && quality != null) { QualityChip(quality); Spacer(Modifier.weight(1f)) }
                    BarButton(a, i == option, flat = true)
                    if (i < actions.lastIndex) Spacer(Modifier.weight(1f))
                }
            }
        }
        return
    }
    Column {
        BarHeader(channel, cur, next, title, pb, use24h, logoSize = 60.dp, stacked = false)
        Spacer(Modifier.height(16.dp))
        if (cur != null && pb.catchupTitle == null) MuiProgress(cur.progress(now), height = 5.dp) else MuiProgress(0f, height = 5.dp)
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            actions.forEachIndexed { i, a ->
                if (a.gapBefore) Spacer(Modifier.weight(1f))
                if (a.qualityBefore && quality != null) QualityPill(quality)
                BarButton(a, i == option, flat = false)
            }
        }
    }
}

/**
 * The top of the info bar. The guide lines (time, LIVE, what is playing; below them the next show)
 * sit on the exact centre of the bar whatever the channel's name is: the channel (logo, number, name)
 * takes the space at the side, up to a quarter of the width, and is cut with "…" instead of pushing
 * the middle off-centre.
 */
@Composable
private fun BarHeader(
    channel: LiveChannel?,
    cur: EpgProgram?,
    next: EpgProgram?,
    title: String,
    pb: LivePlaybackState,
    use24h: Boolean,
    logoSize: androidx.compose.ui.unit.Dp,
    stacked: Boolean,
) {
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
        val side = maxWidth * 0.26f
        Row(
            Modifier.align(Alignment.CenterStart).widthIn(max = side),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MuiLogo(channel?.logo, logoSize, name = channel?.name)
            Spacer(Modifier.width(18.dp))
            ChannelName(channel, Modifier.weight(1f, fill = false))
        }
        Column(Modifier.align(Alignment.Center).fillMaxWidth(0.46f), horizontalAlignment = Alignment.CenterHorizontally) {
            val curTime = cur?.let { formatClock(it.startMs, use24h) } ?: ""
            if (stacked) {
                StackedLine(curTime, live = true, title = title, dim = false)
                if (next != null) StackedLine(formatClock(next.startMs, use24h), live = false, title = next.title, dim = true)
            } else {
                InlineLine(curTime, live = true, title = title, dim = false, showTag = pb.catchupTitle == null)
                if (next != null) InlineLine(formatClock(next.startMs, use24h), live = false, title = next.title, dim = true, showTag = true)
            }
        }
    }
}

@Composable
private fun ChannelName(channel: LiveChannel?, modifier: Modifier) {
    Column(modifier) {
        Icon(Icons.Filled.KeyboardArrowUp, null, tint = Mui.Dim, modifier = Modifier.padding(start = 6.dp).size(24.dp))
        MuiText(if (channel != null) "${channel.number} ${channel.name}" else "", size = 26, weight = FontWeight.SemiBold)
        Icon(Icons.Filled.KeyboardArrowDown, null, tint = Mui.Dim, modifier = Modifier.padding(start = 6.dp).size(24.dp))
    }
}

@Composable
private fun InlineLine(time: String, live: Boolean, title: String, dim: Boolean, showTag: Boolean) {
    // Time, then LIVE (or NEXT) beside it, then the title; the whole line is centred.
    Row(
        Modifier.fillMaxWidth().padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MuiText(time, size = 19, weight = FontWeight.SemiBold, color = if (dim) Mui.Dim else Mui.Text)
        Spacer(Modifier.width(12.dp))
        if (showTag) { if (live) MuiLiveTag() else MuiNextTag(); Spacer(Modifier.width(12.dp)) }
        MuiText(title, size = 19, weight = FontWeight.SemiBold, color = if (dim) Mui.Dim else Mui.Text, modifier = Modifier.weight(1f, fill = false))
    }
}

@Composable
private fun StackedLine(time: String, live: Boolean, title: String, dim: Boolean) {
    Row(Modifier.fillMaxWidth().height(54.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            MuiText(time, size = 17, weight = FontWeight.SemiBold, color = if (dim) Mui.Dim else Mui.Text)
            Spacer(Modifier.height(3.dp))
            if (live) MuiLiveTag() else MuiNextTag()
        }
        Box(Modifier.padding(horizontal = 14.dp).width(1.dp).height(46.dp).background(Mui.Line))
        MuiText(title, size = 18, weight = FontWeight.SemiBold, color = if (dim) Mui.Dim else Mui.Text, modifier = Modifier.weight(1f, fill = false))
    }
}

@Composable
private fun QualityChip(q: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.clip(RoundedCornerShape(6.dp)).background(Color.White).padding(horizontal = 7.dp, vertical = 1.dp)) {
            MuiText("HD", size = 14, weight = FontWeight.Black, color = Color.Black)
        }
        Spacer(Modifier.width(10.dp))
        MuiText(q, size = 17, weight = FontWeight.SemiBold)
    }
}

@Composable
private fun QualityPill(q: String) {
    Box(Modifier.height(50.dp).clip(RoundedCornerShape(50)).background(Mui.Raised).padding(horizontal = 20.dp), contentAlignment = Alignment.Center) {
        QualityChip(q)
    }
}

/** One bar button: the focused one turns white (like the design's selected pill). */
@Composable
private fun BarButton(a: BarAction, on: Boolean, flat: Boolean) {
    // The picked button takes the Appearance accent.
    val fg = if (on) Mui.onAccent else Mui.Text
    val tint = if (on) Mui.onAccent else (a.tint ?: Mui.Text)
    val h = if (flat) 44.dp else 50.dp
    if (!a.showLabel) {
        val bg = if (on) Mui.accent else if (flat) Color.Transparent else Mui.Raised
        Box(Modifier.size(h).clip(CircleShape).background(bg), contentAlignment = Alignment.Center) {
            Icon(a.icon, null, tint = tint, modifier = Modifier.size(24.dp))
        }
    } else {
        val bg = if (on) Mui.accent else if (flat) Color.Transparent else Mui.Raised
        Row(
            Modifier.height(h).clip(RoundedCornerShape(50)).background(bg).padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(a.icon, null, tint = tint, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            MuiText(a.label, size = 17, weight = FontWeight.SemiBold, color = fg)
        }
    }
}
