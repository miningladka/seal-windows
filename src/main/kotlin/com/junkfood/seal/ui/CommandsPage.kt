package com.junkfood.seal.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.junkfood.seal.CommandTask
import com.junkfood.seal.CommandTemplate
import com.junkfood.seal.Commands
import com.junkfood.seal.Status
import com.junkfood.seal.util.Prefs
import com.junkfood.seal.util.TEMPLATE_ID
import com.junkfood.seal.util.str

@Composable
fun CommandsPage(state: AppState) {
    var editing by remember { mutableStateOf<CommandTemplate?>(null) }
    var removing by remember { mutableStateOf<CommandTemplate?>(null) }
    val selected = Commands.selected

    Column {
        PageHeader(str("custom_command")) {
            FilledTonalButton(onClick = { editing = CommandTemplate(name = "", template = "") }) {
                Icon(Icons.Outlined.Add, null, Modifier.size(18.dp))
                Text(str("new_template"), Modifier.padding(start = 8.dp))
            }
        }
        LazyColumn(
            Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        state.commandUrls, { state.commandUrls = it }, Modifier.weight(1f), maxLines = 5,
                        label = { Text(str("video_url")) }
                    )
                    Button(enabled = selected != null, onClick = { if (selected != null && state.runCommand(selected, state.commandUrls)) state.commandUrls = "" }) {
                        Icon(Icons.Outlined.PlayArrow, null, Modifier.size(18.dp))
                        Text(str("start"), Modifier.padding(start = 8.dp))
                    }
                }
            }
            item { ListTitle(str("template_selection")) }
            items(Commands.templates.items, key = { it.id }) { template ->
                TemplateCard(
                    template, template.id == selected?.id,
                    onSelect = { Prefs.set(TEMPLATE_ID, template.id) },
                    onEdit = { editing = template }, onRemove = { removing = template }
                )
            }
            item { ListTitle(str("running_tasks")) }
            if (Commands.tasks.isEmpty()) item {
                Text(str("no_custom_command_tasks"), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(Commands.tasks, key = { it.id }) { CommandCard(it) { state.page = Page.Log(it) } }
        }
    }

    editing?.let { template ->
        TemplateDialog(template, onDismiss = { editing = null }) {
            Commands.templates.save(it)
            Prefs.set(TEMPLATE_ID, it.id)
            editing = null
        }
    }
    removing?.let { template ->
        RemoveTemplateDialog(template, { removing = null }) { Commands.templates.remove(template); removing = null }
    }
}

@Composable
private fun RemoveTemplateDialog(template: CommandTemplate, onDismiss: () -> Unit, onConfirm: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(str("remove_template")) },
    text = { Text(str("remove_template_desc", template.name)) },
    confirmButton = { TextButton(onClick = onConfirm) { Text(str("confirm")) } },
    dismissButton = { TextButton(onClick = onDismiss) { Text(str("dismiss")) } }
)

@Composable
private fun ListTitle(text: String) =
    Text(text, Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)

@Composable
private fun TemplateCard(
    template: CommandTemplate, selected: Boolean, onSelect: () -> Unit, onEdit: () -> Unit, onRemove: () -> Unit,
) {
    OutlinedCard(
        onSelect, Modifier.fillMaxWidth(),
        colors = CardDefaults.outlinedCardColors(if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent),
        border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected, onClick = null)
            Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
                Text(template.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    template.template, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis
                )
            }
            IconAction(Icons.Outlined.Edit, str("edit"), onClick = onEdit)
            IconAction(Icons.Outlined.Delete, str("remove"), onClick = onRemove)
        }
    }
}

