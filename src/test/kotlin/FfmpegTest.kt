import com.junkfood.seal.*
import com.junkfood.seal.util.*
import com.junkfood.seal.util.DownloadUtil.DownloadPreferences
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.*
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.Executors
import kotlin.test.*

/**
 * Checks that the bundled FFmpeg build can do every job Seal gives it. A page on this PC offers separate
 * picture and sound, a WebP thumbnail and subtitles, as video sites do, so no internet is needed.
 */
class FfmpegTest {
    private val tools = File("bundled/windows").absoluteFile
    private val site = File(AppDirs.data, "ffmpeg-site").apply { deleteRecursively(); mkdirs() }
    private val out = File(AppDirs.data, "ffmpeg-out").apply { deleteRecursively(); mkdirs() }

    private fun tool(exe: String, vararg args: String): String {
        val process = ProcessBuilder(File(tools, exe).path, *args).directory(site).redirectErrorStream(true).start()
        val text = process.inputStream.bufferedReader().readText()
        check(process.waitFor() == 0) { "$exe failed: $text" }
        return text.trim()
    }

    private fun streams(file: String) =
        tool("ffprobe.exe", "-v", "error", "-show_entries", "stream=codec_type,codec_name", "-of", "csv=p=0", file)
            .lines().map { it.trim().trim(',') }.also { println("${File(file).name}: $it") }

    private fun makeSite() {
        val hls = arrayOf("-f", "hls", "-hls_time", "2", "-hls_list_size", "0")
        tool("ffmpeg.exe", "-v", "error", "-f", "lavfi", "-i", "testsrc=size=320x180:rate=25:duration=6", "-c:v", "libx264", "-pix_fmt", "yuv420p", *hls, "video.m3u8")
        tool("ffmpeg.exe", "-v", "error", "-f", "lavfi", "-i", "sine=frequency=440:duration=6", "-c:a", "aac", *hls, "audio.m3u8")
        File(site, "master.m3u8").writeText(
            """
            #EXTM3U
            #EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="a",NAME="English",DEFAULT=YES,URI="audio.m3u8"
            #EXT-X-STREAM-INF:BANDWIDTH=300000,RESOLUTION=320x180,CODECS="avc1.64000d,mp4a.40.2",AUDIO="a"
            video.m3u8
            """.trimIndent() + "\n"
        )
        File(site, "en.vtt").writeText("WEBVTT\n\n00:00:00.500 --> 00:00:03.000\nHello from Seal\n")
        File("src/main/resources/sample.webp").copyTo(File(site, "poster.webp"))
        File(site, "index.html").writeText(
            """<!DOCTYPE html><html><head><title>Local video</title></head><body><video poster="/poster.webp">
            <source src="/master.m3u8" type="application/x-mpegURL"><track kind="subtitles" srclang="en" src="/en.vtt"></video></body></html>"""
        )
    }

    @Test fun bundledFfmpegDoesEveryJob() = runBlocking {
        assertEquals(tools, YtDlp.ffmpeg?.parentFile?.absoluteFile, "Seal must prefer its own FFmpeg over one on PATH")
        makeSite()
        val types = mapOf("html" to "text/html", "m3u8" to "application/vnd.apple.mpegurl", "ts" to "video/mp2t", "vtt" to "text/vtt", "webp" to "image/webp")
        val pool = Executors.newFixedThreadPool(8)
        val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
        server.executor = pool
        server.createContext("/") { exchange ->
            exchange.use {
                val file = File(site, it.requestURI.path.trim('/').ifEmpty { "index.html" })
                if (!file.isFile) it.sendResponseHeaders(404, -1) else {
                    it.responseHeaders.add("Content-Type", types.getValue(file.extension))
                    if (it.requestMethod == "HEAD") it.sendResponseHeaders(200, -1) else {
                        it.sendResponseHeaders(200, file.length())
                        file.inputStream().use { input -> input.copyTo(it.responseBody) }
                    }
                }
            }
        }
        server.start()
        try {
            val url = "http://127.0.0.1:${server.address.port}/index.html"
            fun prefs(name: String) = DownloadPreferences(
                videoDirectory = out.path, audioDirectory = out.path, outputTemplate = "$name.%(ext)s", privateMode = true, embedThumbnail = true,
            )
            val video = DownloadTask(url, prefs("video"))
            val subtitled = DownloadTask(url, prefs("subtitled").copy(downloadSubtitle = true, embedSubtitle = true, subtitleLanguage = "en", convertSubtitle = CONVERT_SRT))
            val mp3 = DownloadTask(url, prefs("mp3").copy(extractAudio = true, convertAudio = true, audioConvertFormat = CONVERT_MP3, embedMetadata = true, cropArtwork = true))
            val m4a = DownloadTask(url, prefs("m4a").copy(extractAudio = true, convertAudio = true, audioConvertFormat = CONVERT_M4A, embedMetadata = true))
            val tasks = listOf(video, subtitled, mp3, m4a)
            tasks.forEach(Downloader::enqueue)
            withTimeout(80_000) { while (tasks.any { it.status.isActive }) delay(50) }
            tasks.forEach { assertEquals(Status.Completed, it.status, it.error) }

            fun result(task: DownloadTask) = streams(task.files.single())
            result(video).let {
                assertContains(it, "h264,video"); assertContains(it, "aac,audio")
                assertTrue(it.count { s -> s.endsWith("video") } == 2, "thumbnail embedded")
            }
            assertEquals("mkv", File(subtitled.files.single()).extension)
            result(subtitled).let {
                assertContains(it, "h264,video"); assertContains(it, "aac,audio")
                assertTrue(it.any { s -> s.endsWith("subtitle") }, "subtitles embedded")
            }
            assertEquals(listOf("mp3,audio", "mjpeg,video"), result(mp3))
            assertEquals("m4a", File(m4a.files.single()).extension)
            result(m4a).let { assertContains(it, "aac,audio"); assertEquals(2, it.size, "cover embedded") }
        } finally {
            server.stop(0)
            pool.shutdownNow()
        }
    }
}
