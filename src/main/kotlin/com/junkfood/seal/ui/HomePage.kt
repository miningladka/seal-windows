package com.junkfood.seal.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.junkfood.seal.DownloadTask
import com.junkfood.seal.Downloader
import com.junkfood.seal.Status
import com.junkfood.seal.util.*

@Composable
fun HomePage(state: AppState) {
    var configure by remember { mutableStateOf(false) }
    val submit = {
        if (state.validateUrl()) {
            if (Prefs.bool(CONFIGURE)) configure = true else state.fetch()
        }
    }

    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                Modifier.padding(top = 32.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(str("app_name"), style = MaterialTheme.typography.displaySmall)
                AnimatedVisibility(state.isFetching) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 3.dp)
                        Text(str("fetching_info"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        item {
            OutlinedTextField(
                state.url, { state.url = it; state.error = null }, Modifier.fillMaxWidth(),
                label = { Text(str("video_url")) }, singleLine = true, isError = state.error != null,
                trailingIcon = { if (state.url.isNotEmpty()) IconAction(Icons.Outlined.Clear, str("clear")) { state.url = "" } },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (!state.isFetching) submit() }),
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FilledTonalButton(onClick = state::paste) { ButtonContent(Icons.Outlined.ContentPaste, str("paste")) }
                if (state.isFetching) FilledTonalButton(onClick = state::cancelFetch) {
                    ButtonContent(Icons.Outlined.Cancel, str("cancel"))
                } else Button(onClick = submit) { ButtonContent(Icons.Outlined.FileDownload, str("download")) }
            }
        }
        state.error?.let { error ->
            item { ErrorCard(str("fetch_info_error_msg"), error) { state.error = null } }
        }
        if (Downloader.tasks.isNotEmpty()) item {
            Text(
                str("download_queue"), Modifier.padding(top = 16.dp),
                style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary
            )
        }
        items(Downloader.tasks, key = { it.id }) { TaskCard(it, state) }
        item { Box(Modifier.padding(12.dp)) }
    }

    if (configure) ConfigureDialog(onDismiss = { configure = false }) {
        configure = false
        state.fetch()
    }
}

@Composable
private fun ButtonContent(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Icon(icon, null, Modifier.size(18.dp))
    Text(text, Modifier.padding(start = 8.dp))
}

@Composable
private fun TaskCard(task: DownloadTask, state: AppState) {
    Card(colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerLow)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box {
                Thumbnail(task.thumbnail, Modifier.width(160.dp).aspectRatio(16f / 9f))
                if (task.duration > 0) Surface(
                    Modifier.align(Alignment.BottomEnd).padding(4.dp),
                    color = Color.Black.copy(alpha = 0.68f), shape = MaterialTheme.shapes.extraSmall
                ) {
                    Text(
                        task.duration.toDurationText(), Modifier.padding(horizontal = 4.dp),
                        style = MaterialTheme.typography.labelSmall, color = Color.White
                    )
                }
            }
            Column(Modifier.weight(1f).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    task.title.ifEmpty { task.url }, style = MaterialTheme.typography.titleMedium,
                    maxLines = 2, overflow = TextOverflow.Ellipsis
                )
                if (task.author.isNotEmpty()) Text(
                    task.author, style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1
                )
                val failed = task.status == Status.Error
                Text(
                    listOf(str(task.status.key), if (failed) task.error else task.detail)
                        .filter { it.isNotEmpty() }.joinToString("  ·  "),
                    style = MaterialTheme.typography.bodySmall, maxLines = if (failed) 4 else 1,
                    overflow = TextOverflow.Ellipsis,
                    color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (task.status == Status.Downloading) {
                    if (task.progress < 0) LinearProgressIndicator(Modifier.fillMaxWidth())
                    else LinearProgressIndicator({ task.progress }, Modifier.fillMaxWidth())
                }
            }
            when {
                task.status.isActive -> IconAction(Icons.Outlined.Cancel, str("cancel")) { Downloader.cancel(task) }
                task.status == Status.Completed -> {
                    IconAction(Icons.Outlined.PlayArrow, str("open_file")) {
                        if (!Windows.openFile(task.files.first())) state.toast(str("file_unavailable"))
                    }
                    IconAction(Icons.Outlined.FolderOpen, "Show in folder") {
                        if (!Windows.showInFolder(task.files.first())) state.toast(str("file_unavailable"))
                    }
                }
                else -> IconAction(Icons.Outlined.RestartAlt, str("restart")) { Downloader.retry(task) }
            }
            if (!task.status.isActive) IconAction(Icons.Outlined.Delete, str("clear")) { Downloader.remove(task) }
        }
    }
}

@Composable
private fun ConfigureDialog(onDismiss: () -> Unit, onConfirm: () -> Unit) {
    @Composable
    fun Chip(label: String, selected: Boolean, onClick: () -> Unit) = FilterChip(selected, onClick, { Text(label) })

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(str("settings_before_download")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(str("download_type"), style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip(str("audio"), Prefs.bool(EXTRACT_AUDIO)) { Prefs.set(EXTRACT_AUDIO, true) }
                    Chip(str("video"), !Prefs.bool(EXTRACT_AUDIO)) { Prefs.set(EXTRACT_AUDIO, false) }
                    Chip(str("download_playlist"), Prefs.bool(PLAYLIST)) { Prefs.set(PLAYLIST, !Prefs.bool(PLAYLIST)) }
                }
                Text(str("format_selection"), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip(str("auto"), !Prefs.bool(FORMAT_SELECTION)) { Prefs.set(FORMAT_SELECTION, false) }
                    Chip(str("custom"), Prefs.bool(FORMAT_SELECTION)) { Prefs.set(FORMAT_SELECTION, true) }
                }
                Text(str("additional_settings"), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip(str("download_subtitles"), Prefs.bool(SUBTITLE)) { Prefs.set(SUBTITLE, !Prefs.bool(SUBTITLE)) }
                    Chip(str("create_thumbnail"), Prefs.bool(THUMBNAIL)) { Prefs.set(THUMBNAIL, !Prefs.bool(THUMBNAIL)) }
                }
            }
        },
        confirmButton = { Button(onClick = onConfirm) { Text(str("start_download")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(str("dismiss")) } }
    )
}
