@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.nuvio.tv.livetv.mui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.tv.livetv.model.ChannelGroup
import com.nuvio.tv.livetv.model.LiveChannel
import com.nuvio.tv.livetv.record.LiveTvNotice
import com.nuvio.tv.livetv.ui.LiveTvViewModel
import kotlinx.coroutines.delay

/** One line in a drawer menu. */
internal class MuiItem(
    val label: String,
    val hint: String? = null,
    val logo: String? = null,
    val danger: Boolean = false,
    val selected: Boolean = false,
    /** A heading inside the list: plain text, never focused. */
    val header: Boolean = false,
    val onClick: () -> Unit = {},
)

/**
 * A drawer that slides over the right side (no animation: it just appears), holds the focus
 * until closed, and closes with Back.
 */
@Composable
internal fun MuiMenu(
    title: String,
    subtitle: String? = null,
    items: List<MuiItem>,
    onClose: () -> Unit,
    wide: Boolean = false,
    focusIndex: Int = 0,
    header: (@Composable () -> Unit)? = null,
) {
    BackHandler(onBack = onClose)
    val first = remember { FocusRequester() }
    val startAt = if (focusIndex > 0) focusIndex else items.indexOfFirst { !it.header }.coerceAtLeast(0)
    val listState = androidx.compose.foundation.lazy.rememberLazyListState(
        initialFirstVisibleItemIndex = (startAt - 3).coerceAtLeast(0)
    )
    LaunchedEffect(Unit) {
        delay(40)
        runCatching { first.requestFocus() }
    }
    Box(Modifier.fillMaxSize().background(Mui.Scrim)) {
        Column(
            Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(if (wide) 560.dp else 420.dp)
                .background(Mui.Panel).padding(horizontal = 26.dp, vertical = 28.dp)
                .focusProperties { exit = { FocusRequester.Cancel } }
                .focusGroup()
        ) {
            MuiText(title, size = 22, weight = FontWeight.Bold)
            if (subtitle != null) MuiText(subtitle, size = 14, color = Mui.Dim, modifier = Modifier.padding(top = 4.dp))
            Spacer(Modifier.height(14.dp))
            header?.invoke()
            LazyColumn(state = listState, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(items) { i, it ->
                    if (it.header) {
                        MuiText(it.label, size = 13, color = Mui.Dim, weight = FontWeight.SemiBold,
                            modifier = Modifier.padding(top = 10.dp, start = 4.dp))
                        return@itemsIndexed
                    }
                    MuiFocusBox(
                        Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        scale = 1f,
                        requester = if (i == startAt) first else null,
                        onClick = it.onClick,
                    ) { focused ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                                .background(if (focused) Mui.Raised else Mui.Card)
                                .padding(horizontal = 16.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (it.logo != null) {
                                MuiLogo(it.logo, 34.dp)
                                Spacer(Modifier.width(12.dp))
                            }
                            Column(Modifier.weight(1f)) {
                                MuiText(it.label, size = 16, weight = FontWeight.Medium,
                                    color = if (it.danger) Mui.Live else Mui.Text)
                                if (it.hint != null) MuiText(it.hint, size = 12, color = Mui.Dim)
                            }
                            if (it.selected) MuiText("✓", size = 16, color = Mui.accent, weight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

/** A text box (rename, channel number, PIN, search). OK / the keyboard's Done confirms; Back cancels. */
@Composable
internal fun MuiTextPrompt(
    title: String,
    initial: String,
    onDone: (String) -> Unit,
    onClose: () -> Unit,
    hint: String? = null,
    numeric: Boolean = false,
    secret: Boolean = false,
) {
    BackHandler(onBack = onClose)
    var text by remember { mutableStateOf(initial) }
    val field = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(60)
        runCatching { field.requestFocus() }
    }
    Box(Modifier.fillMaxSize().background(Mui.Scrim), contentAlignment = Alignment.Center) {
        Column(
            Modifier.width(560.dp).clip(RoundedCornerShape(22.dp)).background(Mui.Panel).padding(28.dp)
                .focusProperties { exit = { FocusRequester.Cancel } }
                .focusGroup()
        ) {
            MuiText(title, size = 22, weight = FontWeight.Bold)
            if (hint != null) MuiText(hint, size = 13, color = Mui.Dim, modifier = Modifier.padding(top = 4.dp))
            Spacer(Modifier.height(16.dp))
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Mui.Card).padding(16.dp)) {
                BasicTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    textStyle = TextStyle(color = Color.White, fontSize = 20.sp),
                    cursorBrush = SolidColor(Color.White),
                    visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = if (numeric) KeyboardType.NumberPassword else KeyboardType.Text,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { onDone(text) }),
                    modifier = Modifier.fillMaxWidth().focusRequester(field),
                )
            }
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MuiPill("OK", selected = true, onClick = { onDone(text) })
                MuiPill("Cancel", selected = false, onClick = onClose)
            }
        }
    }
}

// ------------------------------------------------------------------ channel options

private enum class ChannelSheet { MENU, RENAME, NUMBER, LOGO, EPG }

/**
 * Channel options (long press OK on a channel, or the Options button): favorite, record, rename,
 * number, logo, guide assignment, hide.
 */
@Composable
internal fun MuiChannelOptions(
    vm: LiveTvViewModel,
    channel: LiveChannel,
    isFavorite: Boolean,
    onClose: () -> Unit,
) {
    var sheet by remember { mutableStateOf(ChannelSheet.MENU) }
    when (sheet) {
        ChannelSheet.MENU -> MuiMenu(
            title = channel.name,
            subtitle = "Channel options",
            onClose = onClose,
            items = buildList {
                add(MuiItem(if (isFavorite) "Remove from favorites" else "Add to favorites") { vm.toggleFavorite(channel); onClose() })
                add(MuiItem("Record this show") { vm.toggleRecording(channel) { LiveTvNotice.show(it) }; onClose() })
                add(MuiItem("Rename channel") { sheet = ChannelSheet.RENAME })
                add(MuiItem("Change channel number") { sheet = ChannelSheet.NUMBER })
                add(MuiItem("Change logo") { sheet = ChannelSheet.LOGO })
                add(MuiItem("Assign EPG", hint = "Pick the guide for this channel") { sheet = ChannelSheet.EPG })
                add(MuiItem("Reset EPG", hint = "Back to the automatic match") { vm.resetChannelEpg(channel); vm.commitEpgChanges(); onClose() })
                add(MuiItem("Hide channel", danger = true) { vm.hideChannel(channel); onClose() })
            },
        )
        ChannelSheet.RENAME -> MuiTextPrompt(
            title = "Rename channel",
            initial = channel.name,
            hint = "Empty puts the original name back",
            onDone = { vm.renameChannel(channel, it.trim().ifBlank { null }); onClose() },
            onClose = { sheet = ChannelSheet.MENU },
        )
        ChannelSheet.NUMBER -> MuiTextPrompt(
            title = "Channel number",
            initial = channel.number.toString(),
            numeric = true,
            hint = "Empty puts the playlist's number back",
            onDone = { vm.setChannelNumber(channel, it.trim().toIntOrNull()); onClose() },
            onClose = { sheet = ChannelSheet.MENU },
        )
        ChannelSheet.LOGO -> MuiLogoPicker(vm, channel, onBack = { sheet = ChannelSheet.MENU }, onDone = onClose)
        ChannelSheet.EPG -> MuiEpgPicker(vm, channel, onBack = { sheet = ChannelSheet.MENU }, onDone = onClose)
    }
}

@Composable
private fun MuiLogoPicker(vm: LiveTvViewModel, channel: LiveChannel, onBack: () -> Unit, onDone: () -> Unit) {
    val context = LocalContext.current
    val choices by produceState<List<com.nuvio.tv.livetv.data.LogoChoice>?>(null, channel.key) {
        value = runCatching { vm.logoChoices(context, channel, "", true) }.getOrDefault(emptyList())
    }
    val list = choices
    if (list == null) {
        MuiMenu("Change logo", "Looking for logos…", emptyList(), onBack)
        return
    }
    MuiMenu(
        title = "Change logo",
        subtitle = channel.name,
        onClose = onBack,
        wide = true,
        items = buildList {
            if (vm.hasPickedLogo(channel)) add(MuiItem("Use the original logo") { vm.setChannelLogo(channel, null); onDone() })
            list.take(60).forEach { c -> add(MuiItem(c.name, hint = c.from, logo = c.url) { vm.setChannelLogo(channel, c.url); onDone() }) }
        },
    )
}

@Composable
private fun MuiEpgPicker(vm: LiveTvViewModel, channel: LiveChannel, onBack: () -> Unit, onDone: () -> Unit) {
    val sources by vm.epgSources.collectAsState()
    var source by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf(channel.name) }
    var asking by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        vm.ensureEpgLists()
        onDispose { vm.releaseEpgLists(); vm.commitEpgChanges() }
    }
    if (asking) {
        MuiTextPrompt("Search guide channels", query, onDone = { query = it; asking = false }, onClose = { asking = false })
        return
    }
    val src = sources.firstOrNull { it.sourceId == source }
    if (src == null) {
        MuiMenu(
            title = "Assign EPG",
            subtitle = if (sources.isEmpty()) "Loading guides…" else "Pick a guide",
            onClose = onBack,
            items = sources.map { s -> MuiItem(s.name, hint = "${s.label} · ${s.channels.size} channels") { source = s.sourceId } },
        )
        return
    }
    val words = query.lowercase().split(' ').filter { it.isNotBlank() }
    val matches = remember(src, query) {
        src.channels.filter { e -> val n = (e.names + e.id).joinToString(" ").lowercase(); words.all { it in n } }.take(60)
    }
    MuiMenu(
        title = src.name,
        subtitle = "Search: $query",
        onClose = { source = null },
        wide = true,
        items = buildList {
            add(MuiItem("Search…", hint = "Change the words") { asking = true })
            matches.forEach { e -> add(MuiItem(e.displayName, hint = e.id, logo = e.icon) { vm.setChannelEpg(channel, src.sourceId, e.id); onDone() }) }
        },
    )
}

