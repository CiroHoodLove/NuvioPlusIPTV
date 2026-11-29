package com.nuvio.tv.livetv.mui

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.nativeKeyEvent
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

private class BarAction(val label: String, val run: () -> Unit)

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
) {
    val root = remember { FocusRequester() }
    var barVisible by remember { mutableStateOf(true) }
    var barTick by remember { mutableIntStateOf(0) }
    var option by remember { mutableIntStateOf(-1) }
    var panel by remember { mutableStateOf(MuiPanel.NONE) }
    val enteredAt = remember { System.currentTimeMillis() }

    LaunchedEffect(barTick, panel) {
        barVisible = true
        if (panel == MuiPanel.NONE) {
            delay(4_500)
            barVisible = false
            option = -1
        }
    }
    LaunchedEffect(panel, menuOpen) {
        if (panel == MuiPanel.NONE && !menuOpen) {
            delay(40)
            runCatching { root.requestFocus() }
        }
    }

    val actions = remember(channel?.key, isFavorite) {
        listOf(
            BarAction("‹ Back") { onExit() },
            BarAction("Channels") { panel = MuiPanel.CHANNELS },
            BarAction(if (isFavorite) "★ Favorite" else "☆ Favorite") { channel?.let { vm.toggleFavorite(it) } },
            BarAction("Languages") {
                if (vm.playback.audioTracks().size > 1) panel = MuiPanel.AUDIO else LiveTvNotice.show("This channel has no other languages")
            },
            BarAction("Guide") { onGuide() },
            BarAction("−10s") { vm.playback.seekBy(-10_000L) },
            BarAction("Options") { channel?.let(onOptions) },
        )
    }

    fun zap(delta: Int) {
        val list = vm.zapList()
        if (list.isEmpty()) return
        val i = list.indexOfFirst { it.key == channel?.key }
        val next = list[if (i < 0) 0 else (i + delta).mod(list.size)]
        vm.preview(next)
    }

    BackHandler(enabled = panel == MuiPanel.NONE) { onExit() }

    Box(
        Modifier.fillMaxSize()
            .focusRequester(root)
            .onPreviewKeyEvent { e ->
                if (panel != MuiPanel.NONE) return@onPreviewKeyEvent false
                val code = e.nativeKeyEvent.keyCode
                val handled = code in HANDLED_KEYS
                if (!handled) return@onPreviewKeyEvent false
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent true
                val repeat = e.nativeKeyEvent.repeatCount > 0
                when (code) {
                    android.view.KeyEvent.KEYCODE_DPAD_UP, android.view.KeyEvent.KEYCODE_CHANNEL_UP -> { zap(-1); barTick++ }
                    android.view.KeyEvent.KEYCODE_DPAD_DOWN, android.view.KeyEvent.KEYCODE_CHANNEL_DOWN -> { zap(1); barTick++ }
                    android.view.KeyEvent.KEYCODE_DPAD_LEFT -> {
                        option = if (!barVisible || option < 0) 0 else (option - 1).coerceAtLeast(0)
                        barTick++
                    }
                    android.view.KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        option = if (!barVisible || option < 0) 0 else (option + 1).coerceAtMost(actions.size - 1)
                        barTick++
                    }
                    android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, android.view.KeyEvent.KEYCODE_MEDIA_PLAY,
                    android.view.KeyEvent.KEYCODE_MEDIA_PAUSE -> vm.playback.togglePause()
                    else -> if (!repeat) { // OK
                        when {
                            barVisible && option >= 0 -> actions[option].run()
                            barVisible -> { barVisible = false; option = -1 }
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
                MuiText("This channel isn't playing", size = 22, weight = FontWeight.Bold)
                MuiText("Press Up or Down for another channel", size = 15, color = Mui.Dim)
            }
        }

        val body: @Composable () -> Unit = {
            BarBody(channel, programs, now, use24h, pb, actions, if (barVisible) option else -1)
        }
        when (barStyle) {
            "panel" -> if (barVisible) Box(
                Modifier.align(Alignment.BottomCenter).padding(horizontal = 56.dp, vertical = 40.dp)
                    .clip(RoundedCornerShape(26.dp)).background(Color(0xF2111216)).padding(horizontal = 30.dp, vertical = 24.dp)
            ) { body() }
            "full" -> if (barVisible) Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color(0xF5111216))
                    .padding(horizontal = 56.dp, vertical = 26.dp)
            ) { body() }
            else -> {
                val gradient = Modifier.drawBehind {
                    drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color(0xE6000000))))
                }
                if (ModernPrefs.animationsOn) {
                    AnimatedVisibility(
                        visible = barVisible,
                        modifier = Modifier.align(Alignment.BottomCenter),
                        enter = fadeIn(tween(220)),
                        exit = fadeOut(tween(320)),
                    ) {
                        Box(Modifier.fillMaxWidth().then(gradient).padding(start = 56.dp, end = 56.dp, top = 90.dp, bottom = 36.dp)) { body() }
                    }
                } else if (barVisible) {
                    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().then(gradient).padding(start = 56.dp, end = 56.dp, top = 90.dp, bottom = 36.dp)) { body() }
                }
            }
        }

        when (panel) {
            MuiPanel.CHANNELS -> {
                val list = remember(channel?.key) { vm.zapList().take(400) }
                MuiMenu(
                    title = "Channels",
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
                    title = "Languages",
                    subtitle = "Audio tracks",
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
    }
}

private val HANDLED_KEYS = setOf(
    android.view.KeyEvent.KEYCODE_DPAD_UP, android.view.KeyEvent.KEYCODE_DPAD_DOWN,
    android.view.KeyEvent.KEYCODE_DPAD_LEFT, android.view.KeyEvent.KEYCODE_DPAD_RIGHT,
    android.view.KeyEvent.KEYCODE_DPAD_CENTER, android.view.KeyEvent.KEYCODE_ENTER, android.view.KeyEvent.KEYCODE_NUMPAD_ENTER,
    android.view.KeyEvent.KEYCODE_CHANNEL_UP, android.view.KeyEvent.KEYCODE_CHANNEL_DOWN,
    android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, android.view.KeyEvent.KEYCODE_MEDIA_PLAY, android.view.KeyEvent.KEYCODE_MEDIA_PAUSE,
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
) {
    val list = channel?.let { programs[it.key] }
    val cur = list?.firstOrNull { now >= it.startMs && now < it.stopMs }
    val next = list?.firstOrNull { it.startMs >= now && it !== cur }
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MuiLogo(channel?.logo, 58.dp)
            Spacer(Modifier.width(18.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (channel != null) MuiText("${channel.number}", size = 18, color = Mui.Dim, modifier = Modifier.padding(end = 10.dp))
                    MuiText(channel?.name ?: "", size = 24, weight = FontWeight.Bold, modifier = Modifier.weight(1f, fill = false))
                    if (pb.catchupTitle == null) { Spacer(Modifier.width(10.dp)); MuiLiveTag() }
                }
                MuiText(pb.catchupTitle ?: cur?.title ?: "No guide for this channel", size = 18, color = Color(0xFFE6E8EC))
                if (cur != null && pb.catchupTitle == null) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                        MuiText(formatClock(cur.startMs, use24h), size = 13, color = Mui.Dim)
                        MuiProgress(cur.progress(now), Modifier.weight(1f).padding(horizontal = 10.dp))
                        MuiText(formatClock(cur.stopMs, use24h), size = 13, color = Mui.Dim)
                    }
                }
            }
            if (next != null) {
                Spacer(Modifier.width(28.dp))
                Column(Modifier.width(260.dp)) {
                    MuiText("NEXT · ${formatClock(next.startMs, use24h)}", size = 12, color = Mui.Dim, weight = FontWeight.SemiBold)
                    MuiText(next.title, size = 16)
                }
            }
        }
        Spacer(Modifier.size(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            actions.forEachIndexed { i, a ->
                val on = i == option
                Box(
                    Modifier.clip(RoundedCornerShape(50)).background(if (on) Mui.accent else Color(0x33FFFFFF))
                        .padding(horizontal = 18.dp, vertical = 9.dp)
                ) { MuiText(a.label, size = 15, weight = if (on) FontWeight.Bold else FontWeight.Medium) }
            }
        }
    }
}
