package com.junkfood.seal

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.junkfood.seal.util.AppDirs
import com.junkfood.seal.util.DownloadUtil
import com.junkfood.seal.util.DownloadUtil.DownloadPreferences
import com.junkfood.seal.util.VideoInfo
import com.junkfood.seal.util.YtDlp
import com.junkfood.seal.util.str
import com.junkfood.seal.util.toDurationText
import com.junkfood.seal.util.toFileSizeText
import com.junkfood.seal.util.toHttpsUrl
import com.junkfood.seal.util.writeAtomically
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID
import kotlin.math.roundToInt

@Serializable
data class HistoryItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val author: String,
    val url: String,
    val thumbnail: String,
    val path: String,
    val extractor: String,
    val audio: Boolean,
    val time: Long = System.currentTimeMillis(),
)

/** Replaces the Room database. */
object History {
    private val file = File(AppDirs.data, "history.json")
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }
    val items = mutableStateListOf<HistoryItem>()

    init {
        if (file.exists()) runCatching {
            items += json.decodeFromString<List<HistoryItem>>(file.readText())
        }.onFailure {
            runCatching { file.copyTo(File(file.parentFile, "history.bad.json"), overwrite = true) }
        }
    }

    @Synchronized
    fun add(item: HistoryItem) {
        items.removeAll { it.path == item.path }
        items.add(0, item)
        save()
    }

    @Synchronized
    fun remove(item: HistoryItem) {
        items.remove(item)
        save()
    }

    private fun save() = file.writeAtomically(json.encodeToString(items.toList()))
}

enum class Status(val key: String) {
    Enqueued("status_enqueued"),
    Downloading("status_downloading"),
    Completed("status_completed"),
    Canceled("status_canceled"),
    Error("status_error");

    val isActive get() = this == Enqueued || this == Downloading
}

class DownloadTask(
    val url: String,
    val preferences: DownloadPreferences,
    val playlistItem: Int = 0,
    title: String = "",
    author: String = "",
    thumbnail: String = "",
    duration: Int = 0,
    size: Double = 0.0,
) {
    val id: String = UUID.randomUUID().toString()
    var title by mutableStateOf(title)
    var author by mutableStateOf(author)
    var thumbnail by mutableStateOf(thumbnail)
    var duration by mutableStateOf(duration)
    var size by mutableStateOf(size)
    var status by mutableStateOf(Status.Enqueued)

    /** 0..1, or negative when the amount of remaining work is unknown. */
    var progress by mutableStateOf(-1f)
    var detail by mutableStateOf("")
    var error by mutableStateOf("")
    var files by mutableStateOf(emptyList<String>())
    internal var info = VideoInfo()
    internal var job: Job? = null
}

object Downloader {
    private const val MAX_PARALLEL = 2

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val slots = Semaphore(MAX_PARALLEL)
    val tasks = mutableStateListOf<DownloadTask>()

    /** Emits each task as it completes or fails, for Windows notifications. */
    val finished = MutableSharedFlow<DownloadTask>(extraBufferCapacity = 16)

    fun enqueue(task: DownloadTask) {
        tasks.add(0, task)
        start(task)
    }

    fun enqueueVideo(info: VideoInfo, url: String, preferences: DownloadPreferences) = enqueue(
        DownloadTask(
            url = info.webpageUrl ?: url,
            // Seal treats a source without a video stream as audio even in video mode.
            preferences = if (info.vcodec == "none") preferences.copy(extractAudio = true) else preferences,
            title = preferences.newTitle.ifEmpty { info.title },
            author = info.uploader ?: info.channel ?: info.uploaderId ?: "",
            thumbnail = info.thumbnail.toHttpsUrl(),
            duration = info.duration?.roundToInt() ?: 0,
            size = info.fileSize ?: info.fileSizeApprox ?: 0.0,
        )
    )

    fun retry(task: DownloadTask) {
        if (!task.status.isActive) start(task)
    }