// ------------------------------------------------------------------ category options

private enum class GroupSheet { MENU, RENAME }

/** Category options (long press OK on a category). */
@Composable
internal fun MuiCategoryOptions(vm: LiveTvViewModel, group: ChannelGroup, onClose: () -> Unit) {
    var sheet by remember { mutableStateOf(GroupSheet.MENU) }
    if (sheet == GroupSheet.RENAME) {
        MuiTextPrompt(
            title = "Rename category",
            initial = group.title,
            hint = "Empty puts the original name back",
            onDone = { vm.renameGroup(group.id, it.trim().ifBlank { null }); onClose() },
            onClose = { sheet = GroupSheet.MENU },
        )
        return
    }
    val fav = vm.isGroupFavorite(group.id)
    MuiMenu(
        title = group.title,
        subtitle = "Category options",
        onClose = onClose,
        items = buildList {
            if (!group.special) {
                add(MuiItem(if (fav) "Remove from favorite categories" else "Add to favorite categories") { vm.setGroupFavorite(group.id, !fav); onClose() })
                add(MuiItem("Rename category") { sheet = GroupSheet.RENAME })
                if (vm.parentalEnabled()) {
                    val locked = vm.isGroupLockSet(group.id)
                    add(MuiItem(if (locked) "Unlock category" else "Lock category") { vm.setGroupLocked(group.id, !locked); onClose() })
                }
            }
            add(MuiItem("Hide category", danger = true) { vm.hideGroup(group.id); onClose() })
        },
    )
}
