@file:OptIn(ExperimentalMaterial3Api::class)

package com.junkfood.seal.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.junkfood.seal.CommandTask
import com.junkfood.seal.CommandTemplate
import com.junkfood.seal.Commands
import com.junkfood.seal.DownloadTask
import com.junkfood.seal.Downloader
import com.junkfood.seal.History
import com.junkfood.seal.HistoryItem
import com.junkfood.seal.Status
import com.junkfood.seal.ui.svg.VideoStreamSVG
import com.junkfood.seal.util.*
import com.kyant.monet.LocalTonalPalettes
import com.kyant.monet.PaletteStyle
import com.kyant.monet.TonalPalettes
import com.kyant.monet.TonalPalettes.Companion.toTonalPalettes
import com.kyant.monet.a1
import com.kyant.monet.a2
import com.kyant.monet.a3
import io.material.hct.Hct
import kotlinx.coroutines.launch
import org.jetbrains.skia.Data
import org.jetbrains.skia.svg.SVGDOM
import java.io.File

/*
 * The portrait layout. Sizes, spacing and structure follow the Android app's own screens
 * (DownloadPage, DownloadSettingsDialog, VideoListPage, SettingsPage, TaskListPage, TemplateListPage).
 */

@Composable
fun PhoneApp(state: AppState) = CompositionLocalProvider(LocalPhone provides true) {
    when (val page = state.page) {
        Page.Home -> PhoneHome(state)
        Page.Commands -> PhoneTasks(state)
        Page.Templates -> PhoneTemplates(state)
        is Page.Log -> LogPage(page.task, state)
        Page.History -> PhoneHistory(state)
        Page.Settings -> PhoneSettings(state)
        is Page.SettingsSection -> PhoneSection(state, page.index)
        is Page.Formats -> FormatPage(page.info, page.url, { state.page = Page.Home }, state::onQueued)
        is Page.Playlist -> PlaylistPage(page.result, page.url, { state.page = Page.Home }, state::onQueued)
    }
}

@Composable
private fun BackButton(onClick: () -> Unit) = IconAction(Icons.AutoMirrored.Outlined.ArrowBack, str("back"), onClick = onClick)

/** A screen with Android's large title that shrinks while scrolling. */
@Composable
private fun LargeTitleScreen(
    title: String, onBack: () -> Unit, actions: @Composable RowScope.() -> Unit = {}, content: @Composable (PaddingValues) -> Unit,
) {
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        Modifier.fillMaxSize().nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            LargeTopAppBar({ Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) }, navigationIcon = { BackButton(onBack) }, actions = actions, scrollBehavior = scroll)
        }, content = content
    )
}

// ---- Home ----

