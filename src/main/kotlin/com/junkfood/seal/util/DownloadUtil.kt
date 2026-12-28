package com.junkfood.seal.util

import kotlinx.serialization.json.Json

/** yt-dlp option logic ported from Seal's DownloadUtil.kt. */
object DownloadUtil {
    const val BASENAME = "%(title).200B"
    const val EXTENSION = ".%(ext)s"
    const val OUTPUT_TEMPLATE_DEFAULT = BASENAME + EXTENSION
    const val OUTPUT_TEMPLATE_ID = "$BASENAME [%(id)s]$EXTENSION"

    const val INFO_MARK = "[seal-info]"
    const val FILE_MARK = "[seal-file]"
    const val PROGRESS_MARK = "[seal-progress]"

    private const val CROP_ARTWORK =
        "ffmpeg: -c:v mjpeg -vf crop=\"'if(gt(ih,iw),iw,ih)':'if(gt(iw,ih),ih,iw)'\""

    val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

    data class DownloadPreferences(
        val extractAudio: Boolean = Prefs.bool(EXTRACT_AUDIO),
        val createThumbnail: Boolean = Prefs.bool(THUMBNAIL),
        val downloadPlaylist: Boolean = Prefs.bool(PLAYLIST),
        val subdirectoryExtractor: Boolean = Prefs.bool(SUBDIRECTORY_EXTRACTOR),
        val subdirectoryPlaylistTitle: Boolean = Prefs.bool(SUBDIRECTORY_PLAYLIST_TITLE),
        val downloadSubtitle: Boolean = Prefs.bool(SUBTITLE),
        val embedSubtitle: Boolean = Prefs.bool(EMBED_SUBTITLE),
        val keepSubtitle: Boolean = Prefs.bool(KEEP_SUBTITLE_FILES),
        val subtitleLanguage: String = Prefs.string(SUBTITLE_LANGUAGE),
        val autoSubtitle: Boolean = Prefs.bool(AUTO_SUBTITLE),
        val convertSubtitle: Int = Prefs.int(CONVERT_SUBTITLE),
        val concurrentFragments: Int = Prefs.int(CONCURRENT),
        val sponsorBlock: Boolean = Prefs.bool(SPONSORBLOCK),
        val sponsorBlockCategory: String = Prefs.string(SPONSORBLOCK_CATEGORIES),
        val cookies: Boolean = Prefs.bool(COOKIES),
        val cookiesFile: String = Prefs.string(COOKIES_FILE),
        val audioFormat: Int = Prefs.int(AUDIO_FORMAT),
        val audioQuality: Int = Prefs.int(AUDIO_QUALITY),
        val convertAudio: Boolean = Prefs.bool(AUDIO_CONVERT),
        val audioConvertFormat: Int = Prefs.int(AUDIO_CONVERSION_FORMAT),
        val videoFormat: Int = Prefs.int(VIDEO_FORMAT),
        val videoResolution: Int = Prefs.int(VIDEO_QUALITY),
        val privateMode: Boolean = Prefs.bool(PRIVATE_MODE),
        val rateLimit: Boolean = Prefs.bool(RATE_LIMIT),
        val maxDownloadRate: String = Prefs.string(MAX_RATE),
        val cropArtwork: Boolean = Prefs.bool(CROP_ARTWORK),
        val embedThumbnail: Boolean = Prefs.bool(EMBED_THUMBNAIL),
        val proxy: Boolean = Prefs.bool(PROXY),
        val proxyUrl: String = Prefs.string(PROXY_URL),
        val outputTemplate: String = Prefs.string(OUTPUT_TEMPLATE),
        val useDownloadArchive: Boolean = Prefs.bool(DOWNLOAD_ARCHIVE),
        val embedMetadata: Boolean = Prefs.bool(EMBED_METADATA),
        val restrictFilenames: Boolean = Prefs.bool(RESTRICT_FILENAMES),
        val forceIpv4: Boolean = Prefs.bool(FORCE_IPV4),
        val remuxToMkv: Boolean = Prefs.bool(MERGE_OUTPUT_MKV),
        val videoDirectory: String = Prefs.string(VIDEO_DIRECTORY),
        val audioDirectory: String = Prefs.string(AUDIO_DIRECTORY),
        val formatIdString: String = "",
        val mergeAudioStream: Boolean = false,
        val newTitle: String = "",
    ) {
        val mergeToMkv get() = remuxToMkv || (downloadSubtitle && embedSubtitle)
    }

