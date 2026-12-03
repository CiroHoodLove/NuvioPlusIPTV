package com.nuvio.tv.livetv.mui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import com.nuvio.tv.R
import com.nuvio.tv.livetv.model.ChannelGroup
import com.nuvio.tv.livetv.model.EpgProgram
import com.nuvio.tv.livetv.model.LiveChannel
import com.nuvio.tv.livetv.record.LiveTvNotice
import com.nuvio.tv.livetv.ui.LiveTvViewModel
import java.text.DateFormat
import java.util.Date

/** Past shows of a channel with an archive: pick one to replay it. */
@Composable
internal fun MuiArchiveSheet(vm: LiveTvViewModel, channel: LiveChannel, onBack: () -> Unit, onPlay: () -> Unit) {
    val now = vm.now.value
    val past = remember(channel.key) {
        vm.programs.value[channel.key].orEmpty().filter { it.stopMs <= now && it.stopMs > now - 7 * 24 * 3_600_000L }.sortedByDescending { it.startMs }.take(60)
    }
    val none = stringResource(R.string.mui7_archive_none)
    val cannot = stringResource(R.string.mui7_cannot_replay)
    val fmt = remember { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT) }
    MuiMenu(
        title = stringResource(R.string.mui7_archive_title), subtitle = channel.name, onClose = onBack, wide = true,
        items = if (past.isEmpty()) listOf(MuiItem(none, header = true)) else past.map { p ->
            MuiItem(p.title, hint = fmt.format(Date(p.startMs)), icon = Icons.Filled.Check.takeIf { false }) {
                if (vm.playCatchup(channel, p)) onPlay() else LiveTvNotice.show(cannot)
            }
        },
    )
}

/** What the guide says about a show: its time, kind, episode and text. */
@Composable
internal fun MuiProgramInfo(channel: LiveChannel, program: EpgProgram?, use24h: Boolean, onBack: () -> Unit) {
    val fmt = remember { DateFormat.getTimeInstance(DateFormat.SHORT) }
    MuiMenu(
        title = program?.title ?: channel.name, subtitle = channel.name, onClose = onBack, wide = true,
        items = buildList {
            if (program == null) add(MuiItem(stringResource(R.string.mui7_info_none), header = true))
            else {
                add(MuiItem(fmt.format(Date(program.startMs)) + " – " + fmt.format(Date(program.stopMs)), header = true))
                listOfNotNull(program.category, program.episode, program.year?.toString()).filter { it.isNotBlank() }
                    .takeIf { it.isNotEmpty() }?.let { add(MuiItem(it.joinToString(" · "), header = true)) }
                program.description?.takeIf { it.isNotBlank() }?.let { add(MuiItem(it, header = true)) }
                if (program.people.isNotEmpty()) add(MuiItem(program.people.take(8).joinToString(", "), header = true))
            }
            add(MuiItem(stringResource(R.string.mui7_close), icon = Icons.Filled.Check) { onBack() })
        },
        focusIndex = 0.coerceAtLeast(0),
    )
}

/** Copy one channel to another group. */
@Composable
internal fun MuiCopyOne(vm: LiveTvViewModel, channel: LiveChannel, onBack: () -> Unit, onDone: () -> Unit) {
    val targets = remember(channel.key) { vm.copyTargets(channel) }
    MuiMenu(
        title = stringResource(R.string.mui7_copy_to_title), subtitle = channel.name, onClose = onBack,
        items = targets.map { g -> MuiItem(g.title, hint = "${g.count}", icon = Icons.Filled.ContentCopy) { vm.copyToGroup(g.id, channel); onDone() } },
    )
}

/** Copy several channels of the category you are in: pick the group, then the channels. */
@Composable
internal fun MuiCopySeveral(vm: LiveTvViewModel, channel: LiveChannel, channels: List<LiveChannel>, onBack: () -> Unit, onDone: () -> Unit) {
    val targets = remember(channel.key) { vm.bulkCopyTargets().filter { it.id != channel.groupId } }
    val chosen = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<ChannelGroup?>(null) }
    val none = stringResource(R.string.mui7_copied_none)
    val copied = stringResource(R.string.mui7_copied_n)
    val target = chosen.value
    if (target == null) {
        MuiMenu(
            title = stringResource(R.string.mui7_copy_to_title), subtitle = stringResource(R.string.mui7_copy_several), onClose = onBack,
            items = targets.map { g -> MuiItem(g.title, hint = "${g.count}", icon = Icons.Filled.ContentCopy) { chosen.value = g } },
        )
        return
    }
    MuiChecklist(
        title = stringResource(R.string.mui7_copy_pick_title), subtitle = target.title,
        rows = channels.map { it.key to "${it.number}  ${it.name}" },
        checked0 = setOf(channel.key),
        onLabel = stringResource(R.string.mui7_copy_picked), offLabel = stringResource(R.string.mui7_copy_not_picked),
        onIcon = Icons.Filled.ContentCopy, offIcon = Icons.Filled.ContentCopy,
        onSave = { keys ->
            val n = vm.copyChannelsToGroup(target.id, channels.filter { it.key in keys })
            LiveTvNotice.show(if (n == 0) none else String.format(copied, n, target.title))
        },
        onClose = onDone, onBack = { chosen.value = null },
    )
}

/** Which channels of this category show. */
@Composable
internal fun MuiChannelVisibility(vm: LiveTvViewModel, onBack: () -> Unit, onDone: () -> Unit) {
    val all = remember { vm.channelsWithHidden() }
    val hiddenNow = vm.userState.value.hiddenChannels
    MuiChecklist(
        title = stringResource(R.string.mui7_manage_visibility), subtitle = stringResource(R.string.mui7_vis_ch_hint),
        rows = all.map { it.key to "${it.number}  ${it.name}" },
        checked0 = all.map { it.key }.filter { it !in hiddenNow }.toSet(),
        onLabel = stringResource(R.string.mui7_shown), offLabel = stringResource(R.string.mui7_hidden),
        onIcon = Icons.Filled.Visibility, offIcon = Icons.Filled.VisibilityOff,
        onSave = { shown -> vm.saveVisibility(all, all.map { it.key }.filter { it !in shown }.toSet()) },
        onClose = onDone, onBack = onBack,
    )
}
