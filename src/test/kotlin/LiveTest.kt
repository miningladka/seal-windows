import com.junkfood.seal.*
import com.junkfood.seal.util.*
import com.junkfood.seal.util.DownloadUtil.DownloadPreferences
import kotlinx.coroutines.*
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable
import java.io.File
import kotlin.test.*

/** Real downloads of openly licensed files. Run with SEAL_LIVE=1. */
@EnabledIfEnvironmentVariable(named = "SEAL_LIVE", matches = "1")
class LiveTest {
    private val dir = File(AppDirs.data, "Größe test 日本").apply { deleteRecursively(); mkdirs() }
    private val trailer = "https://media.w3.org/2010/05/sintel/trailer.mp4"
    private fun prefs() = DownloadPreferences(videoDirectory = dir.path, audioDirectory = dir.path)

    private suspend fun finish(task: DownloadTask) = withTimeout(80_000) {
        while (task.status.isActive) delay(50)
        println("${task.status} ${task.title} ${task.error} ${task.files}")
    }

    @Test fun downloads() = runBlocking {
        val info = DownloadUtil.fetchInfo(trailer, prefs()) as VideoInfo
        val title = "It's a \"quoted\" title \\ ünï"
        Downloader.enqueueVideo(info, trailer, prefs().copy(newTitle = title))
        val video = Downloader.tasks.first()
        val audio = DownloadTask(trailer, prefs().copy(extractAudio = true, convertAudio = true, audioConvertFormat = CONVERT_MP3))
        val bad = DownloadTask("https://media.w3.org/does-not-exist.mp4", prefs())
        Downloader.enqueue(audio)
        Downloader.enqueue(bad)
        listOf(video, audio, bad).map { launch { finish(it) } }.joinAll()

        assertEquals(Status.Completed, video.status)
        assertEquals(title, video.title)
        assertTrue(File(video.files.single()).length() > 1_000_000)
        assertEquals(Status.Completed, audio.status)
        assertEquals("mp3", File(audio.files.single()).extension)
        assertTrue(File(audio.files.single()).length() > 100_000)
        assertEquals(Status.Error, bad.status)
        assertTrue("404" in bad.error, bad.error)
        assertTrue(History.items.map { it.path }.containsAll(video.files + audio.files))

        // Cancelling must stop the whole process tree, not just the launcher.
        val slow = DownloadTask(trailer, prefs().copy(rateLimit = true, maxDownloadRate = "50", outputTemplate = "slow.%(ext)s"))
        Downloader.enqueue(slow)
        withTimeout(40_000) { while (slow.progress <= 0f) delay(50) }
        fun children() = ProcessHandle.current().descendants().filter { it.info().command().orElse("").endsWith("yt-dlp.exe") }.count()
        assertTrue(children() > 0)
        Downloader.cancel(slow)
        withTimeout(5_000) { while (slow.status.isActive || children() > 0) delay(50) }
        assertEquals(Status.Canceled, slow.status)
        assertFalse(File(dir, "slow.mp4").exists())
    }
}