    private class Options {
        val list = mutableListOf<String>()
        fun add(vararg values: Any) { values.forEach { list += it.toString() } }
    }

    private fun Options.addNetwork(p: DownloadPreferences) {
        if (p.cookies && p.cookiesFile.isNotBlank()) add("--cookies", p.cookiesFile)
        if (p.proxy && p.proxyUrl.isNotBlank()) add("--proxy", p.proxyUrl)
        if (p.forceIpv4) add("-4")
        if (p.restrictFilenames) add("--restrict-filenames")
    }

    /** Options Seal adds around a custom template. The template comes later, so it can override them. */
    fun commandOptions(p: DownloadPreferences, folder: String): List<String> = Options().apply {
        add("--newline", "-P", folder)
        if (p.useDownloadArchive) add("--download-archive", AppDirs.archive.absolutePath)
        if (p.restrictFilenames) add("--restrict-filenames")
        if (p.cookies && p.cookiesFile.isNotBlank()) add("--cookies", p.cookiesFile)
    }.list

    private fun audioSorter(p: DownloadPreferences) = listOf(
        when (p.audioFormat) {
            M4A -> "acodec:aac"
            OPUS -> "acodec:opus"
            else -> ""
        },
        when (p.audioQuality) {
            HIGH -> "abr~192"
            MEDIUM -> "abr~128"
            LOW -> "abr~64"
            else -> ""
        }
    ).filter { it.isNotEmpty() }.joinToString(",")

    private fun videoSorter(p: DownloadPreferences) = listOf(
        when (p.videoFormat) {
            FORMAT_COMPATIBILITY -> "proto,vcodec:h264,ext"
            FORMAT_QUALITY -> "vcodec:vp9.2"
            else -> ""
        },
        when (p.videoResolution) {
            1 -> "res:2160"
            2 -> "res:1440"
            3 -> "res:1080"
            4 -> "res:720"
            5 -> "res:480"
            6 -> "res:360"
            7 -> "+res"
            else -> ""
        }
    ).filter { it.isNotEmpty() }.joinToString(",")

    private fun Options.addSorter(sorter: String) {
        if (sorter.isNotEmpty()) add("-S", sorter)
    }

    private fun fullSorter(p: DownloadPreferences) =
        listOf(videoSorter(p), audioSorter(p)).filter { it.isNotEmpty() }.joinToString(",")

    fun infoOptions(p: DownloadPreferences): List<String> = Options().apply {
        add("--flat-playlist", "--dump-single-json", "-R", "1", "--socket-timeout", "15")
        add(if (p.downloadPlaylist) "--yes-playlist" else "--no-playlist")
        if (p.extractAudio) add("-x")
        addSorter(if (p.extractAudio) audioSorter(p) else fullSorter(p))
        addNetwork(p)
    }.list

    suspend fun fetchInfo(url: String, p: DownloadPreferences): YoutubeDLInfo {
        val out = YtDlp.execute(infoOptions(p), url)
        val line = out.lineSequence().firstOrNull { it.startsWith("{") }
            ?: throw YtDlpException(str("fetch_info_error_msg"))
        val playlist = json.decodeFromString<PlaylistResult>(line)
        return if (playlist.type == "playlist") playlist else json.decodeFromString<VideoInfo>(line)
    }

    private fun Options.addSubtitles(p: DownloadPreferences, audio: Boolean) {
        if (!p.downloadSubtitle) return
        if (p.autoSubtitle) add("--write-auto-subs", "--extractor-args", "youtube:skip=translated_subs")
        if (p.subtitleLanguage.isNotEmpty()) add("--sub-langs", p.subtitleLanguage)
        if (!audio && p.embedSubtitle) {
            add("--embed-subs")
            if (p.keepSubtitle) add("--write-subs")
        } else add("--write-subs")
        when (p.convertSubtitle) {
            CONVERT_ASS -> add("--convert-subs", "ass")
            CONVERT_SRT -> add("--convert-subs", "srt")
            CONVERT_VTT -> add("--convert-subs", "vtt")
            CONVERT_LRC -> add("--convert-subs", "lrc")
        }
    }

