import androidx.compose.runtime.Composable
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import com.junkfood.seal.*
import com.junkfood.seal.ui.*
import com.junkfood.seal.util.*
import com.junkfood.seal.util.DownloadUtil.DownloadPreferences
import kotlinx.coroutines.*
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.*

/** Renders every page off screen, which catches crashes and lets the layout be checked by eye. */
class ScreenshotTest {
    private val out = File("build/screenshots").apply { mkdirs() }

    private fun shoot(name: String, width: Int = 1040, height: Int = 720, content: @Composable () -> Unit) {
        val scene = ImageComposeScene(width, height, Density(1f), content = content)
        try {
            var time = 0L
            repeat(12) { scene.render(time); time += 50_000_000L; Thread.sleep(5) }
            File(out, "$name.png").writeBytes(scene.render(time).encodeToData(EncodedImageFormat.PNG)!!.bytes)
        } finally { scene.close() }
    }

    @Test fun pages() {
        val state = AppState(CoroutineScope(SupervisorJob()))
        val formats = listOf(
            Format("140", "medium", "m4a", "mp4a.40.2", "none", format = "140 - audio only (medium)", tbr = 129.0, fileSize = 3.1e6),
            Format("251", "medium", "webm", "opus", "none", format = "251 - audio only (medium)", tbr = 135.0, fileSize = 3.4e6),
            Format("137", "1080p", "mp4", "none", "avc1.640028", format = "137 - 1920x1080 (1080p)", tbr = 4400.0, fileSize = 9.8e7),
            Format("18", "360p", "mp4", "mp4a.40.2", "avc1.42001E", format = "18 - 640x360 (360p)", tbr = 500.0),
        )
        val info = VideoInfo(id = "x", title = "Sample video title", uploader = "Sample creator", duration = 212.0, formats = formats,
            requestedFormats = formats.subList(1, 3), subtitles = mapOf("en" to listOf(SubtitleFormat("vtt", "", "English"))))
        val playlist = PlaylistResult(title = "Sample playlist", channel = "Creator", type = "playlist",
            entries = (1..5).map { Entries(title = "Episode $it", duration = 60.0 * it, channel = "Creator") })
        Downloader.tasks += DownloadTask("https://e.com/1", DownloadPreferences(), title = "Downloading now", author = "Creator", duration = 90)
            .apply { status = Status.Downloading; progress = 0.42f; detail = "42.00 MB / 100.00 MB  ·  5.10 MB/s  ·  00:11" }
        Downloader.tasks += DownloadTask("https://e.com/2", DownloadPreferences(), title = "Finished video", author = "Creator").apply { status = Status.Completed }
        Downloader.tasks += DownloadTask("https://e.com/3", DownloadPreferences(), title = "Failed video").apply { status = Status.Error; error = "ERROR: HTTP Error 404: Not Found" }
        shoot("home") { App(state) }
        state.error = "ERROR: Unable to download webpage"; shoot("home-error") { App(state) }
        state.page = Page.Formats(info, "https://e.com"); shoot("formats") { App(state) }
        state.page = Page.Playlist(playlist, "https://e.com"); shoot("playlist") { App(state) }
        state.page = Page.History; shoot("history") { App(state) }
        for (tab in 0..5) shoot("settings-$tab") { SealTheme { SettingsPage(state, tab) } }
        val template = CommandTemplate(name = "MP3 with cover", template = "-x --audio-format mp3\n--embed-thumbnail")
        val done = CommandTask(template, listOf("https://e.com/a")).apply {
            status = Status.Error
            listOf("[generic] Extracting URL: https://e.com/a", "WARNING: Falling back on generic information extractor", "ERROR: Unable to download webpage: HTTP Error 404").forEach(::append)
        }
        val running = CommandTask(template, listOf("https://e.com/b")).apply { status = Status.Downloading; append("[download]  42.0% of 4.17MiB at 1.20MiB/s ETA 00:02") }
        Commands.tasks += listOf(running, done)
        state.page = Page.Commands; shoot("commands") { App(state) }
        state.page = Page.Log(done); shoot("command-log") { App(state) }
        shoot("command-editor") { SealTheme { TemplateDialog(template, {}) {} } }
        fun phone(name: String, page: Page) { state.page = page; shoot("phone-$name", 412, 860) { SealTheme { PhoneApp(state) } } }
        state.error = null; state.url = "https://e.com/watch"
        phone("home", Page.Home)
        History.items.clear() // In memory only. Nothing is saved.
        phone("history-empty", Page.History)
        val media = File("build/screenshots/home.png").absolutePath
        History.items += HistoryItem(title = "Sample video with a fairly long title that wraps", author = "Creator", url = "https://e.com/1", thumbnail = "", path = media, extractor = "generic", audio = false)
        History.items += HistoryItem(title = "Sample song", author = "Artist", url = "https://e.com/2", thumbnail = "", path = "C:/missing.mp3", extractor = "generic", audio = true)
        phone("history", Page.History)
        phone("tasks", Page.Commands); phone("templates", Page.Templates); phone("log", Page.Log(done))
        phone("formats", Page.Formats(info, "https://e.com")); phone("playlist", Page.Playlist(playlist, "https://e.com"))
        phone("settings", Page.Settings)
        for (i in 0..5) phone("settings-$i", Page.SettingsSection(i))
        shoot("phone-configure", 412, 860) { SealTheme { ConfigureSheet({}, {}) } }
        state.page = Page.Home
        shoot("scale-dialog") { SealTheme(150) { SettingsPage(state, LOOK_AND_FEEL); TemplateDialog(template, {}) {} } }
        shoot("scale-settings") { SealTheme(150) { SettingsPage(state, LOOK_AND_FEEL) } }
        shoot("scale-phone", 618, 1032) { SealTheme(150) { PhoneApp(state) } }
        shoot("scale-sheet", 618, 1032) { SealTheme(150) { ConfigureSheet({}, {}) } }
        assertEquals(34, out.listFiles()!!.count { it.extension == "png" })
    }
}