@Composable
private fun PhoneHome(state: AppState) {
    var configure by remember { mutableStateOf(false) }
    val start = {
        if (Prefs.bool(CUSTOM_COMMAND)) {
            Commands.selected?.let { if (state.runCommand(it, state.url)) state.url = "" }
        } else if (state.validateUrl()) state.fetch()
    }
    val submit: () -> Unit = {
        if (state.url.isBlank()) state.toast(str("url_empty"))
        else if (Prefs.bool(CONFIGURE)) configure = true
        else start()
    }
    val current = Downloader.tasks.firstOrNull()

    Scaffold(
        Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                {}, Modifier.padding(horizontal = 8.dp),
                navigationIcon = { IconAction(Icons.Outlined.Settings, str("settings")) { state.page = Page.Settings } },
                actions = {
                    val running = Commands.tasks.count { it.status.isActive }
                    BadgedBox({ if (running > 0) Badge(Modifier.offset((-16).dp, 8.dp)) { Text("$running") } }) {
                        IconAction(Icons.Outlined.Terminal, str("running_tasks")) { state.page = Page.Commands }
                    }
                    IconAction(Icons.Outlined.Subscriptions, str("downloads_history")) { state.page = Page.History }
                }
            )
        },
        floatingActionButton = {
            Column(Modifier.padding(6.dp), horizontalAlignment = Alignment.End) {
                FloatingActionButton(state::paste, Modifier.padding(vertical = 12.dp)) { Icon(Icons.Outlined.ContentPaste, str("paste")) }
                FloatingActionButton({ if (state.isFetching) state.cancelFetch() else submit() }, Modifier.padding(vertical = 12.dp)) {
                    if (state.isFetching) Icon(Icons.Outlined.Cancel, str("cancel")) else Icon(Icons.Outlined.FileDownload, str("download"))
                }
            }
        }
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState())) {
            Column(Modifier.padding(start = 12.dp, top = 24.dp)) {
                Row(Modifier.padding(horizontal = 12.dp).padding(top = 12.dp, bottom = 3.dp)) {
                    Text(str("app_name"), style = MaterialTheme.typography.displaySmall)
                    AnimatedVisibility(state.isFetching) {
                        CircularProgressIndicator(Modifier.padding(start = 12.dp).size(16.dp), strokeWidth = 3.dp)
                    }
                }
                AnimatedVisibility(Downloader.tasks.any { it.status.isActive }) {
                    Text(
                        str("downloading_indicator_text"), Modifier.padding(start = 12.dp, top = 3.dp),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Column(Modifier.padding(horizontal = 24.dp).padding(top = 24.dp)) {
                current?.let { TaskVideoCard(it, state) }
                OutlinedTextField(
                    state.url, { state.url = it; state.error = null }, Modifier.padding(vertical = 16.dp).fillMaxWidth(),
                    label = { Text(str("video_url")) }, textStyle = MaterialTheme.typography.bodyLarge, maxLines = 3, isError = state.error != null,
                    trailingIcon = { if (state.url.isNotEmpty()) IconAction(Icons.Outlined.Clear, str("clear")) { state.url = "" } },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (!state.isFetching) submit() }),
                )
                state.error?.let { ErrorCard(str("fetch_info_error_msg"), it) { state.error = null } }
                if (current?.status == Status.Error) ErrorCard(str("download_error_msg"), current.error) { Downloader.remove(current) }
                // Android downloads one at a time. Anything else still in the queue is listed below the field.
                val others = Downloader.tasks.drop(1).filter { it.status != Status.Completed }
                if (others.isNotEmpty()) Text(
                    str("download_queue"), Modifier.padding(top = 8.dp),
                    style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary
                )
                others.forEach { task ->
                    Spacer(Modifier.height(12.dp))
                    TaskVideoCard(task, state)
                    if (task.status == Status.Error) {
                        Spacer(Modifier.height(12.dp))
                        ErrorCard(str("download_error_msg"), task.error) { Downloader.remove(task) }
                    }
                }
                Spacer(Modifier.height(160.dp))
            }
        }
    }
    if (configure) ConfigureSheet(onDismiss = { configure = false }) {
        configure = false
        start()
    }
}

@Composable
private fun TaskVideoCard(task: DownloadTask, state: AppState) = VideoCard(
    task.title.ifEmpty { task.url }, task.author,
    label = listOfNotNull(
        task.size.takeIf { it > 0 }?.toFileSizeText(), task.duration.takeIf { it > 0 }?.toDurationText(),
        str(task.status.key).takeIf { task.status != Status.Downloading }
    ).joinToString(" · "),
    progress = when (task.status) {
        Status.Completed -> 1f
        Status.Downloading -> task.progress
        else -> 0f
    },
    thumbnail = { Thumbnail(task.thumbnail, Modifier.fillMaxSize()) },
    action = when {
        task.status.isActive -> Triple(Icons.Outlined.Cancel, str("cancel")) { Downloader.cancel(task) }
        task.status != Status.Completed -> Triple(Icons.Outlined.RestartAlt, str("restart")) { Downloader.retry(task) }
        else -> null
    }
) {
    if (task.status == Status.Completed && !Windows.openFile(task.files.first())) state.toast(str("file_unavailable"))
}

@Composable
private fun VideoCard(
    title: String, author: String, label: String, progress: Float, thumbnail: @Composable () -> Unit,
    modifier: Modifier = Modifier, action: Triple<ImageVector, String, () -> Unit>? = null, onClick: () -> Unit = {},
) {
    ElevatedCard(onClick, modifier.fillMaxWidth(), shape = MaterialTheme.shapes.small) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f)) {
            thumbnail()
            if (label.isNotEmpty()) Surface(
                Modifier.padding(4.dp).align(Alignment.BottomEnd),
                color = Color.Black.copy(alpha = 0.68f), shape = MaterialTheme.shapes.extraSmall
            ) { Text(label, Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.labelSmall, color = Color.White) }
            action?.let { (icon, name, run) ->
                FilledTonalIconButton(
                    run, Modifier.size(56.dp).align(Alignment.Center),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.68f))
                ) { Icon(icon, name, Modifier.size(32.dp)) }
            }
        }
        Column(Modifier.fillMaxWidth().padding(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                author, Modifier.padding(top = 3.dp), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis
            )
        }
        if (progress < 0f) LinearProgressIndicator(Modifier.fillMaxWidth())
        else LinearProgressIndicator({ progress }, Modifier.fillMaxWidth(), drawStopIndicator = {})
    }
}

