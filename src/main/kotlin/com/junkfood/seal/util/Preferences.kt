package com.junkfood.seal.util

import androidx.compose.runtime.mutableStateMapOf
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** Windows locations that replace Android's app-private and shared storage. */
object AppDirs {
    val data: File by lazy {
        val override = System.getenv("SEAL_DATA_DIR")
        val dir = if (!override.isNullOrBlank()) File(override)
        else File(System.getenv("APPDATA") ?: System.getProperty("user.home"), "Seal")
        dir.apply { mkdirs() }
    }
    val temp: File get() = File(data, "temp").apply { mkdirs() }
    val archive: File get() = File(data, "archive.txt")
    private val home get() = System.getProperty("user.home")
    val defaultVideo: String get() = File(home, "Downloads\\Seal").path
    val defaultCommand: String get() = File(home, "Downloads\\Seal\\Commands").path
    val defaultAudio: String get() = File(home, "Downloads\\Seal\\Audio").path
}

/** Writes via a temporary file so a crash cannot leave a half-written file behind. */
fun File.writeAtomically(text: String) {
    val tmp = File(parentFile, "$name.tmp")
    tmp.writeText(text)
    Files.move(tmp.toPath(), toPath(), StandardCopyOption.REPLACE_EXISTING)
}

// Key names match Seal for Android.
const val CONCURRENT = "concurrent_fragments"
const val EXTRACT_AUDIO = "extract_audio"
const val THUMBNAIL = "create_thumbnail"
const val CONFIGURE = "configure"
const val DARK_THEME_VALUE = "dark_theme_value"
const val HIGH_CONTRAST = "high_contrast"
const val DYNAMIC_COLOR = "dynamic_color"
const val THEME_COLOR = "theme_color"
const val PALETTE_STYLE = "palette_style"
const val AUDIO_CONVERT = "audio_convert"
const val AUDIO_CONVERSION_FORMAT = "audio_convert_format"
const val AUDIO_FORMAT = "audio_format_preferred"
const val AUDIO_QUALITY = "audio_quality"
const val VIDEO_FORMAT = "video_format"
const val VIDEO_QUALITY = "quality"
const val VIDEO_DIRECTORY = "download_dir"
const val AUDIO_DIRECTORY = "audio_dir"
const val SUBDIRECTORY_EXTRACTOR = "sub-directory"
const val SUBDIRECTORY_PLAYLIST_TITLE = "subdirectory_playlist_title"
const val PLAYLIST = "playlist"
const val SUBTITLE = "subtitle"
const val EMBED_SUBTITLE = "embed_subtitle"
const val KEEP_SUBTITLE_FILES = "keep_subtitle"
const val SUBTITLE_LANGUAGE = "sub_lang"
const val AUTO_SUBTITLE = "auto_subtitle"
const val CONVERT_SUBTITLE = "convert_subtitle"
const val SPONSORBLOCK = "sponsorblock"
const val SPONSORBLOCK_CATEGORIES = "sponsorblock_categories"
const val COOKIES = "cookies"
const val COOKIES_FILE = "cookies_file"
const val PRIVATE_MODE = "private_mode"
const val RATE_LIMIT = "rate_limit"
const val MAX_RATE = "max_rate"
const val CROP_ARTWORK = "crop_artwork"
const val EMBED_THUMBNAIL = "embed_thumbnail"
const val FORMAT_SELECTION = "format_selection"
const val PROXY = "proxy"
const val PROXY_URL = "proxy_url"
const val OUTPUT_TEMPLATE = "output_template"
const val DOWNLOAD_ARCHIVE = "download_archive"
const val EMBED_METADATA = "embed_metadata"
const val RESTRICT_FILENAMES = "restrict_filenames"
const val FORCE_IPV4 = "force_ipv4"
const val MERGE_OUTPUT_MKV = "merge_to_mkv"
const val NOTIFICATION = "notification"
const val COMMAND_DIRECTORY = "command_directory"
const val TEMPLATE_ID = "template_id"
const val CUSTOM_COMMAND = "custom_command"
const val PORTRAIT = "portrait"
const val UI_SCALE = "ui_scale" // Percent

const val NOT_SPECIFIED = 0
const val CONVERT_ASS = 1
const val CONVERT_LRC = 2
const val CONVERT_SRT = 3
const val CONVERT_VTT = 4
const val OPUS = 1
const val M4A = 2
const val FORMAT_COMPATIBILITY = 1
const val FORMAT_QUALITY = 2
const val CONVERT_MP3 = 0
const val CONVERT_M4A = 1
const val HIGH = 1
const val MEDIUM = 2
const val LOW = 3
const val THEME_SYSTEM = 1
const val THEME_DARK = 2
const val THEME_LIGHT = 3
const val DEFAULT_SEED_COLOR = 0xa3d48d

private val defaults: Map<String, Any> by lazy {
    mapOf(
        SPONSORBLOCK_CATEGORIES to "default",
        MAX_RATE to "1000",
        SUBTITLE_LANGUAGE to "en.*,.*-orig",
        OUTPUT_TEMPLATE to DownloadUtil.OUTPUT_TEMPLATE_ID,
        VIDEO_DIRECTORY to AppDirs.defaultVideo,
        AUDIO_DIRECTORY to AppDirs.defaultAudio,
        COMMAND_DIRECTORY to AppDirs.defaultCommand,
        FORMAT_SELECTION to true,
        CONFIGURE to true,
        NOTIFICATION to true,
        EMBED_METADATA to true,
        CONCURRENT to 8,
        UI_SCALE to 100,
        DARK_THEME_VALUE to THEME_SYSTEM,
        VIDEO_FORMAT to FORMAT_QUALITY,
        THEME_COLOR to DEFAULT_SEED_COLOR,
    )
}

/**
 * Replaces MMKV. Values live in a snapshot map, so any composable that reads a preference
 * recomposes when it changes.
 */
object Prefs {
    private val file = File(AppDirs.data, "preferences.json")
    private val json = Json { prettyPrint = true }
    private val values = mutableStateMapOf<String, JsonPrimitive>()

    init {
        if (file.exists()) runCatching {
            json.parseToJsonElement(file.readText()).jsonObject.forEach { (k, v) ->
                if (v is JsonPrimitive) values[k] = v
            }
        }.onFailure {
            // Keep the unreadable file for recovery instead of silently overwriting it.
            runCatching { file.copyTo(File(file.parentFile, "preferences.bad.json"), overwrite = true) }
        }
    }

    fun bool(key: String): Boolean = values[key]?.booleanOrNull ?: (defaults[key] as? Boolean ?: false)
    fun int(key: String): Int = values[key]?.intOrNull ?: (defaults[key] as? Int ?: 0)
    fun string(key: String): String = values[key]?.contentOrNull ?: (defaults[key] as? String ?: "")

    fun set(key: String, value: Boolean) = put(key, JsonPrimitive(value))
    fun set(key: String, value: Int) = put(key, JsonPrimitive(value))
    fun set(key: String, value: String) = put(key, JsonPrimitive(value))

    @Synchronized
    private fun put(key: String, value: JsonPrimitive) {
        values[key] = value
        file.writeAtomically(json.encodeToString(JsonObject.serializer(), JsonObject(values.toMap())))
    }
}
