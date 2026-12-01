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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Tv
import coil3.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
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
import androidx.compose.ui.graphics.Color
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
private val PPM = 5.5.dp        // width of one minute (design: 165 px per half hour)
private val NAME_W = 313.dp
private val ROW_H = 64.dp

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
    groupTitle: String,
    onWatch: (LiveChannel) -> Unit,
    onChannelMenu: (LiveChannel) -> Unit,
) {
    val windowStart = remember(now / HALF_HOUR) { (now - 45 * 60_000L) / HALF_HOUR * HALF_HOUR }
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
        hScroll.scrollTo(with(density) { (((now - windowStart) / 60_000f - 50f) * PPM.toPx()).toInt().coerceAtLeast(0) })
        val idx = channels.indexOfFirst { it.key == startKey }.coerceAtLeast(0)
        listState.scrollToItem((idx - 2).coerceAtLeast(0))
        delay(120)
        runCatching { startReq.requestFocus() }
    }
    LaunchedEffect(restore) {
        if (restore > 0) {
            delay(60)
            if (runCatching { selReq.requestFocus() }.isFailure) runCatching { startReq.requestFocus() }
        }
    }
    LaunchedEffect(listState, channels) {
        snapshotFlow { listState.firstVisibleItemIndex }.collect { i ->
            vm.ensureGuideRange(windowStart, windowEnd, channels.drop(i).take(40).map { it.key })
        }
    }

    val dateLabel = remember(now / 3_600_000L, groupTitle) {
        (groupTitle + " · " + SimpleDateFormat("EEE d MMM", Locale.getDefault()).format(Date(now))).uppercase()
    }
    Column(Modifier.fillMaxSize()) {
        // ---- ruler (the red chip is now)
        val nowX = PPM * (((now - windowStart) / 60_000f)).toInt()
        Row(Modifier.fillMaxWidth().height(61.dp)) {
            Box(Modifier.width(NAME_W).fillMaxHeight(), contentAlignment = Alignment.BottomStart) {
                MuiText(dateLabel, size = 15, color = Mui.Dim, weight = FontWeight.Bold, modifier = Modifier.padding(bottom = 22.dp))
            }
            Box(Modifier.weight(1f).fillMaxHeight().horizontalScroll(hScroll)) {
                Box(Modifier.width(totalW).fillMaxHeight()) {
                    var t = windowStart
                    while (t < windowEnd) {
                        val x = PPM * ((t - windowStart) / 60_000L).toInt()
                        if (kotlin.math.abs((x - nowX).value) > 40f) {
                            MuiText(
                                formatClock(t, use24h), size = 15, color = Mui.Dim, weight = FontWeight.SemiBold,
                                modifier = Modifier.align(Alignment.BottomStart).offset(x = x - 22.dp).padding(bottom = 14.dp),
                            )
                        }
                        t += HALF_HOUR
                    }
                    Box(
                        Modifier.offset(x = nowX - 28.dp).clip(RoundedCornerShape(8.dp))
                            .background(Mui.Live).padding(horizontal = 10.dp, vertical = 2.dp)
                    ) { MuiText(formatClock(now, use24h), size = 15, weight = FontWeight.Bold, color = Color.White) }
                }
            }
        }

        // ---- rows
        LazyColumn(state = listState, modifier = Modifier.weight(1f).fillMaxWidth()) {
            items(channels, key = { it.key }) { ch ->
                val list = programs[ch.key].orEmpty()
                Row(Modifier.fillMaxWidth().height(ROW_H)) {
                    Row(
                        Modifier.width(NAME_W).fillMaxHeight().padding(end = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MuiLogo(ch.logo, 42.dp, name = ch.name)
                        Spacer(Modifier.width(13.dp))
                        Column(Modifier.weight(1f)) {
                            MuiText(ch.name, size = 17, weight = FontWeight.Bold)
                            MuiText("${ch.number}", size = 15, color = Mui.Dim)
                        }
                    }
                    Box(Modifier.weight(1f).fillMaxHeight().horizontalScroll(hScroll)) {
                        Box(
                            Modifier.width(totalW).fillMaxHeight().drawBehind {
                                val x = ((now - windowStart) / 60_000f) * PPM.toPx()
                                drawRect(Mui.Live, Offset(x - 1.dp.toPx(), 0f), Size(2.dp.toPx(), size.height))
                            }
                        ) {
                            val inWindow = list.filter { it.stopMs > windowStart && it.startMs < windowEnd }
                            if (inWindow.isEmpty()) {
                                GuideCell(
                                    x = 0.dp, w = totalW, title = "No information", live = false, past = false,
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
                                    x = x, w = w, title = p.title, live = live, past = p.stopMs <= now,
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

        // ---- detail card for the show you are on
        Spacer(Modifier.height(16.dp))
        val sel = selected
        Row(
            Modifier.fillMaxWidth().height(130.dp).muiCard().padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (sel != null) {
                val p = sel.second
                Box(Modifier.size(width = 173.dp, height = 97.dp).clip(RoundedCornerShape(10.dp)).background(Mui.Raised), contentAlignment = Alignment.Center) {
                    // The show's picture, or the whole channel tile (never a cropped logo) when it has none.
                    if (!p?.icon.isNullOrBlank()) AsyncImage(model = p?.icon, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    else MuiLogo(sel.first.logo, 80.dp, name = sel.first.name)
                }
                Spacer(Modifier.width(22.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (p != null && p.isLive(now)) {
                            Box(Modifier.clip(RoundedCornerShape(6.dp)).background(Mui.LiveBg).padding(horizontal = 9.dp, vertical = 2.dp)) {
                                MuiText("NOW", size = 14, weight = FontWeight.Bold, color = Mui.Live)
                            }
                            Spacer(Modifier.width(12.dp))
                        }
                        MuiText(
                            if (p != null) "${formatClock(p.startMs, use24h)} – ${formatClock(p.stopMs, use24h)} · " + listOfNotNull(p.category, sel.first.name).joinToString(" · ")
                            else sel.first.name,
                            size = 16, color = Mui.Dim,
                        )
                    }
                    MuiText(p?.title ?: "No guide for this channel", size = 25, weight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
                    if (!p?.description.isNullOrBlank()) MuiText(p?.description ?: "", size = 16, color = Mui.Dim, modifier = Modifier.padding(top = 2.dp))
                }
                Spacer(Modifier.width(12.dp))
                MuiPill("Watch", selected = true, vector = Icons.Filled.Tv, onClick = {
                    if (p == null || p.isLive(now)) onWatch(sel.first) else menu = sel.first to p
                })
                if (p != null && p.stopMs > now) {
                    Spacer(Modifier.width(10.dp))
                    MuiPill("Record", selected = false, vector = Icons.Filled.RadioButtonUnchecked, off = Color.Transparent, onClick = { LiveTvNotice.show(vm.scheduler.add(sel.first, p)) })
                }
            } else {
                MuiText("Move over a show to see it here", size = 17, color = Mui.Dim, modifier = Modifier.padding(start = 8.dp))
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
                if (p == null || p.isLive(now)) add(MuiItem("Watch now", icon = Icons.Filled.Tv) { menu = null; onWatch(ch) })
                if (p != null && vm.canWatchFromStart(ch) && p.startMs < now) {
                    add(MuiItem("Watch from the start", icon = Icons.Filled.Replay) {
                        menu = null
                        val ok = if (p.isLive(now)) vm.watchFromStart(ch) else vm.playCatchup(ch, p)
                        if (ok) onWatch(ch) else LiveTvNotice.show("This channel can't replay that")
                    })
                }
                if (p != null && p.stopMs > now) add(MuiItem("Record", icon = Icons.Filled.FiberManualRecord) { menu = null; LiveTvNotice.show(vm.scheduler.add(ch, p)) })
                if (p != null && p.startMs > now) add(MuiItem("Remind me", icon = Icons.Filled.Notifications) { menu = null; vm.toggleReminder(ch, p) })
                add(MuiItem("Channel options", icon = Icons.Filled.MoreHoriz) { menu = null; onChannelMenu(ch) })
            },
        )
    }
}

@Composable
private fun GuideCell(
    x: androidx.compose.ui.unit.Dp,
    w: androidx.compose.ui.unit.Dp,
    title: String,
    live: Boolean,
    past: Boolean,
    requester: FocusRequester?,
    onFocus: () -> Unit,
    onOk: () -> Unit,
    onLong: () -> Unit,
) {
    MuiFocusBox(
        Modifier.offset(x = x).width(w).fillMaxHeight().padding(vertical = 4.dp, horizontal = 2.dp),
        shape = RoundedCornerShape(14.dp),
        scale = 1f,
        requester = requester,
        onFocusChange = { if (it) onFocus() },
        onClick = onOk,
        onLong = onLong,
    ) { focused ->
        Box(
            Modifier.fillMaxSize().clip(RoundedCornerShape(14.dp))
                .background(if (focused) Mui.Raised else Mui.Card)
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            MuiText(title, size = 17, weight = FontWeight.SemiBold,
                color = if (past && !focused) Mui.Dim else Mui.Text)
        }
    }
}