    fun cancel(task: DownloadTask) {
        task.job?.cancel()
    }

    fun remove(task: DownloadTask) {
        cancel(task)
        tasks.remove(task)
    }

    private fun start(task: DownloadTask) {
        task.status = Status.Enqueued
        task.error = ""
        task.detail = ""
        task.files = emptyList()
        task.progress = -1f
        task.job = scope.launch {
            try {
                slots.withPermit { download(task) }
                finished.tryEmit(task)
            } catch (e: CancellationException) {
                task.status = Status.Canceled
                throw e
            } catch (e: Exception) {
                task.error = e.message ?: str("unknown_error")
                task.status = Status.Error
                finished.tryEmit(task)
            }
        }
    }

    private suspend fun download(task: DownloadTask) {
        task.status = Status.Downloading
        YtDlp.execute(DownloadUtil.downloadOptions(task.preferences, task.playlistItem), task.url) {
            onLine(task, it)
        }
        // yt-dlp exits normally without writing a file when the archive already lists the video.
        if (task.files.isEmpty()) {
            error(if (task.preferences.useDownloadArchive) str("download_archive_error") else str("download_error_msg"))
        }
        task.progress = 1f
        task.detail = ""
        task.status = Status.Completed
        if (!task.preferences.privateMode) task.files.forEach { path ->
            History.add(
                HistoryItem(
                    title = task.title.ifEmpty { File(path).nameWithoutExtension },
                    author = task.author,
                    url = task.info.webpageUrl ?: task.url,
                    thumbnail = task.thumbnail,
                    path = path,
                    extractor = task.info.extractorKey,
                    audio = task.preferences.extractAudio,
                )
            )
        }
    }

    internal fun onLine(task: DownloadTask, line: String) {
        when {
            line.startsWith(DownloadUtil.PROGRESS_MARK) ->
                onProgress(task, line.removePrefix(DownloadUtil.PROGRESS_MARK).split("|"))

            line.startsWith(DownloadUtil.INFO_MARK) -> runCatching {
                DownloadUtil.json.decodeFromString<VideoInfo>(line.removePrefix(DownloadUtil.INFO_MARK))
            }.onSuccess { info ->
                task.info = info
                task.title = info.title.ifEmpty { task.title }
                task.author = info.uploader ?: info.channel ?: info.uploaderId ?: task.author
                info.thumbnail?.let { task.thumbnail = it.toHttpsUrl() }
                info.duration?.let { task.duration = it.roundToInt() }
                (info.fileSize ?: info.fileSizeApprox)?.let { task.size = it }
            }

            line.startsWith(DownloadUtil.FILE_MARK) ->
                task.files += line.removePrefix(DownloadUtil.FILE_MARK)

            line.isNotBlank() -> {
                // Merging and converting report no percentage.
                if (POST_PROCESSING.any(line::startsWith)) task.progress = -1f
                task.detail = line
            }
        }
    }

    private val POST_PROCESSING = listOf(
        "[Merger]", "[ExtractAudio]", "[VideoRemuxer]", "[EmbedThumbnail]", "[Metadata]",
        "[ModifyChapters]", "[EmbedSubtitle]", "[SubtitlesConvertor]", "[ThumbnailsConvertor]"
    )

    private fun onProgress(task: DownloadTask, fields: List<String>) {
        fun number(i: Int) = fields.getOrNull(i)?.toDoubleOrNull()
        val done = number(0) ?: return
        val total = number(1) ?: number(2)
        task.progress = if (total != null && total > 0) (done / total).toFloat().coerceIn(0f, 1f) else -1f
        task.detail = listOfNotNull(
            if (total != null) "${done.toFileSizeText()} / ${total.toFileSizeText()}" else done.toFileSizeText(),
            number(3)?.let { "${it.toFileSizeText()}/s" },
            number(4)?.let { it.roundToInt().toDurationText() },
        ).joinToString("  ·  ")
    }
}
