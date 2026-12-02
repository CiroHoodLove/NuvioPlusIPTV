package com.nuvio.tv.livetv.mui

import androidx.compose.ui.res.stringResource
import com.nuvio.tv.R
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.layout.onSizeChanged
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
    // The guide fits whatever room it gets: the channel column is about a quarter of the width and the
    // timeline shows roughly three hours, on a 32" TV, a 4K screen or a monitor alike, with nothing cut off.
    var wPx by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val density = LocalDensity.current
    val wDp = with(density) { wPx.toDp() }
    val nameW = if (wDp > 0.dp) (wDp * 0.26f).coerceIn(190.dp, 330.dp) else NAME_W
    val ppm = if (wDp > 0.dp) ((wDp - nameW) / 195f).coerceIn(3.4.dp, 6.5.dp) else PPM
    val windowStart = remember(now / HALF_HOUR) { (now - 45 * 60_000L) / HALF_HOUR * HALF_HOUR }
    val windowEnd = windowStart + 12 * 60 * 60_000L
    val totalW = ppm * ((windowEnd - windowStart) / 60_000L).toInt()
    val hScroll = rememberScrollState()
    val listState = rememberLazyListState()
    var selected by remember { mutableStateOf<Pair<LiveChannel, EpgProgram?>?>(null) }
    var menu by remember { mutableStateOf<Pair<LiveChannel, EpgProgram?>?>(null) }
    val startReq = remember { FocusRequester() }
    val selReq = remember { FocusRequester() }
    var restore by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val startKey = playingKey?.takeIf { k -> channels.any { it.key == k } } ?: channels.firstOrNull()?.key

    LaunchedEffect(wPx > 0) {
        if (wPx == 0) return@LaunchedEffect
        hScroll.scrollTo(with(density) { (((now - windowStart) / 60_000f - 50f) * ppm.toPx()).toInt().coerceAtLeast(0) })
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
    Column(Modifier.fillMaxSize().onSizeChanged { wPx = it.width }) {
        // ---- ruler (the red chip is now)
        val nowX = ppm * (((now - windowStart) / 60_000f)).toInt()
        Row(Modifier.fillMaxWidth().height(61.dp)) {
            Box(Modifier.width(nameW).fillMaxHeight(), contentAlignment = Alignment.BottomStart) {
                MuiText(dateLabel, size = 15, color = Mui.Dim, weight = FontWeight.Bold, modifier = Modifier.padding(bottom = 22.dp))
            }
            Box(Modifier.weight(1f).fillMaxHeight().horizontalScroll(hScroll)) {
                Box(Modifier.width(totalW).fillMaxHeight()) {
                    var t = windowStart
                    while (t < windowEnd) {
                        val x = ppm * ((t - windowStart) / 60_000L).toInt()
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
                        Modifier.width(nameW).fillMaxHeight().padding(end = 12.dp),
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
                            Modifier.width(totalW).fillMaxHeight().drawWithContent {
                                drawContent()
                                val x = ((now - windowStart) / 60_000f) * ppm.toPx()
                                drawRect(Mui.Live, Offset(x - 1.dp.toPx(), 0f), Size(2.dp.toPx(), size.height))
                            }
                        ) {
                            val inWindow = list.filter { it.stopMs > windowStart && it.startMs < windowEnd }
                            if (inWindow.isEmpty()) {
                                GuideCell(
                                    x = 0.dp, w = totalW, title = stringResource(R.string.mui_no_information), live = false, past = false, progress = 0f,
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
                                val x = ppm * ((s - windowStart) / 60_000L).toInt()
                                val w = (ppm * ((e - s) / 60_000L).toInt() - 4.dp).coerceAtLeast(28.dp)
                                val live = p.isLive(now)
                                GuideCell(
                                    x = x, w = w, title = p.title, live = live, past = p.stopMs <= now,
                                    progress = if (live) p.progress(now) else 0f,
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
                MuiPill(stringResource(R.string.mui_watch), selected = true, vector = Icons.Filled.Tv, onClick = {
                    if (p == null || p.isLive(now)) onWatch(sel.first) else menu = sel.first to p
                })
                if (p != null && p.stopMs > now) {
                    Spacer(Modifier.width(10.dp))
                    MuiPill(stringResource(R.string.mui_record), selected = false, vector = Icons.Filled.RadioButtonUnchecked, off = Color.Transparent, onClick = { LiveTvNotice.show(vm.scheduler.add(sel.first, p)) })
                }
            } else {
                MuiText(stringResource(R.string.mui_move_over_a_show_to_see_it_here), size = 17, color = Mui.Dim, modifier = Modifier.padding(start = 8.dp))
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
                if (p == null || p.isLive(now)) add(MuiItem(stringResource(R.string.mui_watch_now), icon = Icons.Filled.Tv) { menu = null; onWatch(ch) })
                if (p != null && vm.canWatchFromStart(ch) && p.startMs < now) {
                    add(MuiItem(stringResource(R.string.mui_watch_from_the_start), icon = Icons.Filled.Replay) {
                        menu = null
                        val ok = if (p.isLive(now)) vm.watchFromStart(ch) else vm.playCatchup(ch, p)
                        if (ok) onWatch(ch) else LiveTvNotice.show("This channel can't replay that")
                    })
                }
                if (p != null && p.stopMs > now) add(MuiItem(stringResource(R.string.mui_record), icon = Icons.Filled.FiberManualRecord) { menu = null; LiveTvNotice.show(vm.scheduler.add(ch, p)) })
                if (p != null && p.startMs > now) add(MuiItem(stringResource(R.string.mui_remind_me), icon = Icons.Filled.Notifications) { menu = null; vm.toggleReminder(ch, p) })
                add(MuiItem(stringResource(R.string.mui_channel_options), icon = Icons.Filled.MoreHoriz) { menu = null; onChannelMenu(ch) })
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
    progress: Float,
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
        val accent = Mui.accent
        Box(
            Modifier.fillMaxSize().clip(RoundedCornerShape(14.dp))
                // Now: tinted with the accent; the show under the cursor: the lighter highlight and an accent bar.
                .background(if (focused) Mui.Focus else if (live) accent.copy(alpha = 0.14f) else Mui.Card)
                .drawBehind {
                    if (focused) {
                        drawRoundRect(
                            accent, Offset(0f, size.height * 0.2f), Size(4.dp.toPx(), size.height * 0.6f),
                            androidx.compose.ui.geometry.CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                        )
                    }
                    if (live && progress > 0f) {
                        drawRect(accent.copy(alpha = 0.85f), Offset(0f, size.height - 3.dp.toPx()), Size(size.width * progress.coerceIn(0f, 1f), 3.dp.toPx()))
                    }
                }
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            MuiText(title, size = 17, weight = FontWeight.SemiBold,
                color = if (past && !focused) Mui.Dim else Mui.Text)
        }
    }
}
