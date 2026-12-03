package com.nuvio.tv.livetv.mui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tv
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.nuvio.tv.R
import com.nuvio.tv.livetv.model.LiveChannel
import com.nuvio.tv.livetv.player.ChannelAudioSync
import com.nuvio.tv.livetv.player.LivePlaybackState
import com.nuvio.tv.livetv.record.LiveTvNotice
import com.nuvio.tv.livetv.ui.LiveTvViewModel

/** The player's side sheets besides the channel list. Each is a plain menu with its own icons. */
internal enum class PlayerSheet { GEAR, SUBS, RECORD_UNTIL, SLEEP, INFO, SYNC, BACKUPS, QUICK }

/** The sheets that open from the gear sheet go back to it; the others close. */
internal fun PlayerSheet.parent(): PlayerSheet? = when (this) {
    PlayerSheet.SUBS, PlayerSheet.RECORD_UNTIL, PlayerSheet.SLEEP, PlayerSheet.INFO, PlayerSheet.SYNC -> PlayerSheet.GEAR
    else -> null
}

@Composable
internal fun MuiPlayerSheet(
    sheet: PlayerSheet,
    vm: LiveTvViewModel,
    channel: LiveChannel,
    pb: LivePlaybackState,
    isFavorite: Boolean,
    open: (PlayerSheet?) -> Unit,
    onAudio: () -> Unit,
    onOptions: () -> Unit,
    onPickChannel: (LiveChannel) -> Unit,
) {
    val back: () -> Unit = { open(sheet.parent()) }
    val close: () -> Unit = { open(null) }
    when (sheet) {
        PlayerSheet.GEAR -> {
            val recording = remember(channel.key, pb.isPlaying) { vm.recorder.activeFor(channel.key) != null }
            val subsOn = remember(channel.key, pb.isPlaying) { runCatching { vm.playback.captionsOn() }.getOrDefault(false) }
            val audioTracks = remember(channel.key, pb.isPlaying) { runCatching { vm.playback.audioTracks() }.getOrDefault(emptyList()) }
            val sleepAt by vm.sleepAtMs.collectAsState()
            val noLangs = stringResource(R.string.mui7_no_other_langs)
            MuiMenu(
                title = stringResource(R.string.mui7_gear_title), subtitle = channel.name, onClose = close,
                items = buildList {
                    add(MuiItem(stringResource(if (recording) R.string.mui7_stop_recording else R.string.mui_record),
                        icon = if (recording) Icons.Filled.Stop else Icons.Filled.FiberManualRecord) { vm.toggleRecording(channel) { LiveTvNotice.show(it) }; close() })
                    if (!recording) add(MuiItem(stringResource(R.string.mui7_record_until), icon = Icons.Filled.Timer) { open(PlayerSheet.RECORD_UNTIL) })
                    add(MuiItem(stringResource(R.string.mui7_audio_lang), hint = runCatching { vm.playback.audioLabel() }.getOrNull(), icon = Icons.Filled.Headphones) {
                        if (audioTracks.size > 1) onAudio() else LiveTvNotice.show(noLangs)
                    })
                    add(MuiItem(stringResource(R.string.mui7_subtitles), hint = stringResource(if (subsOn) R.string.mui7_on else R.string.mui7_subs_off), icon = Icons.Filled.ClosedCaption) { open(PlayerSheet.SUBS) })
                    add(MuiItem(stringResource(R.string.mui7_audio_sync), hint = ChannelAudioSync.ms(channel.key).let { if (it == 0) null else "$it ms" }, icon = Icons.Filled.GraphicEq) { open(PlayerSheet.SYNC) })
                    add(MuiItem(stringResource(R.string.mui7_favorite), icon = if (isFavorite) Icons.Filled.Star else Icons.Filled.StarBorder) { vm.toggleFavorite(channel); close() })
                    add(MuiItem(stringResource(R.string.mui_add_to_multiview), icon = Icons.Filled.GridView) {
                        com.nuvio.tv.livetv.multiview.MultiviewQueue.addAndAnnounce(channel.key); close()
                    })
                    add(MuiItem(stringResource(R.string.mui7_sleep), hint = sleepAt?.let { m -> "${((m - System.currentTimeMillis()) / 60_000L + 1).coerceAtLeast(1)} min" }, icon = Icons.Filled.Bedtime) { open(PlayerSheet.SLEEP) })
                    add(MuiItem(stringResource(R.string.mui7_stream_info), icon = Icons.Filled.Info) { open(PlayerSheet.INFO) })
                    add(MuiItem(stringResource(R.string.mui_channel_options), icon = Icons.Filled.MoreHoriz) { onOptions() })
                },
            )
        }
        PlayerSheet.SUBS -> {
            val opts = remember(channel.key) { runCatching { vm.playback.subtitleTracks() }.getOrDefault(emptyList()) }
            val off = stringResource(R.string.mui7_subs_off)
            MuiMenu(
                title = stringResource(R.string.mui7_subtitles), subtitle = channel.name, onClose = back,
                items = if (opts.isEmpty()) listOf(MuiItem(stringResource(R.string.mui7_subs_none), header = true)) else buildList {
                    add(MuiItem(off, selected = opts.none { it.selected }, icon = Icons.Filled.ClosedCaption) { vm.playback.pickSubtitle(null); close() })
                    opts.forEach { o -> add(MuiItem(o.label, selected = o.selected, icon = Icons.Filled.Check.takeIf { o.selected } ?: Icons.Filled.ClosedCaption) { vm.playback.pickSubtitle(o); close() }) }
                },
            )
        }
        PlayerSheet.RECORD_UNTIL -> {
            val untilEnd = vm.showEndStopMs(channel)
            MuiMenu(
                title = stringResource(R.string.mui7_record_until), subtitle = channel.name, onClose = back,
                items = buildList {
                    if (untilEnd != null) add(MuiItem(stringResource(R.string.mui7_until_end), icon = Icons.Filled.FiberManualRecord) { vm.startRecording(channel, untilEnd) { LiveTvNotice.show(it) }; close() })
                    listOf(30, 60, 90, 120, 180).forEach { m ->
                        add(MuiItem(if (m % 60 == 0 && m > 60) String.format(stringResource(R.string.mui7_until_hours), m / 60) else String.format(stringResource(R.string.mui7_until_min), m), icon = Icons.Filled.Timer) {
                            vm.startRecording(channel, System.currentTimeMillis() + m * 60_000L) { LiveTvNotice.show(it) }; close()
                        })
                    }
                },
            )
        }
        PlayerSheet.SLEEP -> MuiMenu(
            title = stringResource(R.string.mui7_sleep), subtitle = channel.name, onClose = back,
            items = buildList {
                add(MuiItem(stringResource(R.string.mui7_sleep_off), icon = Icons.Filled.Bedtime) { vm.setSleepTimer(null); LiveTvNotice.show("Sleep timer off"); close() })
                listOf(15, 30, 45, 60, 90, 120).forEach { m ->
                    add(MuiItem(String.format(stringResource(R.string.mui7_sleep_min), m), icon = Icons.Filled.Timer) { vm.setSleepTimer(m); LiveTvNotice.show("Sleep timer: $m min"); close() })
                }
            },
        )
        PlayerSheet.SYNC -> {
            // Stays open while you press OK, so a few presses reach the right delay.
            val values by ChannelAudioSync.values.collectAsState()
            val ms = values[channel.key] ?: 0
            MuiMenu(
                title = stringResource(R.string.mui7_audio_sync), subtitle = String.format(stringResource(R.string.mui7_sync_now), ms), onClose = back,
                items = listOf(
                    MuiItem(stringResource(R.string.mui7_sync_earlier), icon = Icons.Filled.FastForward) { ChannelAudioSync.set(channel.key, ms - ChannelAudioSync.STEP_MS) },
                    MuiItem(stringResource(R.string.mui7_sync_later), icon = Icons.Filled.History) { ChannelAudioSync.set(channel.key, ms + ChannelAudioSync.STEP_MS) },
                    MuiItem(stringResource(R.string.mui7_sync_reset), icon = Icons.Filled.Check) { ChannelAudioSync.set(channel.key, 0) },
                ),
            )
        }
        PlayerSheet.INFO -> {
            val rows = remember(channel.key, pb.videoHeight) { streamRows(vm, channel, pb) }
            MuiMenu(
                title = stringResource(R.string.mui7_stream_info), subtitle = channel.name, onClose = back,
                items = rows.map { (k, v) -> MuiItem(k, hint = v) {} } + MuiItem(stringResource(R.string.mui7_close), icon = Icons.Filled.Check) { back() },
            )
        }
        PlayerSheet.BACKUPS -> {
            val feeds = remember(channel.key) { vm.backupsFor(channel) }
            val playing = stringResource(R.string.mui7_backup_playing)
            MuiMenu(
                title = stringResource(R.string.mui7_backups_title), subtitle = channel.name, onClose = close,
                items = if (feeds.size < 2) listOf(MuiItem(stringResource(R.string.mui7_backups_none), header = true)) else feeds.mapIndexed { i, c ->
                    MuiItem(c.name, hint = if (i == 0) playing else c.group, logo = c.logo, selected = i == 0, icon = Icons.Filled.Tv) { if (i > 0) onPickChannel(c) else close() }
                },
            )
        }
        PlayerSheet.QUICK -> {
            val user by vm.userState.collectAsState()
            val list = remember(user.recent) { user.recent.mapNotNull { vm.channelByKey(it) }.filter { it.key != channel.key }.take(30) }
            MuiMenu(
                title = stringResource(R.string.mui7_quick), subtitle = null, onClose = close, wide = true,
                items = if (list.isEmpty()) listOf(MuiItem(stringResource(R.string.mui7_quick_none), header = true))
                else list.map { c -> MuiItem("${c.number}  ${c.name}", logo = c.logo, icon = Icons.Filled.History) { onPickChannel(c) } },
            )
        }
    }
}

private fun streamRows(vm: LiveTvViewModel, channel: LiveChannel, pb: LivePlaybackState): List<Pair<String, String>> = buildList {
    add("Channel" to "${channel.number}  ${channel.name}")
    if (pb.videoHeight > 0) add("Resolution" to (qualityLabel(pb.videoHeight)?.let { "${pb.videoHeight}p  ($it)" } ?: "${pb.videoHeight}p"))
    runCatching { vm.playback.audioLabel() }.getOrNull()?.let { add("Audio" to it) }
    runCatching { vm.playback.captionsInfo() }.getOrNull()?.takeIf { it.isNotBlank() }?.let { add("Captions" to it) }
}
