package com.junkfood.seal.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.junkfood.seal.CommandTask
import com.junkfood.seal.CommandTemplate
import com.junkfood.seal.Commands
import com.junkfood.seal.Downloader
import com.junkfood.seal.util.DownloadUtil
import com.junkfood.seal.util.DownloadUtil.DownloadPreferences
import com.junkfood.seal.util.FORMAT_SELECTION
import com.junkfood.seal.util.PORTRAIT
import com.junkfood.seal.util.PlaylistResult
import com.junkfood.seal.util.Prefs
import com.junkfood.seal.util.VideoInfo
import com.junkfood.seal.util.YtDlp
import com.junkfood.seal.util.matchUrl
import com.junkfood.seal.util.str
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

sealed interface Page {
    data object Home : Page
    data object Commands : Page
    data class Log(val task: CommandTask) : Page
    data object History : Page
    data object Templates : Page // Phone layout only. The wide layout shows templates on the Commands page.
    data object Settings : Page
    data class SettingsSection(val index: Int) : Page
    data class Formats(val info: VideoInfo, val url: String) : Page
    data class Playlist(val result: PlaylistResult, val url: String) : Page
}

class AppState(private val scope: CoroutineScope) {
    var page by mutableStateOf<Page>(Page.Home)
    var url by mutableStateOf("")
    var commandUrls by mutableStateOf("")
    var error by mutableStateOf<String?>(null)
    var isFetching by mutableStateOf(false)
        private set
    var isUpdating by mutableStateOf(false)
        private set
    var ytDlpVersion by mutableStateOf("")
        private set
    val snackbar = SnackbarHostState()
    private var fetchJob: Job? = null

    fun toast(text: String) {
        scope.launch { snackbar.showSnackbar(text) }
    }

    fun paste() {
        val match = matchUrl(Windows.clipboardText())
        if (match.isEmpty()) toast(str("paste_fail_msg")) else {
            url = match
            error = null
        }
    }

    fun validateUrl(): Boolean {
        val match = matchUrl(url)
        if (match.isEmpty()) toast(str(if (url.isBlank()) "url_empty" else "invalid_input")) else url = match
        return match.isNotEmpty()
    }

    /** Returns false, after telling the user why, when [text] has no usable links. */
    fun runCommand(template: CommandTemplate, text: String): Boolean {
        val urls = Commands.splitUrls(text)
        // Windows command lines cannot carry quotes reliably, and valid links never contain them.
        val problem = if (urls.isEmpty()) "url_empty" else if (urls.any { '"' in it }) "invalid_input" else null
        if (problem != null) toast(str(problem)) else Commands.start(template, urls)
        return problem == null
    }

    fun fetch() {
        if (isFetching) return
        val target = url
        val preferences = DownloadPreferences()
        error = null
        isFetching = true
        fetchJob = scope.launch {
            try {
                when (val info = DownloadUtil.fetchInfo(target, preferences)) {
                    is PlaylistResult -> page = Page.Playlist(info, target)
                    is VideoInfo ->
                        if (Prefs.bool(FORMAT_SELECTION) && !info.formats.isNullOrEmpty()) page = Page.Formats(info, target)
                        else {
                            Downloader.enqueueVideo(info, target, preferences)
                            url = ""
                        }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e.message ?: str("unknown_error")
            } finally {
                isFetching = false
            }
        }
    }

    fun cancelFetch() {
        fetchJob?.cancel()
    }

    fun onQueued() {
        url = ""
        page = Page.Home
    }

    suspend fun loadYtDlpVersion() {
        ytDlpVersion = runCatching { YtDlp.run(listOf("--version")).trim() }.getOrDefault("")
    }

    fun updateYtDlp() {
        if (Downloader.tasks.any { it.status.isActive } || Commands.tasks.any { it.status.isActive } || isFetching) return toast(str("task_running"))
        isUpdating = true
        scope.launch {
            try {
                YtDlp.run(listOf("--ignore-config", "-U"))
                loadYtDlpVersion()
                toast("${str("yt_dlp_up_to_date")}: $ytDlpVersion")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                toast(str("yt_dlp_update_fail"))
            } finally {
                isUpdating = false
            }
        }
    }
}

@Composable
fun App(state: AppState) = SealTheme {
    Box(Modifier.fillMaxSize()) {
        if (Prefs.bool(PORTRAIT)) PhoneApp(state) else Row {
            NavigationRail(Modifier.fillMaxHeight(), containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                val commands = state.page is Page.Commands || state.page is Page.Log || state.page is Page.Templates
                val settings = state.page is Page.Settings || state.page is Page.SettingsSection
                val home = !commands && !settings && state.page !is Page.History
                NavigationRailItem(home, { state.page = Page.Home }, { Icon(Icons.Outlined.FileDownload, null) }, label = { Text(str("download")) })
                NavigationRailItem(commands, { state.page = Page.Commands }, { Icon(Icons.Outlined.Terminal, null) }, label = { Text(str("commands")) })
                NavigationRailItem(state.page is Page.History, { state.page = Page.History }, { Icon(Icons.Outlined.Subscriptions, null) }, label = { Text(str("downloads_history")) })
                NavigationRailItem(settings, { state.page = Page.Settings }, { Icon(Icons.Outlined.Settings, null) }, label = { Text(str("settings")) })
                Spacer(Modifier.weight(1f))
                IconAction(Icons.Outlined.Smartphone, "Phone layout") { Prefs.set(PORTRAIT, true) }
                Spacer(Modifier.height(12.dp))
            }
            Box(Modifier.weight(1f).fillMaxHeight(), Alignment.TopCenter) {
                Box(Modifier.widthIn(max = 1100.dp).fillMaxSize()) {
                    when (val page = state.page) {
                        Page.Home -> HomePage(state)
                        Page.Commands, Page.Templates -> CommandsPage(state)
                        is Page.Log -> LogPage(page.task, state)
                        Page.History -> HistoryPage(state)
                        Page.Settings -> SettingsPage(state)
                        is Page.SettingsSection -> SettingsPage(state, page.index)
                        is Page.Formats -> FormatPage(page.info, page.url, { state.page = Page.Home }, state::onQueued)
                        is Page.Playlist -> PlaylistPage(page.result, page.url, { state.page = Page.Home }, state::onQueued)
                    }
                }
            }
        }
        SnackbarHost(state.snackbar, Modifier.align(Alignment.BottomCenter).padding(16.dp))
    }
}
