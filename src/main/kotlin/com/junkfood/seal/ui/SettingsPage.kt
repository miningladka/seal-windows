package com.junkfood.seal.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.SettingsApplications
import androidx.compose.material.icons.rounded.SignalWifi4Bar
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.junkfood.seal.APP_VERSION
import com.junkfood.seal.util.*

private val seedColors = listOf(DEFAULT_SEED_COLOR, 0x6750A4, 0x0061A4, 0x006A60, 0x9C4146, 0x8B5000, 0x984061)

class SettingsGroup(val title: String, val description: String, val icon: ImageVector, val content: @Composable () -> Unit)

const val LOOK_AND_FEEL = 4

fun settingsSections(state: AppState) = listOf(
    SettingsGroup(str("general_settings"), str("general_settings_desc"), Icons.Rounded.SettingsApplications) { General(state) },
    SettingsGroup(str("download_directory"), str("download_directory_desc"), Icons.Rounded.Folder) { Directories() },
    SettingsGroup(
        str("format"), str("format_settings_desc"), if (Prefs.bool(EXTRACT_AUDIO)) Icons.Rounded.AudioFile else Icons.Rounded.VideoFile
    ) { Formats() },
    SettingsGroup(str("network"), str("network_settings_desc"), Icons.Rounded.SignalWifi4Bar) { Network() },
    SettingsGroup(str("look_and_feel"), str("display_settings"), Icons.Rounded.Palette) { LookAndFeel(state) },
    SettingsGroup(str("about"), str("about_page"), Icons.Rounded.Info) { About() },
)

/** Icons the Android app shows beside each setting, used by the phone layout. */
val settingIcons: Map<String, ImageVector> = mapOf(
    CONFIGURE to Icons.Outlined.DoneAll, NOTIFICATION to Icons.Outlined.Notifications, THUMBNAIL to Icons.Outlined.Image,
    PLAYLIST to Icons.Outlined.PlaylistAddCheck, DOWNLOAD_ARCHIVE to Icons.Outlined.Archive, SPONSORBLOCK to Icons.Outlined.MoneyOff,
    PRIVATE_MODE to Icons.Outlined.History, VIDEO_DIRECTORY to Icons.Outlined.VideoLibrary, AUDIO_DIRECTORY to Icons.Outlined.LibraryMusic,
    COMMAND_DIRECTORY to Icons.Outlined.Folder, SUBDIRECTORY_EXTRACTOR to Icons.Outlined.SnippetFolder,
    SUBDIRECTORY_PLAYLIST_TITLE to Icons.Outlined.SnippetFolder, OUTPUT_TEMPLATE to Icons.Outlined.FolderSpecial,
    RESTRICT_FILENAMES to Icons.Outlined.Spellcheck, EXTRACT_AUDIO to Icons.Outlined.MusicNote, AUDIO_FORMAT to Icons.Outlined.AudioFile,
    AUDIO_QUALITY to Icons.Outlined.HighQuality, AUDIO_CONVERT to Icons.Outlined.Sync, EMBED_METADATA to Icons.Outlined.ArtTrack,
    CROP_ARTWORK to Icons.Outlined.Crop, VIDEO_FORMAT to Icons.Outlined.VideoFile, VIDEO_QUALITY to Icons.Outlined.HighQuality,
    EMBED_THUMBNAIL to Icons.Outlined.Photo, MERGE_OUTPUT_MKV to Icons.Outlined.Movie, SUBTITLE to Icons.Outlined.Subtitles,
    SUBTITLE_LANGUAGE to Icons.Outlined.Language, CONVERT_SUBTITLE to Icons.Outlined.Sync, AUTO_SUBTITLE to Icons.Outlined.ClosedCaption,
    EMBED_SUBTITLE to Icons.Outlined.Subtitles, KEEP_SUBTITLE_FILES to Icons.Outlined.Save, RATE_LIMIT to Icons.Outlined.Speed,
    PROXY to Icons.Outlined.VpnKey, CONCURRENT to Icons.Outlined.OfflineBolt, FORCE_IPV4 to Icons.Outlined.SettingsEthernet,
    COOKIES to Icons.Outlined.Cookie, DYNAMIC_COLOR to Icons.Outlined.Colorize, DARK_THEME_VALUE to Icons.Outlined.DarkMode,
    HIGH_CONTRAST to Icons.Outlined.Contrast, PORTRAIT to Icons.Outlined.Smartphone, UI_SCALE to Icons.Outlined.ZoomIn,
)

fun videoFormats() = listOf(NOT_SPECIFIED to str("not_specified"), FORMAT_COMPATIBILITY to str("prefer_compatibility_desc"), FORMAT_QUALITY to str("prefer_quality_desc"))
fun videoQualities() = listOf(0 to str("best_quality"), 1 to "2160p", 2 to "1440p", 3 to "1080p", 4 to "720p", 5 to "480p", 6 to "360p", 7 to str("lowest_quality"))
fun audioFormats() = listOf(NOT_SPECIFIED to str("not_specified"), OPUS to "OPUS", M4A to "M4A")
fun audioConversions() = listOf(CONVERT_MP3 to str("convert_to", "mp3"), CONVERT_M4A to str("convert_to", "m4a"))

