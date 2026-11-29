package com.nuvio.tv.livetv.mui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nuvio.tv.livetv.model.EpgProgram
import com.nuvio.tv.livetv.model.LiveChannel
import com.nuvio.tv.livetv.record.LiveTvNotice
import com.nuvio.tv.livetv.ui.LiveTvViewModel
import com.nuvio.tv.livetv.ui.formatClock
import kotlinx.coroutines.delay

private const val HALF_HOUR = 30 * 60_000L
private val PPM = 5.dp          // width of one minute
private val NAME_W = 230.dp
private val ROW_H = 66.dp

/**
 * The Guide tab: a detail card for the show you are on, a time ruler, and one row per channel with
 * its shows laid out by time. All rows scroll sideways together; only the cells that sit in the
 * 12 hour window are drawn. OK on a show opens what you can do with it.
 */
@Composable
internal fun MuiGuide(
    vm: LiveTvViewModel,
    channels: List<LiveChannel>,
    programs: Map<String, List<EpgProgram>>,
    now: Long,
    use24h: Boolean,
    playingKey: String?,
    onWatch: (LiveChannel) -> Unit,
    onChannelMenu: (LiveChannel) -> Unit,
) {
    val windowStart = remember(now / HALF_HOUR) { (now - 60 * 60_000L) / HALF_HOUR * HALF_HOUR }
    val windowEnd = windowStart + 12 * 60 * 60_000L
    val totalW = PPM * ((windowEnd - windowStart) / 60_000L).toInt()
    val hScroll = rememberScrollState()
    val listState = rememberLazyListState()
    val density = LocalDensity.current
    var selected by remember { mutableStateOf<Pair<LiveChannel, EpgProgram?>?>(null) }
    var menu by remember { mutableStateOf<Pair<LiveChannel, EpgProgram?>?>(null) }
    val startReq = remember { FocusRequester() }
    val selReq = remember { FocusRequester() }
    var restore by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val startKey = playingKey?.takeIf { k -> channels.any { it.key == k } } ?: channels.firstOrNull()?.key

    LaunchedEffect(Unit) {
        hScroll.scrollTo(with(density) { (((now - windowStart) / 60_000f) * PPM.toPx() - 60.dp.toPx()).toInt().coerceAtLeast(0) })
        val idx = channels.indexOfFirst { it.key == startKey }.coerceAtLeast(0)
        listState.scrollToItem((idx - 2).coerceAtLeast(0))
        delay(120)
        runCatching { startReq.requestFocus() }
    }
    LaunchedEffect(restore) {
        if (restore > 0) {
            delay(80)
            runCatching { selReq.requestFocus() }
        }
    }
    LaunchedEffect(listState, channels) {
        snapshotFlow { listState.firstVisibleItemIndex }.collect { i ->
            vm.ensureGuideRange(windowStart, windowEnd, channels.drop(i).take(40).map { it.key })
        }
    }

    Column(Modifier.fillMaxSize()) {
        // ---- detail card
        val sel = selected
        Row(
            Modifier.fillMaxWidth().height(138.dp).clip(RoundedCornerShape(20.dp)).background(Mui.Card).padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (sel != null) {
                MuiLogo(sel.first.logo, 64.dp)
                Spacer(Modifier.width(18.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        MuiText(sel.first.name, size = 14, color = Mui.Dim, modifier = Modifier.weight(1f, fill = false))
                        val p = sel.second
                        if (p != null && p.isLive(now)) { Spacer(Modifier.width(10.dp)); MuiLiveTag() }
                    }
                    val p = sel.second
                    MuiText(p?.title ?: "No guide for this channel", size = 22, weight = FontWeight.Bold)
                    if (p != null) {
                        MuiText(
                            "${formatClock(p.startMs, use24h)} – ${formatClock(p.stopMs, use24h)} · ${((p.stopMs - p.startMs) / 60_000L)} min" +
                                (p.category?.let { " · $it" } ?: ""),
                            size = 13, color = Mui.Dim,
                        )
                        if (!p.description.isNullOrBlank()) MuiText(p.description, size = 13, color = Mui.Dim, maxLines = 2, modifier = Modifier.padding(top = 4.dp))
                    }
                }
                MuiText("OK for options", size = 12, color = Mui.Dim)
            } else {
                MuiText("Move over a show to see it here", size = 16, color = Mui.Dim)
            }
        }
        Spacer(Modifier.height(12.dp))

        // ---- ruler
        Row(Modifier.fillMaxWidth().height(28.dp)) {
            Spacer(Modifier.width(NAME_W))
            Box(Modifier.weight(1f).fillMaxHeight().horizontalScroll(hScroll)) {
                Box(Modifier.width(totalW).fillMaxHeight()) {
                    var t = windowStart
                    while (t < windowEnd) {
                        MuiText(
                            formatClock(t, use24h), size = 13, color = Mui.Dim,
                            modifier = Modifier.offset(x = PPM * ((t - windowStart) / 60_000L).toInt() + 6.dp).padding(top = 4.dp),
                        )
                        t += HALF_HOUR
                    }
                }
            }
        }

        // ---- rows
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
            items(channels, key = { it.key }) { ch ->
                val list = programs[ch.key].orEmpty()
                Row(Modifier.fillMaxWidth().height(ROW_H)) {
                    Row(
                        Modifier.width(NAME_W).fillMaxHeight().padding(end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MuiText("${ch.number}", size = 12, color = Mui.Dim, modifier = Modifier.width(34.dp))
                        MuiLogo(ch.logo, 34.dp)
                        Spacer(Modifier.width(10.dp))
                        MuiText(ch.name, size = 14, weight = if (ch.key == playingKey) FontWeight.Bold else FontWeight.Medium,
                            color = if (ch.key == playingKey) Mui.accent else Mui.Text)
                    }
                    Box(Modifier.weight(1f).fillMaxHeight().horizontalScroll(hScroll)) {
                        Box(
                            Modifier.width(totalW).fillMaxHeight().drawBehind {
                                val x = ((now - windowStart) / 60_000f) * PPM.toPx()
                                drawRect(Mui.Live, Offset(x, 0f), Size(2.dp.toPx(), size.height))
                            }
                        ) {
                            val inWindow = list.filter { it.stopMs > windowStart && it.startMs < windowEnd }
                            if (inWindow.isEmpty()) {
                                GuideCell(
                                    x = 0.dp, w = totalW, title = "No information", time = null, live = false,
                                    requester = if (ch.key == startKey) startReq else null,
                                    onFocus = { selected = ch to null },
                                    onOk = { onWatch(ch) }, onLong = { onChannelMenu(ch) },
                                )
                            } else inWindow.forEach { p ->
                                val isSel by remember(ch.key, p) {
                                    androidx.compose.runtime.derivedStateOf { selected?.first?.key == ch.key && selected?.second === p }
                                }
                                val s = maxOf(p.startMs, windowStart)
                                val e = minOf(p.stopMs, windowEnd)
                                val x = PPM * ((s - windowStart) / 60_000L).toInt()
                                val w = (PPM * ((e - s) / 60_000L).toInt() - 4.dp).coerceAtLeast(28.dp)
                                val live = p.isLive(now)
                                GuideCell(
                                    x = x, w = w, title = p.title, time = formatClock(p.startMs, use24h), live = live,
                                    requester = if (isSel) selReq else if (ch.key == startKey && live) startReq else null,
                                    onFocus = { selected = ch to p },
                                    onOk = { if (live) onWatch(ch) else menu = ch to p },
                                    onLong = { menu = ch to p },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val m = menu
    if (m != null) {
        val (ch, p) = m
        MuiMenu(
            title = p?.title ?: ch.name,
            subtitle = p?.let { "${ch.name} · ${formatClock(it.startMs, use24h)} – ${formatClock(it.stopMs, use24h)}" } ?: ch.name,
            onClose = { menu = null; restore++ },
            items = buildList {
                if (p == null || p.isLive(now)) add(MuiItem("Watch now") { menu = null; onWatch(ch) })
                if (p != null && vm.canWatchFromStart(ch) && p.startMs < now) {
                    add(MuiItem("Watch from the start") {
                        menu = null
                        val ok = if (p.isLive(now)) vm.watchFromStart(ch) else vm.playCatchup(ch, p)
                        if (ok) onWatch(ch) else LiveTvNotice.show("This channel can't replay that")
                    })
                }
                if (p != null && p.stopMs > now) add(MuiItem("Record") { menu = null; LiveTvNotice.show(vm.scheduler.add(ch, p)) })
                if (p != null && p.startMs > now) add(MuiItem("Remind me") { menu = null; vm.toggleReminder(ch, p) })
                add(MuiItem("Channel options") { menu = null; onChannelMenu(ch) })
            },
        )
    }
}

@Composable
private fun GuideCell(
    x: androidx.compose.ui.unit.Dp,
    w: androidx.compose.ui.unit.Dp,
    title: String,
    time: String?,
    live: Boolean,
    requester: FocusRequester?,
    onFocus: () -> Unit,
    onOk: () -> Unit,
    onLong: () -> Unit,
) {
    MuiFocusBox(
        Modifier.offset(x = x).width(w).fillMaxHeight().padding(vertical = 3.dp, horizontal = 2.dp),
        shape = RoundedCornerShape(12.dp),
        scale = 1f,
        requester = requester,
        onFocusChange = { if (it) onFocus() },
        onClick = onOk,
        onLong = onLong,
    ) { focused ->
        Column(
            Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp))
                .background(if (focused) Mui.Raised else if (live) Mui.Card else Mui.Panel)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
        ) {
            MuiText(title, size = 14, weight = if (live) FontWeight.SemiBold else FontWeight.Normal)
            if (time != null) MuiText(time, size = 11, color = Mui.Dim)
        }
    }
}