// ---- Bottom sheets ----

/** Android's bottom sheet. [content] receives a function that slides the sheet away before running an action. */
@Composable
private fun Sheet(onDismiss: () -> Unit, content: @Composable ColumnScope.(close: (() -> Unit) -> Unit) -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    ModalBottomSheet(onDismiss, sheetState = sheet) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
            content { then -> scope.launch { sheet.hide() }.invokeOnCompletion { onDismiss(); then() } }
        }
    }
}

@Composable
private fun ColumnScope.SheetTitle(icon: ImageVector, title: String) {
    Icon(icon, null, Modifier.align(Alignment.CenterHorizontally))
    Text(title, Modifier.align(Alignment.CenterHorizontally).padding(vertical = 16.dp), style = MaterialTheme.typography.headlineSmall)
}

@Composable
private fun SheetSubtitle(text: String) = Text(
    text, Modifier.fillMaxWidth().padding(start = 4.dp, top = 16.dp, bottom = 8.dp),
    color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge
)

@Composable
private fun SheetButtons(confirm: String, enabled: Boolean = true, onCancel: () -> Unit, onConfirm: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 24.dp), Arrangement.End) {
        OutlinedButton(onCancel, Modifier.padding(horizontal = 12.dp), contentPadding = ButtonDefaults.ButtonWithIconContentPadding) {
            IconLabel(Icons.Outlined.Cancel, str("cancel"))
        }
        Button(onConfirm, enabled = enabled, contentPadding = ButtonDefaults.ButtonWithIconContentPadding) {
            IconLabel(Icons.Outlined.DownloadDone, confirm)
        }
    }
}

@Composable
private fun IconLabel(icon: ImageVector, text: String) {
    Icon(icon, null, Modifier.size(18.dp))
    Text(text, Modifier.padding(start = 8.dp))
}

@Composable
private fun ButtonChip(icon: ImageVector, label: String, onClick: () -> Unit) = ElevatedAssistChip(
    onClick, { Text(label, maxLines = 1) }, Modifier.padding(horizontal = 4.dp),
    leadingIcon = { Icon(icon, null, Modifier.size(AssistChipDefaults.IconSize)) },
    colors = AssistChipDefaults.elevatedAssistChipColors(leadingIconContentColor = MaterialTheme.colorScheme.primary)
)

@Composable
private fun ChoiceChip(label: String, selected: Boolean, enabled: Boolean = true, onClick: () -> Unit) = FilterChip(
    selected, onClick, { Text(label) }, Modifier.padding(horizontal = 4.dp), enabled, shape = MaterialTheme.shapes.large,
    leadingIcon = if (selected) ({ Icon(Icons.Outlined.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }) else null
)

@Composable
private fun ToggleChip(label: String, key: String, enabled: Boolean = true) =
    FilterChip(Prefs.bool(key), { Prefs.set(key, !Prefs.bool(key)) }, { Text(label) }, Modifier.padding(horizontal = 4.dp), enabled)

@Composable
private fun ScrollingRow(content: @Composable RowScope.() -> Unit) =
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), content = content)