@Composable
fun SettingsPage(state: AppState, initialTab: Int = 0) {
    val tabs = settingsSections(state)
    var tab by remember { mutableStateOf(initialTab) }
    Column {
        PageHeader(str("settings"))
        PrimaryScrollableTabRow(tab, containerColor = Color.Transparent, edgePadding = 16.dp) {
            tabs.forEachIndexed { i, section -> Tab(tab == i, { tab = i }, text = { Text(section.title) }) }
        }
        key(tab) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 8.dp)) { tabs[tab].content() }
        }
    }
}

@Composable
private fun General(state: AppState) {
    LaunchedEffect(Unit) { state.loadYtDlpVersion() }
    ActionSetting(
        str("ytdlp_update_action"),
        if (state.isUpdating) "Updating…" else state.ytDlpVersion.ifEmpty { str("ytdlp_update") },
        enabled = !state.isUpdating, onClick = state::updateYtDlp
    )
    SwitchSetting(str("settings_before_download"), str("settings_before_download_desc"), CONFIGURE)
    SwitchSetting(str("download_notification"), str("download_notification_desc"), NOTIFICATION)
    SwitchSetting(str("create_thumbnail"), str("create_thumbnail_summary"), THUMBNAIL)
    SwitchSetting(str("download_playlist"), str("download_playlist_desc"), PLAYLIST)
    SwitchSetting(str("download_archive"), str("download_archive_desc"), DOWNLOAD_ARCHIVE)
    SwitchSetting(str("sponsorblock"), str("sponsorblock_desc"), SPONSORBLOCK)
    TextSetting(str("sponsorblock_categories"), SPONSORBLOCK_CATEGORIES, Prefs.bool(SPONSORBLOCK), str("sponsorblock_categories_desc"))
    SectionTitle(str("privacy"))
    SwitchSetting(str("private_mode"), str("private_mode_desc"), PRIVATE_MODE)
}

@Composable
private fun Directories() {
    @Composable
    fun Folder(title: String, key: String) = ActionSetting(title, Prefs.string(key), icon = settingIcons[key]) {
        Windows.pickFolder(Prefs.string(key))?.let { Prefs.set(key, it) }
    }
    Folder(str("video_directory"), VIDEO_DIRECTORY)
    Folder(str("audio_directory"), AUDIO_DIRECTORY)
    Folder(str("custom_command_directory"), COMMAND_DIRECTORY)
    SectionTitle(str("subdirectory"))
    SwitchSetting(str("website"), str("subdirectory_desc"), SUBDIRECTORY_EXTRACTOR)
    SwitchSetting(str("playlist_title"), str("subdirectory_desc"), SUBDIRECTORY_PLAYLIST_TITLE)
    SectionTitle(str("advanced_settings"))
    TextSetting(str("output_template"), OUTPUT_TEMPLATE, description = str("output_template_desc")) { "%(ext)s" in it }
    SwitchSetting(str("restrict_filenames"), str("restrict_filenames_desc"), RESTRICT_FILENAMES)
}

@Composable
private fun Formats() {
    SectionTitle(str("audio"))
    SwitchSetting(str("extract_audio"), str("extract_audio_summary"), EXTRACT_AUDIO)
    ChoiceSetting(str("audio_format_preference"), AUDIO_FORMAT, audioFormats(), !Prefs.bool(AUDIO_CONVERT))
    ChoiceSetting(str("audio_quality"), AUDIO_QUALITY, listOf(NOT_SPECIFIED to str("unlimited"), HIGH to "192 Kbps", MEDIUM to "128 Kbps", LOW to "64 Kbps"), !Prefs.bool(AUDIO_CONVERT))
    SwitchSetting(str("convert_audio_format"), str("convert_audio_format_desc"), AUDIO_CONVERT)
    ChoiceSetting(str("convert_audio"), AUDIO_CONVERSION_FORMAT, audioConversions(), Prefs.bool(AUDIO_CONVERT))
    SwitchSetting(str("embed_metadata"), str("embed_metadata_desc"), EMBED_METADATA)
    SwitchSetting(str("crop_artwork"), str("crop_artwork_desc"), CROP_ARTWORK, Prefs.bool(EMBED_METADATA))
    SectionTitle(str("video"))
    ChoiceSetting(str("video_format_preference"), VIDEO_FORMAT, videoFormats())
    ChoiceSetting(str("video_quality"), VIDEO_QUALITY, videoQualities())
    SwitchSetting(str("embed_thumbnail"), str("embed_thumbnail_desc"), EMBED_THUMBNAIL)
    SwitchSetting(str("remux_container_mkv"), str("remux_container_mkv_desc"), MERGE_OUTPUT_MKV)
    SectionTitle(str("subtitle"))
    val subtitles = Prefs.bool(SUBTITLE)
    SwitchSetting(str("download_subtitles"), str("subtitle_desc"), SUBTITLE)
    TextSetting(str("subtitle_language"), SUBTITLE_LANGUAGE, subtitles, str("subtitle_language_desc"))
    SwitchSetting(str("auto_subtitle"), str("auto_subtitle_desc"), AUTO_SUBTITLE, subtitles)
    SwitchSetting(str("embed_subtitles"), str("embed_subtitles_mkv_msg"), EMBED_SUBTITLE, subtitles)
    SwitchSetting(str("keep_subtitle_files"), "", KEEP_SUBTITLE_FILES, subtitles && Prefs.bool(EMBED_SUBTITLE))
    ChoiceSetting(
        str("convert_subtitle"), CONVERT_SUBTITLE,
        listOf(NOT_SPECIFIED to str("not_convert"), CONVERT_ASS to "ass", CONVERT_LRC to "lrc", CONVERT_SRT to "srt", CONVERT_VTT to "vtt"), subtitles
    )
}