    private fun Options.addVideo(p: DownloadPreferences) {
        add("--add-metadata", "--no-embed-info-json")
        if (p.formatIdString.isNotEmpty()) {
            add("-f", p.formatIdString)
            if (p.mergeAudioStream) add("--audio-multistreams")
        } else addSorter(fullSorter(p))
        addSubtitles(p, audio = false)
        if (p.mergeToMkv) add("--remux-video", "mkv", "--merge-output-format", "mkv")
        if (p.embedThumbnail) add("--embed-thumbnail")
        add("--embed-chapters")
    }

    private fun Options.addAudio(p: DownloadPreferences, playlist: Boolean) {
        add("-x")
        addSubtitles(p, audio = true)
        if (p.formatIdString.isNotEmpty()) {
            add("-f", p.formatIdString)
            if (p.mergeAudioStream) add("--audio-multistreams")
        } else if (p.convertAudio) {
            add("--audio-format", if (p.audioConvertFormat == CONVERT_M4A) "m4a" else "mp3")
        } else addSorter(audioSorter(p))
        if (p.embedMetadata) {
            add("--embed-metadata", "--embed-thumbnail", "--convert-thumbnails", "jpg")
            if (p.cropArtwork) add("--ppa", CROP_ARTWORK)
        }
        add("--parse-metadata", "%(release_year,upload_date)s:%(meta_date)s")
        if (playlist) {
            add("--parse-metadata", "%(album,playlist,title)s:%(meta_album)s")
            add("--parse-metadata", "%(track_number,playlist_index)d:%(meta_track)s")
        } else add("--parse-metadata", "%(album,title)s:%(meta_album)s")
    }

    /** [playlistItem] is the 1-based position in the playlist, or 0 for a single video. */
    fun downloadOptions(p: DownloadPreferences, playlistItem: Int = 0): List<String> = Options().apply {
        add("--no-mtime", "--newline", "--no-quiet", "--progress", "--no-simulate")
        add(
            "--progress-template",
            "download:$PROGRESS_MARK%(progress.downloaded_bytes)s|%(progress.total_bytes)s|" +
                "%(progress.total_bytes_estimate)s|%(progress.speed)s|%(progress.eta)s"
        )
        add(
            "--print",
            "before_dl:$INFO_MARK%(.{id,title,uploader,channel,uploader_id,thumbnail,duration," +
                "extractor_key,webpage_url,original_url,filesize,filesize_approx})j"
        )
        add("--print", "after_move:$FILE_MARK%(filepath)s")
        addNetwork(p)
        if (p.useDownloadArchive) add("--download-archive", AppDirs.archive.absolutePath)
        if (p.rateLimit && p.maxDownloadRate.isNumberInRange(1..1_000_000)) add("-r", "${p.maxDownloadRate}K")
        if (playlistItem > 0) add("--yes-playlist", "--playlist-items", playlistItem) else add("--no-playlist")
        if (p.concurrentFragments > 1) add("--concurrent-fragments", p.concurrentFragments)
        if (p.extractAudio) addAudio(p, playlistItem > 0) else addVideo(p)
        if (p.sponsorBlock) add("--sponsorblock-remove", p.sponsorBlockCategory.ifBlank { "default" })
        if (p.createThumbnail) add("--write-thumbnail", "--convert-thumbnails", "png")
        if (p.newTitle.isNotEmpty()) {
            // The replacement is a regex template, so a literal backslash has to be doubled.
            add("--replace-in-metadata", "title", "^.+$", p.newTitle.replace("\\", "\\\\"))
        }
        add("-P", if (p.extractAudio) p.audioDirectory else p.videoDirectory)
        add("-P", "temp:" + AppDirs.temp.absolutePath)
        val folder = buildString {
            if (p.subdirectoryExtractor) append("%(extractor_key)s/")
            if (playlistItem > 0 && p.subdirectoryPlaylistTitle) append("%(playlist)s/")
        }
        add("-o", folder + p.outputTemplate.ifBlank { OUTPUT_TEMPLATE_ID })
    }.list
}