/** Seal's "Configure before download" sheet. */
@Composable
fun ConfigureSheet(onDismiss: () -> Unit, onConfirm: () -> Unit) {
    var choosing by remember { mutableStateOf<String?>(null) }
    val command = Prefs.bool(CUSTOM_COMMAND)
    val audio = Prefs.bool(EXTRACT_AUDIO)
    Sheet(onDismiss) { close ->
        SheetTitle(Icons.Outlined.DoneAll, str("settings_before_download"))
        Text(
            str("settings_before_download_text"), Modifier.align(Alignment.CenterHorizontally),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        SheetSubtitle(str("download_type"))
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            @Composable
            fun Type(label: String, selected: Boolean, shape: androidx.compose.ui.graphics.Shape, onClick: () -> Unit) = SegmentedButton(
                selected, onClick, shape, Modifier.height(36.dp),
                colors = SegmentedButtonDefaults.colors(inactiveContainerColor = Color.Transparent)
            ) { Text(label) }
            Type(str("audio"), !command && audio, RoundedCornerShape(topStartPercent = 100, bottomStartPercent = 100)) {
                Prefs.set(CUSTOM_COMMAND, false); Prefs.set(EXTRACT_AUDIO, true)
            }
            Type(str("video"), !command && !audio, RectangleShape) { Prefs.set(CUSTOM_COMMAND, false); Prefs.set(EXTRACT_AUDIO, false) }
            Type(str("commands"), command, RoundedCornerShape(topEndPercent = 100, bottomEndPercent = 100)) { Prefs.set(CUSTOM_COMMAND, true) }
        }
        SheetSubtitle(str("format_selection"))
        val custom = Prefs.bool(FORMAT_SELECTION) && !Prefs.bool(PLAYLIST)
        ScrollingRow {
            ChoiceChip(str("auto"), !custom, !command) { Prefs.set(FORMAT_SELECTION, false) }
            ChoiceChip(str("custom"), custom, !command && !Prefs.bool(PLAYLIST)) { Prefs.set(FORMAT_SELECTION, true) }
        }
        SheetSubtitle(str(if (command) "template_selection" else "format_preference"))
        if (command) TemplateChips() else ScrollingRow {
            fun label(options: List<Pair<Int, String>>, key: String) = (options.firstOrNull { it.first == Prefs.int(key) } ?: options.first()).second
            if (audio) {
                ButtonChip(Icons.Outlined.AudioFile, str("audio_format")) { choosing = AUDIO_FORMAT }
                ButtonChip(
                    Icons.Outlined.Sync, if (Prefs.bool(AUDIO_CONVERT)) label(audioConversions(), AUDIO_CONVERSION_FORMAT) else str("not_convert")
                ) { choosing = AUDIO_CONVERT }
            } else {
                ButtonChip(Icons.Outlined.VideoFile, str(if (Prefs.int(VIDEO_FORMAT) == FORMAT_COMPATIBILITY) "legacy" else "quality")) { choosing = VIDEO_FORMAT }
                ButtonChip(Icons.Outlined.HighQuality, label(videoQualities(), VIDEO_QUALITY)) { choosing = VIDEO_QUALITY }
                ButtonChip(Icons.Outlined.AudioFile, str("audio_format")) { choosing = AUDIO_FORMAT }
            }
        }
        SheetSubtitle(str("additional_settings"))
        ScrollingRow {
            if (Prefs.string(COOKIES_FILE).isNotEmpty()) ToggleChip(str("cookies"), COOKIES)
            ToggleChip(str("download_playlist"), PLAYLIST, !command)
            ToggleChip(str("download_subtitles"), SUBTITLE, !command)
            ToggleChip(str("create_thumbnail"), THUMBNAIL, !command)
        }
        SheetButtons(str("start_download"), !command || Commands.selected != null, onCancel = { close {} }, onConfirm = { close(onConfirm) })
    }
    when (choosing) {
        AUDIO_FORMAT -> ChoiceDialog(str("audio_format_preference"), audioFormats(), Prefs.int(AUDIO_FORMAT), { choosing = null }) { Prefs.set(AUDIO_FORMAT, it) }
        VIDEO_FORMAT -> ChoiceDialog(str("video_format_preference"), videoFormats(), Prefs.int(VIDEO_FORMAT), { choosing = null }) { Prefs.set(VIDEO_FORMAT, it) }
        VIDEO_QUALITY -> ChoiceDialog(str("video_quality"), videoQualities(), Prefs.int(VIDEO_QUALITY), { choosing = null }) { Prefs.set(VIDEO_QUALITY, it) }
        AUDIO_CONVERT -> ChoiceDialog(
            str("convert_audio"), listOf(-1 to str("not_convert")) + audioConversions(),
            if (Prefs.bool(AUDIO_CONVERT)) Prefs.int(AUDIO_CONVERSION_FORMAT) else -1, { choosing = null }
        ) {
            Prefs.set(AUDIO_CONVERT, it >= 0)
            if (it >= 0) Prefs.set(AUDIO_CONVERSION_FORMAT, it)
        }
    }
}

@Composable
private fun TemplateChips() {
    var choosing by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<CommandTemplate?>(null) }
    val templates = Commands.templates.items
    val selected = Commands.selected
    ScrollingRow {
        if (selected != null) ButtonChip(Icons.Outlined.Code, selected.name) { choosing = true }
        ButtonChip(Icons.Outlined.NewLabel, str("new_template")) { editing = CommandTemplate(name = "", template = "") }
        if (selected != null) ButtonChip(Icons.Outlined.Edit, str("edit_template", selected.name)) { editing = selected }
    }
    if (choosing) ChoiceDialog(
        str("template_selection"), templates.mapIndexed { i, t -> i to t.name }, templates.indexOf(selected), { choosing = false }
    ) { Prefs.set(TEMPLATE_ID, templates[it].id) }
    editing?.let { template ->
        TemplateDialog(template, { editing = null }) {
            Commands.templates.save(it)
            Prefs.set(TEMPLATE_ID, it.id)
            editing = null
        }
    }
}

