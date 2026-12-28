package com.junkfood.seal.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.junkfood.seal.DownloadTask
import com.junkfood.seal.Downloader
import com.junkfood.seal.util.DownloadUtil.DownloadPreferences
import com.junkfood.seal.util.Format
import com.junkfood.seal.util.PlaylistResult
import com.junkfood.seal.util.VideoInfo
import com.junkfood.seal.util.str
import com.junkfood.seal.util.toDurationText
import com.junkfood.seal.util.toFileSizeText
import com.junkfood.seal.util.toHttpsUrl
import kotlin.math.roundToInt

/** The main action in a page header. Android uses a plain text button there. */
@Composable
private fun HeaderButton(text: String, enabled: Boolean = true, onClick: () -> Unit) =
    if (LocalPhone.current) TextButton(onClick, enabled = enabled) { Text(text) } else Button(onClick, enabled = enabled) { Text(text) }

private val Format.hasVideo get() = vcodec != null && vcodec != "none"
private val Format.hasAudio get() = acodec != null && acodec != "none"
private val Format.isAudioOnly get() = vcodec == "none" && hasAudio
private val Format.isVideoOnly get() = acodec == "none" && hasVideo

/** Applies a manual format choice the way Seal's downloadVideoWithConfigurations does. */
fun DownloadPreferences.withFormats(
    formats: List<Format>, title: String, subtitles: List<String>, info: VideoInfo,
): DownloadPreferences {
    val audioOnly = formats.isNotEmpty() && formats.all { it.vcodec == "none" && it.acodec != "none" }
    val base = copy(
        formatIdString = formats.joinToString("+") { it.formatId.orEmpty() },
        mergeAudioStream = formats.count { it.vcodec == "none" && it.acodec != "none" } > 1,
        extractAudio = if (formats.isEmpty()) extractAudio else audioOnly,
        newTitle = title,
    )
    return if (subtitles.isEmpty()) base else base.copy(
        downloadSubtitle = true,
        autoSubtitle = !info.subtitles.keys.containsAll(subtitles),
        subtitleLanguage = subtitles.joinToString(","),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FormatPage(info: VideoInfo, url: String, onClose: () -> Unit, onQueued: () -> Unit) {
    val phone = LocalPhone.current
    val side = if (phone) 16.dp else 24.dp
    val formats = remember(info) { info.formats.orEmpty().reversed() }
    val preferences = remember { DownloadPreferences() }
    val audio = remember { mutableStateListOf<Format>() }
    var video by remember { mutableStateOf<Format?>(null) }
    var title by remember { mutableStateOf("") }
    var renaming by remember { mutableStateOf(false) }
    val subtitles = remember { mutableStateListOf<String>() }
    val chosen = listOfNotNull(video) + audio
    val suggested = info.requestedFormats ?: info.requestedDownloads?.map { it.toFormat() } ?: emptyList()

    Column {
        PageHeader(str("format_selection"), navigation = { IconAction(Icons.Outlined.Close, str("close"), onClick = onClose) }) {
            HeaderButton(str("download")) {
                val size = chosen.sumOf { it.fileSize ?: it.fileSizeApprox ?: 0.0 }
                Downloader.enqueueVideo(
                    if (size > 0) info.copy(fileSize = size) else info, url,
                    preferences.withFormats(chosen, title, subtitles.toList(), info)
                )
                onQueued()
            }
        }
        LazyVerticalGrid(
            GridCells.Adaptive(if (phone) 150.dp else 210.dp), contentPadding = PaddingValues(start = side, end = side, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            wide {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Thumbnail(info.thumbnail.toHttpsUrl(), Modifier.width(if (phone) 140.dp else 220.dp).aspectRatio(16f / 9f))
                    Column(Modifier.weight(1f).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(title.ifEmpty { info.title }, style = MaterialTheme.typography.run { if (phone) titleMedium else titleLarge }, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        Text(info.uploader ?: info.channel ?: "", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        info.duration?.let { Text(it.roundToInt().toDurationText(), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                    IconAction(Icons.Outlined.Edit, str("rename")) { renaming = true }
                }
            }
            if (info.subtitles.isNotEmpty()) {
                wide { GroupTitle(str("subtitle_language")) }
                wide {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        info.subtitles.filterKeys { it != "live_chat" }.forEach { (code, items) ->
                            FilterChip(code in subtitles, {
                                if (!subtitles.remove(code)) subtitles.add(code)
                            }, { Text(items.firstOrNull()?.name ?: code) })
                        }
                    }
                }
            }
            wide { GroupTitle(str("suggested")) }
            wide {
                FormatCard(
                    suggested.joinToString("  +  ") { it.format ?: it.formatId.orEmpty() }.ifEmpty { str("best_quality") },
                    suggested.sumOf { it.fileSize ?: it.fileSizeApprox ?: 0.0 }.toFileSizeText(),
                    selected = chosen.isEmpty(), accent = MaterialTheme.colorScheme.primary
                ) { audio.clear(); video = null }
            }
            // One picture stream may be combined with any number of audio-only streams.
            group("audio", formats.filter { it.isAudioOnly }, { it in audio }) { if (!audio.remove(it)) audio.add(it) }
            group("video_only", formats.filter { it.isVideoOnly }, { it == video }) { video = if (video == it) null else it }
            group("video", formats.filter { it.hasVideo && it.acodec != "none" }, { it == video }) { video = if (video == it) null else it }
        }
    }
    if (renaming) TextDialog(str("rename"), title.ifEmpty { info.title }, onDismiss = { renaming = false }) {
        title = if (it == info.title) "" else it
        renaming = false
    }
}

private fun LazyGridScope.wide(content: @Composable () -> Unit) = item(span = { GridItemSpan(maxLineSpan) }) { content() }

private fun LazyGridScope.group(key: String, formats: List<Format>, isSelected: (Format) -> Boolean, onClick: (Format) -> Unit) {
    if (formats.isEmpty()) return
    wide { GroupTitle(str(key)) }
    items(formats) { f ->
        val codecs = listOfNotNull(f.vcodec, f.acodec).filter { it != "none" }.joinToString(" ") { it.substringBefore(".") }
        val rate = f.tbr?.let { "%.0f Kbps".format(it) }
        FormatCard(
            f.format ?: f.formatId.orEmpty(),
            listOfNotNull((f.fileSize ?: f.fileSizeApprox).toFileSizeText(), rate, "${f.ext.orEmpty()} $codecs".trim()).joinToString("  ·  "),
            isSelected(f), MaterialTheme.colorScheme.secondary
        ) { onClick(f) }
    }
}

@Composable
private fun GroupTitle(text: String) =
    Text(text, Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)

@Composable
private fun FormatCard(title: String, detail: String, selected: Boolean, accent: Color, onClick: () -> Unit) {
    OutlinedCard(
        onClick, Modifier.fillMaxWidth(),
        colors = CardDefaults.outlinedCardColors(if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent),
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) accent else MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
        }
    }
}

@Composable
fun PlaylistPage(playlist: PlaylistResult, url: String, onClose: () -> Unit, onQueued: () -> Unit) {
    val entries = playlist.entries.orEmpty()
    val selected = remember { mutableStateListOf<Int>() }
    Column {
        PageHeader(
            if (selected.isEmpty()) str("download_playlist") else str("selected_item_count", selected.size),
            navigation = { IconAction(Icons.Outlined.Close, str("close"), onClick = onClose) }
        ) {
            TextButton(onClick = {
                val all = selected.size == entries.size
                selected.clear()
                if (!all) selected.addAll(entries.indices)
            }) { Text(str("select_all")) }
            HeaderButton(str("start_download"), selected.isNotEmpty()) {
                val preferences = DownloadPreferences()
                // The newest task is shown first, so add in reverse to keep playlist order on screen.
                selected.sortedDescending().forEach { i ->
                    val entry = entries[i]
                    Downloader.enqueue(
                        DownloadTask(
                            url = playlist.originalUrl ?: playlist.webpageUrl ?: url,
                            preferences = preferences, playlistItem = i + 1,
                            title = entry.title ?: "${i + 1}",
                            author = entry.channel ?: entry.uploader ?: playlist.channel ?: playlist.uploader ?: "",
                            thumbnail = entry.thumbnails?.lastOrNull()?.url.toHttpsUrl(),
                            duration = entry.duration?.roundToInt() ?: 0,
                        )
                    )
                }
                onQueued()
            }
        }
        Text(
            str("download_selection_desc", playlist.title.orEmpty()), Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
            itemsIndexed(entries) { i, entry ->
                Row(
                    Modifier.fillMaxWidth()
                        .toggleable(i in selected) { if (!selected.remove(i)) selected.add(i) }
                        .padding(horizontal = 24.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Checkbox(i in selected, null)
                    Thumbnail(entry.thumbnails?.lastOrNull()?.url.toHttpsUrl(), Modifier.width(128.dp).aspectRatio(16f / 9f))
                    Column(Modifier.weight(1f)) {
                        Text("${i + 1}. ${entry.title ?: entry.id.orEmpty()}", style = MaterialTheme.typography.titleSmall, maxLines = 2)
                        Text(
                            listOfNotNull(entry.channel ?: entry.uploader, entry.duration?.takeIf { it > 0 }?.roundToInt()?.toDurationText()).joinToString("  ·  "),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
