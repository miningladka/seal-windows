package com.junkfood.seal.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.junkfood.seal.History
import com.junkfood.seal.HistoryItem
import com.junkfood.seal.util.str
import java.awt.Desktop
import java.io.File

@Composable
fun HistoryPage(state: AppState) {
    var query by remember { mutableStateOf("") }
    var type by remember { mutableStateOf<Boolean?>(null) } // true = audio, false = video
    var removing by remember { mutableStateOf<HistoryItem?>(null) }
    val shown = filterHistory(query, type)
    Column {
        PageHeader(str("downloads_history"))
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                query, { query = it }, Modifier.weight(1f), singleLine = true,
                placeholder = { Text(str("search_in_downloads")) }, leadingIcon = { Icon(Icons.Outlined.Search, null) }
            )
            FilterChip(type == true, { type = if (type == true) null else true }, { Text(str("audio")) })
            FilterChip(type == false, { type = if (type == false) null else false }, { Text(str("video")) })
        }
        if (shown.isEmpty()) Box(Modifier.fillMaxSize(), Alignment.Center) {
            Text(str("no_downloaded_media"), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        LazyColumn(contentPadding = PaddingValues(vertical = 12.dp)) {
            items(shown, key = { it.id }) { item ->
                Row(
                    Modifier.fillMaxWidth()
                        .clickable { if (!Windows.openFile(item.path)) state.toast(str("file_unavailable")) }
                        .padding(horizontal = 24.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Thumbnail(item.thumbnail, Modifier.width(144.dp).aspectRatio(16f / 9f))
                    Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
                        Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(item.author, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            listOf(str(if (item.audio) "audio" else "video"), File(item.path).extension.uppercase(), item.extractor)
                                .filter { it.isNotEmpty() }.joinToString("  ·  "),
                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconAction(Icons.Outlined.FolderOpen, "Show in folder") {
                        if (!Windows.showInFolder(item.path)) state.toast(str("file_unavailable"))
                    }
                    IconAction(Icons.Outlined.Link, str("copy_link")) { Windows.copy(item.url); state.toast(str("link_copied")) }
                    IconAction(Icons.Outlined.Delete, str("remove")) { removing = item }
                }
            }
        }
    }
    removing?.let { RemoveHistoryDialog(it, state) { removing = null } }
}

/** [audio] limits the list to audio (true) or video (false). */
fun filterHistory(query: String, audio: Boolean?): List<HistoryItem> = History.items.filter {
    (audio == null || it.audio == audio) &&
        (query.isBlank() || it.title.contains(query, true) || it.author.contains(query, true))
}

@Composable
fun RemoveHistoryDialog(item: HistoryItem, state: AppState, onDismiss: () -> Unit) {
    var deleteFile by remember(item) { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(str("delete_info")) },
        text = {
            Column {
                Text(str("delete_info_msg", item.title))
                Row(
                    Modifier.padding(top = 12.dp).toggleable(deleteFile) { deleteFile = it }.padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(deleteFile, null)
                    Text("${str("delete_file")} (Recycle Bin)", Modifier.padding(start = 8.dp))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val file = File(item.path)
                val gone = !deleteFile || !file.exists() ||
                    runCatching { Desktop.getDesktop().moveToTrash(file) }.getOrDefault(false)
                if (gone) History.remove(item) else state.toast("Could not move the file to the Recycle Bin")
                onDismiss()
            }) { Text(str("confirm")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(str("dismiss")) } }
    )
}