// ---- Commands ----

@Composable
private fun PhoneTasks(state: AppState) {
    var creating by remember { mutableStateOf(false) }
    Scaffold(
        Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                { Text(str("running_tasks"), style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp)) },
                navigationIcon = { BackButton { state.page = Page.Home } }
            )
        },
        floatingActionButton = {
            FloatingActionButton({
                if (state.commandUrls.isBlank()) state.commandUrls = matchUrl(Windows.clipboardText())
                creating = true
            }, Modifier.padding(vertical = 18.dp, horizontal = 6.dp)) { Icon(Icons.Outlined.Add, str("new_task")) }
        }
    ) { padding ->
        LazyColumn(Modifier.padding(padding), contentPadding = PaddingValues(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(Commands.tasks, key = { it.id }) { PhoneTaskCard(it, state) }
        }
    }
    if (creating) Sheet({ creating = false }) { close ->
        SheetTitle(Icons.Outlined.Add, str("new_task"))
        OutlinedTextField(
            state.commandUrls, { state.commandUrls = it }, Modifier.fillMaxWidth(), maxLines = 5, label = { Text(str("video_url")) }
        )
        SheetSubtitle(str("template_selection"))
        TemplateChips()
        SheetButtons(str("start"), Commands.selected != null, onCancel = { close {} }) {
            Commands.selected?.let { if (state.runCommand(it, state.commandUrls)) close { state.commandUrls = "" } }
        }
    }
}

@Composable
private fun PhoneTaskCard(task: CommandTask, state: AppState) {
    val scheme = MaterialTheme.colorScheme
    Surface(color = scheme.surfaceContainerLow, shape = CardDefaults.shape) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val size = Modifier.padding(8.dp).size(24.dp)
                when (task.status) {
                    Status.Completed -> Icon(Icons.Filled.CheckCircle, str(task.status.key), size, scheme.primary)
                    Status.Canceled -> Icon(Icons.Outlined.Cancel, str(task.status.key), size, scheme.onSurfaceVariant)
                    Status.Error -> Icon(Icons.Outlined.Error, str(task.status.key), size, scheme.error)
                    else -> if (task.progress < 0) CircularProgressIndicator(size, strokeWidth = 5.dp)
                    else CircularProgressIndicator({ task.progress }, size, strokeWidth = 5.dp)
                }
                Column(Modifier.padding(horizontal = 8.dp).weight(1f)) {
                    Text(task.template.name, style = MaterialTheme.typography.titleSmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(task.urls.joinToString(" "), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                FilledIconButton(
                    { state.page = Page.Log(task) },
                    colors = IconButtonDefaults.filledIconButtonColors(scheme.surfaceContainerLowest, scheme.onSurfaceVariant)
                ) { Icon(Icons.Outlined.UnfoldMore, str("show_logs")) }
            }
            val failed = task.status == Status.Error
            Text(
                task.log.lastOrNull().orEmpty(), Modifier.padding(8.dp).padding(top = 4.dp), minLines = 3, maxLines = 3, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = if (failed) scheme.error else scheme.onSurfaceVariant
            )
            ScrollingRow {
                FlatChip(Icons.Outlined.ContentCopy, str("copy_log")) {
                    Windows.copy(task.log.toList().joinToString("\n"))
                    state.toast(str("info_copied"))
                }
                if (task.status.isActive) FlatChip(Icons.Outlined.Cancel, str("cancel")) { Commands.cancel(task) }
                else {
                    FlatChip(Icons.Outlined.RestartAlt, str("restart")) { Commands.restart(task) }
                    FlatChip(Icons.Outlined.Delete, str("clear")) { Commands.remove(task) }
                }
            }
        }
    }
}

@Composable
private fun FlatChip(icon: ImageVector, label: String, onClick: () -> Unit) = AssistChip(
    onClick, { Text(label) }, Modifier.padding(horizontal = 4.dp), border = null,
    leadingIcon = { Icon(icon, null, Modifier.size(AssistChipDefaults.IconSize)) },
    colors = AssistChipDefaults.assistChipColors(
        MaterialTheme.colorScheme.surfaceContainerLowest, MaterialTheme.colorScheme.onSurface, MaterialTheme.colorScheme.primary
    )
)

