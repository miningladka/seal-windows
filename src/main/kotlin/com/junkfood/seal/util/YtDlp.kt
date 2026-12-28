package com.junkfood.seal.util

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap

class YtDlpException(message: String) : Exception(message)

/** Replaces the youtubedl-android library: runs the official yt-dlp.exe as a child process. */
object YtDlp {
    private val running = ConcurrentHashMap.newKeySet<Process>()

    private val bundled: File? =
        System.getProperty("compose.application.resources.dir")?.let(::File)?.takeIf { it.isDirectory }

    private fun find(exe: String): File? {
        val dirs = listOfNotNull(System.getenv("SEAL_TOOLS_DIR")?.let(::File), bundled) +
            (System.getenv("PATH") ?: "").split(File.pathSeparator).filter { it.isNotBlank() }
                .map { File(it.trim('"')) }
        return dirs.map { File(it, exe) }.firstOrNull { it.isFile }
    }

    val executable: File? by lazy { find("yt-dlp.exe") }
    val deno: File? by lazy { find("deno.exe") }
    val ffmpeg: File? by lazy { find("ffmpeg.exe") }

    init {
        Runtime.getRuntime().addShutdownHook(Thread { running.forEach(::kill) })
    }

    /** Quotes one value for yt-dlp's config parser, which follows POSIX shell rules. */
    fun quote(value: String): String =
        "'" + value.replace("\r", "").replace("\n", " ").replace("'", "'\"'\"'") + "'"

    /**
     * Options go through a config file rather than the command line. Windows command-line quoting
     * would mangle values containing quotes, such as custom titles.
     */
    suspend fun execute(
        options: List<String>,
        url: String,
        onLine: (String) -> Unit = {},
    ): String = withConfig(options, "", listOf(url), AppDirs.temp, onLine)

    /** Runs a user-written template, which uses the same syntax as a yt-dlp config file. */
    suspend fun executeTemplate(
        options: List<String>, template: String, urls: List<String>, workDir: File, onLine: (String) -> Unit,
    ): String = withConfig(options, template, urls, workDir, onLine)

    private suspend fun withConfig(
        options: List<String>, template: String, urls: List<String>, workDir: File, onLine: (String) -> Unit,
    ): String {
        val config = withContext(Dispatchers.IO) {
            File.createTempFile("run", ".conf", AppDirs.temp).apply {
                writeText("# coding: utf-8\n" + (commonOptions() + options).joinToString("\n", transform = ::quote) + "\n" + template + "\n")
            }
        }
        try {
            return run(
                listOf("--ignore-config", "--config-locations", config.absolutePath, "--") + urls, workDir, onLine
            )
        } finally {
            config.delete()
        }
    }

    private fun commonOptions(): List<String> = buildList {
        add("--encoding"); add("utf-8")
        add("--color"); add("never")
        ffmpeg?.let { add("--ffmpeg-location"); add(it.parentFile.absolutePath) }
        deno?.let { add("--js-runtimes"); add("deno:${it.absolutePath}") }
    }

    /** Runs yt-dlp and returns stdout. Cancelling the coroutine kills the whole process tree. */
    suspend fun run(args: List<String>, workDir: File = AppDirs.temp, onLine: (String) -> Unit = {}): String = coroutineScope {
        val exe = executable ?: throw YtDlpException("yt-dlp.exe was not found next to Seal or on PATH.")
        val process = withContext(Dispatchers.IO) {
            ProcessBuilder(listOf(exe.absolutePath) + args).directory(workDir).start()
        }
        running += process
        val killer = launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                awaitCancellation()
            } finally {
                kill(process)
            }
        }
        try {
            withContext(Dispatchers.IO) {
                process.outputStream.close()
                val errors = async {
                    val lines = ArrayDeque<String>()
                    process.errorStream.bufferedReader(Charsets.UTF_8).forEachLine {
                        lines.addLast(it)
                        if (lines.size > 200) lines.removeFirst()
                        onLine(it)
                    }
                    lines.toList()
                }
                val out = StringBuilder()
                process.inputStream.bufferedReader(Charsets.UTF_8).forEachLine {
                    out.appendLine(it)
                    onLine(it)
                }
                val code = process.waitFor()
                val stderr = errors.await()
                if (code != 0) {
                    val report = stderr.filter { it.startsWith("ERROR") }.ifEmpty { stderr.takeLast(10) }
                    throw YtDlpException(report.joinToString("\n").ifBlank { "yt-dlp exited with code $code" })
                }
                out.toString()
            }
        } finally {
            killer.cancel()
            running -= process
        }
    }

    /** yt-dlp.exe runs itself again as a child and also starts ffmpeg, so descendants must go too. */
    private fun kill(process: Process) {
        if (!process.isAlive) return
        val children = process.descendants().toList()
        process.destroyForcibly()
        children.forEach { it.destroyForcibly() }
    }
}
