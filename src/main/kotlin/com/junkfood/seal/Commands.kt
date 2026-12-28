package com.junkfood.seal

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.junkfood.seal.util.AppDirs
import com.junkfood.seal.util.COMMAND_DIRECTORY
import com.junkfood.seal.util.DownloadUtil
import com.junkfood.seal.util.DownloadUtil.DownloadPreferences
import com.junkfood.seal.util.Prefs
import com.junkfood.seal.util.TEMPLATE_ID
import com.junkfood.seal.util.YtDlp
import com.junkfood.seal.util.str
import com.junkfood.seal.util.writeAtomically
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files
import java.util.UUID

@Serializable
data class CommandTemplate(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val template: String,
)

class TemplateStore(private val file: File) {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }
    val items = mutableStateListOf<CommandTemplate>()

    init {
        if (file.exists()) runCatching {
            items += json.decodeFromString<List<CommandTemplate>>(file.readText())
        }.onFailure {
            runCatching { file.copyTo(File(file.parentFile, "templates.bad.json"), overwrite = true) }
        } else {
            // The same example that Seal creates on first use.
            items += CommandTemplate(name = str("custom_command_template"), template = "--no-mtime -S \"ext\"")
        }
    }

    /** Adds [template], or replaces the saved one with the same id. */
    @Synchronized
    fun save(template: CommandTemplate) {
        val index = items.indexOfFirst { it.id == template.id }
        if (index >= 0) items[index] = template else items += template
        write()
    }

    @Synchronized
    fun remove(template: CommandTemplate) {
        items.removeAll { it.id == template.id }
        write()
    }

    private fun write() = file.writeAtomically(json.encodeToString(items.toList()))
}

class CommandTask(val template: CommandTemplate, val urls: List<String>) {
    val id: String = UUID.randomUUID().toString()
    var status by mutableStateOf(Status.Enqueued)

    /** 0..1, or negative when unknown. */
    var progress by mutableStateOf(-1f)
    val log = mutableStateListOf<String>()
    internal var job: Job? = null

    /** yt-dlp's two output streams arrive on different threads. */
    @Synchronized
    fun append(line: String) {
        if (line.isBlank()) return
        val percent = PERCENT.find(line)
        // Progress is reported many times a second, so it updates one line instead of flooding the log.
        if (percent != null && log.lastOrNull()?.let(PERCENT::containsMatchIn) == true) log[log.lastIndex] = line
        else log += line
        if (log.size > MAX_LINES) log.removeRange(0, MAX_LINES / 10)
        if (percent != null) progress = (percent.groupValues[1].toFloat() / 100f).coerceIn(0f, 1f)
    }

    @Synchronized
    internal fun reset() {
        log.clear()
        progress = -1f
        status = Status.Downloading
    }

    private companion object {
        const val MAX_LINES = 5000
        val PERCENT = Regex("^\\[download]\\s+(\\d+(?:\\.\\d+)?)% of")
    }
}

/** Runs the user's own yt-dlp templates, ported from Seal's executeCommandInBackground. */
object Commands {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val templates by lazy { TemplateStore(File(AppDirs.data, "templates.json")) }
    val tasks = mutableStateListOf<CommandTask>()
    val finished = MutableSharedFlow<CommandTask>(extraBufferCapacity = 16)

    val selected: CommandTemplate?
        get() = templates.items.find { it.id == Prefs.string(TEMPLATE_ID) } ?: templates.items.firstOrNull()

    /** Like Seal, accepts several links separated by spaces or line breaks. */
    fun splitUrls(text: String): List<String> = text.split(Regex("\\s+")).filter { it.isNotBlank() }

    fun start(template: CommandTemplate, urls: List<String>): CommandTask =
        CommandTask(template, urls).also { tasks.add(0, it); launch(it) }

    fun restart(task: CommandTask) {
        if (!task.status.isActive) launch(task)
    }

    fun cancel(task: CommandTask) {
        task.job?.cancel()
    }

    fun remove(task: CommandTask) {
        cancel(task)
        tasks.remove(task)
    }

    private fun launch(task: CommandTask) {
        task.reset()
        task.job = scope.launch {
            try {
                val folder = File(Prefs.string(COMMAND_DIRECTORY))
                // Unlike mkdirs, this succeeds when another command creates the folder at the same moment.
                Files.createDirectories(folder.toPath())
                YtDlp.executeTemplate(
                    DownloadUtil.commandOptions(DownloadPreferences(), folder.path),
                    task.template.template, task.urls, folder, task::append
                )
                task.progress = 1f
                task.status = Status.Completed
                finished.tryEmit(task)
            } catch (e: CancellationException) {
                task.status = Status.Canceled
                throw e
            } catch (e: Exception) {
                // yt-dlp's own errors are already in the log. Anything else needs adding.
                val message = e.message ?: str("unknown_error")
                if (message.lines().first() !in task.log) message.lines().forEach(task::append)
                task.status = Status.Error
                finished.tryEmit(task)
            }
        }
    }
}