@Composable
private fun Network() {
    SwitchSetting(str("rate_limit"), str("rate_limit_desc"), RATE_LIMIT)
    TextSetting("${str("max_rate")} (KB/s)", MAX_RATE, Prefs.bool(RATE_LIMIT)) { it.isNumberInRange(1..1_000_000) }
    ChoiceSetting(
        str("concurrent_download"), CONCURRENT,
        listOf(1 to str("off"), 4 to "4", 8 to "8", 16 to "16", 24 to "24")
    )
    SwitchSetting(str("proxy"), str("proxy_desc"), PROXY)
    TextSetting("Proxy URL", PROXY_URL, Prefs.bool(PROXY), "http://127.0.0.1:8080")
    SwitchSetting(str("force_ipv4"), str("force_ipv4_desc"), FORCE_IPV4)
    SectionTitle(str("cookies"))
    SwitchSetting(str("use_cookies"), str("cookies_desc"), COOKIES)
    ActionSetting(str("cookies_file_name"), Prefs.string(COOKIES_FILE).ifEmpty { "Choose an exported cookies.txt file" }, Prefs.bool(COOKIES)) {
        Windows.pickFile(Prefs.string(COOKIES_FILE))?.let { Prefs.set(COOKIES_FILE, it) }
    }
}

@Composable
private fun LookAndFeel(state: AppState) {
    val phone = LocalPhone.current
    if (phone) PhonePalettes()
    // Open this same page in the other layout, so the switch stays in view.
    SwitchSetting("Phone layout", "Portrait window with the Android app's screens", PORTRAIT) { state.page = Page.SettingsSection(LOOK_AND_FEEL) }
    ChoiceSetting("GUI scale", UI_SCALE, listOf(80, 90, 100, 110, 125, 150, 175, 200).map { it to if (it == 100) "100% (default)" else "$it%" })
    ChoiceSetting(str("dark_theme"), DARK_THEME_VALUE, listOf(THEME_SYSTEM to str("follow_system"), THEME_DARK to str("on"), THEME_LIGHT to str("off")))
    SwitchSetting(str("high_contrast"), "", HIGH_CONTRAST)
    SwitchSetting(str("dynamic_color"), "Use the Windows accent color", DYNAMIC_COLOR)
    if (phone) return
    Row(Modifier.padding(horizontal = 24.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        seedColors.forEach { color ->
            val selected = !Prefs.bool(DYNAMIC_COLOR) && Prefs.int(THEME_COLOR) == color
            Box(
                Modifier.size(44.dp).clip(CircleShape).background(Color(color or (0xFF shl 24)))
                    .border(if (selected) 4.dp else 0.dp, if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent, CircleShape)
                    .clickable { Prefs.set(DYNAMIC_COLOR, false); Prefs.set(THEME_COLOR, color) }
            )
        }
    }
    ChoiceSetting("Palette style", PALETTE_STYLE, listOf(0 to "Tonal spot", 1 to "Spritz", 2 to "Fruit salad", 3 to "Vibrant", 4 to "Monochrome"))
}

@Composable
private fun About() {
    ActionSetting("Seal for Windows", "Unofficial Windows port, based on Seal $APP_VERSION by JunkFood02") {
        Windows.openUrl("https://github.com/JunkFood02/Seal")
    }
    ActionSetting("License", "GNU General Public License v3.0") { Windows.openUrl("https://www.gnu.org/licenses/gpl-3.0.html") }
    ActionSetting("yt-dlp", "Video and audio downloader") { Windows.openUrl("https://github.com/yt-dlp/yt-dlp") }
    ActionSetting("FFmpeg", YtDlp.ffmpeg?.path ?: "Not found. Merging and converting need ffmpeg.exe on PATH.") { Windows.openUrl("https://ffmpeg.org") }
    ActionSetting("Deno", YtDlp.deno?.path ?: "Not found. YouTube downloads may be limited.") { Windows.openUrl("https://deno.com") }
}