@Composable
private fun CommandCard(task: CommandTask, onOpen: () -> Unit) {
    Card(colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerLow)) {
        Row(Modifier.clickable(onClick = onOpen).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(start = 4.dp, end = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(task.template.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    task.urls.joinToString("  "), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Text(
                    "${str(task.status.key)}  ·  ${task.log.lastOrNull().orEmpty()}", maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = if (task.status == Status.Error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                )
                CommandProgress(task)
            }
            IconAction(Icons.Outlined.Terminal, str("show_logs"), onClick = onOpen)
            CommandActions(task)
            if (!task.status.isActive) IconAction(Icons.Outlined.Delete, str("clear")) { Commands.remove(task) }
        }
    }
}

@Composable
private fun CommandProgress(task: CommandTask) {
    if (!task.status.isActive) return
    if (task.progress < 0) LinearProgressIndicator(Modifier.fillMaxWidth())
    else LinearProgressIndicator({ task.progress }, Modifier.fillMaxWidth())
}

@Composable
private fun CommandActions(task: CommandTask) {
    if (task.status.isActive) IconAction(Icons.Outlined.Cancel, str("cancel")) { Commands.cancel(task) }
    else IconAction(Icons.Outlined.RestartAlt, str("restart")) { Commands.restart(task) }
}

@Composable
fun LogPage(task: CommandTask, state: AppState) {
    val list = rememberLazyListState()
    // Follow new output only while the end is in view, so scrolling back to read is not interrupted.
    LaunchedEffect(task) {
        var seen = 0
        snapshotFlow { task.log.size }.collect { size ->
            val lastVisible = list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            if (size > 0 && lastVisible >= seen - 2) list.scrollToItem(size - 1)
            seen = size
        }
    }
    Column {
        PageHeader(str("logs"), navigation = {
            IconAction(Icons.Outlined.Close, str("close")) { state.page = Page.Commands }
        }) {
            IconAction(Icons.Outlined.ContentCopy, str("copy_log")) {
                Windows.copy(task.log.toList().joinToString("\n"))
                state.toast(str("info_copied"))
            }
            CommandActions(task)
        }
        Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("${task.template.name}  ·  ${str(task.status.key)}", style = MaterialTheme.typography.titleMedium)
            Text(
                task.template.template, maxLines = 3, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            CommandProgress(task)
        }
        SelectionContainer(Modifier.weight(1f).padding(top = 12.dp)) {
            LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 24.dp)) {
                items(task.log.size) { i ->
                    // The log can be trimmed between composition and layout.
                    val line = task.log.getOrNull(i).orEmpty()
                    Text(
                        line, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = when {
                            line.startsWith("ERROR") -> MaterialTheme.colorScheme.error
                            line.startsWith("WARNING") -> MaterialTheme.colorScheme.tertiary
                            else -> MaterialTheme.colorScheme.onSurface
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun TemplateDialog(initial: CommandTemplate, onDismiss: () -> Unit, onDelete: (() -> Unit)? = null, onSave: (CommandTemplate) -> Unit) {
    var name by remember { mutableStateOf(initial.name) }
    var text by remember { mutableStateOf(initial.template) }
    var confirming by remember { mutableStateOf(false) }
    AlertDialog(
        // Clicking outside must not throw away a half-written template.
        onDismissRequest = {},
        title = { Text(if (initial.name.isEmpty()) str("new_template") else str("edit_template", initial.name)) },
        text = {
            Column(Modifier.widthIn(min = 480.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(str("edit_template_desc"))
                OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text(str("template_label")) }, singleLine = true)
                OutlinedTextField(
                    text, { text = it }, Modifier.fillMaxWidth(), label = { Text(str("custom_command_template")) },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace), minLines = 4, maxLines = 10
                )
                TextButton(onClick = { Windows.openUrl("https://github.com/yt-dlp/yt-dlp#usage-and-options") }) { Text(str("yt_dlp_docs")) }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = { onSave(initial.copy(name = name.trim(), template = text.trim())) }) {
                Text(str("save"))
            }
        },
        dismissButton = {
            if (onDelete != null) TextButton(onClick = { confirming = true }) { Text(str("remove"), color = MaterialTheme.colorScheme.error) }
            TextButton(onClick = onDismiss) { Text(str("dismiss")) }
        }
    )
    if (confirming && onDelete != null) RemoveTemplateDialog(initial, { confirming = false }, onDelete)
}