@Composable
private fun PhoneTemplates(state: AppState) {
    var editing by remember { mutableStateOf<CommandTemplate?>(null) }
    val selected = Commands.selected
    LargeTitleScreen(str("custom_command"), { state.page = Page.Settings }) { padding ->
        LazyColumn(Modifier.padding(padding)) {
            items(Commands.templates.items, key = { it.id }) { template ->
                Row(Modifier.fillMaxWidth().clickable { editing = template }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                        Text(template.name, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                        Text(
                            template.template, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2,
                            overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    VerticalDivider(Modifier.height(32.dp).padding(horizontal = 12.dp))
                    RadioButton(template == selected, { Prefs.set(TEMPLATE_ID, template.id) })
                }
            }
            item {
                Row(
                    Modifier.fillMaxWidth().clickable { editing = CommandTemplate(name = "", template = "") }.padding(12.dp, 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.Add, null, Modifier.padding(start = 8.dp, end = 16.dp), MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(str("new_template"), style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
    editing?.let { template ->
        val saved = Commands.templates.items.any { it.id == template.id }
        TemplateDialog(
            template, { editing = null },
            onDelete = if (saved) ({ Commands.templates.remove(template); editing = null }) else null
        ) {
            Commands.templates.save(it)
            editing = null
        }
    }
}

// ---- Downloads ----

@Composable
private fun PhoneHistory(state: AppState) {
    var searching by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var type by remember { mutableStateOf<Boolean?>(null) } // true = audio, false = video
    var details by remember { mutableStateOf<HistoryItem?>(null) }
    var removing by remember { mutableStateOf<HistoryItem?>(null) }
    LargeTitleScreen(str("downloads_history"), { state.page = Page.Home }, actions = {
        if (History.items.isNotEmpty()) IconAction(Icons.Outlined.Search, str("search")) { searching = !searching; query = "" }
    }) { padding ->
        if (History.items.isEmpty()) Column(
            Modifier.padding(padding).fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally
        ) {
            ThemedSvg(VideoStreamSVG, Modifier.padding(horizontal = 72.dp, vertical = 20.dp).fillMaxWidth())
            Text(str("no_downloaded_media"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else LazyColumn(Modifier.padding(padding).fillMaxSize()) {
            item {
                AnimatedVisibility(searching) {
                    OutlinedTextField(
                        query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), singleLine = true,
                        shape = CircleShape, placeholder = { Text(str("search_in_downloads")) }, leadingIcon = { Icon(Icons.Outlined.Search, null) }
                    )
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp)) {
                    ChoiceChip(str("audio"), type == true) { type = if (type == true) null else true }
                    ChoiceChip(str("video"), type == false) { type = if (type == false) null else false }
                }
            }
            items(filterHistory(query, type), key = { it.id }) { item -> MediaRow(item, state) { details = item } }
        }
    }
    details?.let { item -> DetailSheet(item, state, { details = null }) { removing = item } }
    removing?.let { RemoveHistoryDialog(it, state) { removing = null } }
}

@Composable
private fun MediaRow(item: HistoryItem, state: AppState, onMore: () -> Unit) {
    val size = remember(item) { File(item.path).length() }
    val image = if (item.audio) 0.25f else 0.45f
    Box(Modifier.fillMaxWidth().clickable { if (!Windows.openFile(item.path)) state.toast(str("file_unavailable")) }) {
        Row(Modifier.fillMaxWidth().padding(12.dp)) {
            Thumbnail(item.thumbnail, Modifier.weight(image).aspectRatio(if (item.audio) 1f else 16f / 9f))
            Column(Modifier.weight(1f - image).padding(horizontal = 12.dp)) {
                Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    item.author, Modifier.padding(top = 3.dp), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Text(
                    if (size > 0) size.toDouble().toFileSizeText() else str("unavailable"), Modifier.padding(top = 3.dp), maxLines = 1,
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.run { if (size > 0) onSurfaceVariant else error }
                )
            }
        }
        IconButton(onMore, Modifier.align(Alignment.BottomEnd)) { Icon(Icons.Outlined.MoreVert, str("show_more_actions"), Modifier.size(18.dp)) }
    }
}

@Composable
private fun DetailSheet(item: HistoryItem, state: AppState, onDismiss: () -> Unit, onRemove: () -> Unit) = Sheet(onDismiss) { close ->
    SelectionContainer {
        Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
            Text(item.title, Modifier.padding(vertical = 6.dp), style = MaterialTheme.typography.titleLarge)
            Text(item.author, Modifier.padding(vertical = 6.dp), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    TextButton({ Windows.copy(item.url); state.toast(str("link_copied")) }, Modifier.padding(vertical = 6.dp)) {
        Icon(Icons.Outlined.Link, str("copy_link"))
        Text(item.url, Modifier.padding(horizontal = 8.dp, vertical = 6.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    Row(Modifier.fillMaxWidth().padding(top = 24.dp), Arrangement.End) {
        OutlinedButton({ close(onRemove) }, Modifier.padding(horizontal = 12.dp)) { IconLabel(Icons.Outlined.Delete, str("remove")) }
        // Windows has no share sheet for this app, so Android's Share button opens the folder instead.
        if (File(item.path).exists()) FilledTonalButton({ close { Windows.showInFolder(item.path) } }) { IconLabel(Icons.Outlined.FolderOpen, "Show in folder") }
        else FilledTonalButton({ close { state.url = item.url; state.page = Page.Home } }) { IconLabel(Icons.Outlined.FileDownload, str("redownload")) }
    }
}

// ---- Settings ----

@Composable
private fun PhoneSettings(state: AppState) {
    val scroll = TopAppBarDefaults.pinnedScrollBehavior()
    Scaffold(
        Modifier.fillMaxSize().nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            TopAppBar(
                { Text(str("settings"), color = MaterialTheme.colorScheme.onSurface.copy(alpha = scroll.state.overlappedFraction)) },
                navigationIcon = { BackButton { state.page = Page.Home } }, scrollBehavior = scroll
            )
        }
    ) { padding ->
        Column(Modifier.padding(padding).verticalScroll(rememberScrollState())) {
            Text(
                str("settings"), Modifier.padding(top = 32.dp).padding(horizontal = 20.dp, vertical = 16.dp),
                style = MaterialTheme.typography.displaySmall
            )
            settingsSections(state).forEachIndexed { i, section ->
                if (i == LOOK_AND_FEEL) SettingsEntry(str("custom_command"), str("custom_command_desc"), Icons.Rounded.Terminal) { state.page = Page.Templates }
                SettingsEntry(section.title, section.description, section.icon) { state.page = Page.SettingsSection(i) }
            }
        }
    }
}

@Composable
private fun SettingsEntry(title: String, description: String, icon: ImageVector, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 20.dp),
    verticalAlignment = Alignment.CenterVertically
) {
    Icon(icon, null, Modifier.padding(start = 8.dp, end = 16.dp).size(24.dp), MaterialTheme.colorScheme.secondary)
    Column(Modifier.weight(1f)) {
        Text(title, maxLines = 1, style = MaterialTheme.typography.titleLarge)
        Text(
            description, maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun PhoneSection(state: AppState, index: Int) {
    val section = settingsSections(state)[index]
    LargeTitleScreen(section.title, { state.page = Page.Settings }) { padding ->
        Column(Modifier.padding(padding).fillMaxWidth().verticalScroll(rememberScrollState())) { section.content() }
    }
}

private val phoneSeeds = ((4..10) + (1..3)).map { Hct.from(it * 35.0, 40.0, 40.0).toInt() }

/** The preview card and swipeable colour palettes from Android's "Look & feel" page. */
@Composable
fun PhonePalettes() {
    val sample = remember {
        org.jetbrains.skia.Image.makeFromEncoded(AppState::class.java.getResource("/sample.webp")!!.readBytes()).toComposeImageBitmap()
    }
    VideoCard(
        str("video_title_sample_text"), str("video_creator_sample_text"), "69.00 MB · 05:59", 0.9f,
        { Image(sample, null, Modifier.fillMaxSize().clip(MaterialTheme.shapes.small), contentScale = ContentScale.Crop) }, Modifier.padding(18.dp)
    )
    val monochrome = paletteStyles.indexOf(PaletteStyle.Monochrome)
    val seed = Prefs.int(THEME_COLOR)
    val style = Prefs.int(PALETTE_STYLE)
    val dynamic = Prefs.bool(DYNAMIC_COLOR)
    val pager = rememberPagerState(if (style == monochrome) phoneSeeds.size else phoneSeeds.indexOf(seed).coerceAtLeast(0)) { phoneSeeds.size + 1 }
    val scope = rememberCoroutineScope()
    HorizontalPager(pager, Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 12.dp)) { page ->
        Row(Modifier.fillMaxWidth(), Arrangement.Center) {
            val color = phoneSeeds.getOrNull(page) ?: Color.Black.toArgb()
            val styles = if (page < phoneSeeds.size) paletteStyles.indices.filter { it != monochrome } else listOf(monochrome)
            styles.forEach { i ->
                PaletteButton(remember(color, i) { Color(color).toTonalPalettes(paletteStyles[i]) }, !dynamic && seed == color && style == i) {
                    Prefs.set(DYNAMIC_COLOR, false); Prefs.set(THEME_COLOR, color); Prefs.set(PALETTE_STYLE, i)
                }
            }
        }
    }
    // A mouse cannot swipe, so the page dots can also be clicked.
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), Arrangement.Center) {
        repeat(pager.pageCount) { i ->
            Box(Modifier.clip(CircleShape).clickable { scope.launch { pager.animateScrollToPage(i) } }.padding(6.dp)) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(MaterialTheme.colorScheme.run { if (i == pager.currentPage) primary else outlineVariant }))
            }
        }
    }
}

@Composable
private fun RowScope.PaletteButton(palettes: TonalPalettes, selected: Boolean, onClick: () -> Unit) = Surface(
    onClick, Modifier.padding(4.dp).sizeIn(64.dp, 64.dp, 80.dp, 80.dp).weight(1f, false).aspectRatio(1f),
    shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer
) {
    val tick = MaterialTheme.colorScheme.primaryContainer
    val onTick = MaterialTheme.colorScheme.onPrimaryContainer
    CompositionLocalProvider(LocalTonalPalettes provides palettes) {
        Box(Modifier.fillMaxSize(), Alignment.Center) {
            Box(Modifier.size(48.dp).clip(CircleShape).background(80.a1)) {
                Box(Modifier.align(Alignment.BottomStart).size(24.dp).background(90.a2))
                Box(Modifier.align(Alignment.BottomEnd).size(24.dp).background(60.a3))
                if (selected) Box(Modifier.align(Alignment.Center).size(28.dp).clip(CircleShape).background(tick), Alignment.Center) {
                    Icon(Icons.Outlined.Check, null, Modifier.size(16.dp), onTick)
                }
            }
        }
    }
}

/** Draws one of Seal's illustrations, whose fills name palette tones such as "p40" instead of fixed colours. */
@Composable
private fun ThemedSvg(source: String, modifier: Modifier) {
    val palettes = LocalTonalPalettes.current
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val viewBox = remember(source) {
        Regex("viewBox=\"([^\"]+)\"").find(source)!!.groupValues[1].trim().split(Regex("[\\s,]+")).map { it.toFloat() }
    }
    val svg = remember(source, palettes, dark) {
        val colored = source.replace(Regex("fill=\"(p|s|t|nv|n)(\\d+)\"")) {
            val tone = it.groupValues[2].toDouble().let { t -> if (dark) DARK_TONES[t] ?: t else t }
            val color = when (it.groupValues[1]) {
                "p" -> palettes accent1 tone
                "s" -> palettes accent2 tone
                "t" -> palettes accent3 tone
                "n" -> palettes neutral1 tone
                else -> palettes neutral2 tone
            }
            "fill=\"#%06X\"".format(color.toArgb() and 0xFFFFFF)
        }
        // The canvas is scaled below, so the drawing itself must use the viewBox's own size.
        val root = Regex("<svg[^>]*>").replace(colored) { tag ->
            tag.value.replace(Regex("\\s(width|height)=\"[^\"]*\""), "")
                .replace("<svg", "<svg width=\"${viewBox[2]}\" height=\"${viewBox[3]}\"")
        }
        SVGDOM(Data.makeFromBytes(root.toByteArray()))
    }
    Canvas(modifier.aspectRatio(viewBox[2] / viewBox[3])) {
        drawIntoCanvas {
            it.save()
            it.scale(size.width / viewBox[2], size.height / viewBox[3])
            svg.render(it.nativeCanvas)
            it.restore()
        }
    }
}

private val DARK_TONES = mapOf(
    10.0 to 99.0, 20.0 to 95.0, 25.0 to 90.0, 30.0 to 90.0, 40.0 to 80.0, 50.0 to 60.0, 60.0 to 50.0,
    70.0 to 40.0, 80.0 to 40.0, 90.0 to 30.0, 95.0 to 20.0, 98.0 to 10.0, 99.0 to 10.0, 100.0 to 20.0,
)
