import com.junkfood.seal.DownloadTask
import com.junkfood.seal.Downloader
import com.junkfood.seal.util.*
import com.junkfood.seal.util.DownloadUtil.DownloadPreferences
import com.junkfood.seal.ui.withFormats
import java.io.File
import kotlin.test.*

class SealTest {
    private fun List<String>.valueAfter(option: String) = this[indexOf(option) + 1]

    @Test fun everyStringKeyUsedInCodeExists() {
        val used = File("src/main/kotlin/com/junkfood/seal").walk().filter { it.extension == "kt" }
            .flatMap { Regex("str\\(\"(\\w+)\"|\"(status_\\w+)\"|group\\(\"(\\w+)\"|str\\(if \\(\\w+\\) \"(\\w+)\" else \"(\\w+)\"").findAll(it.readText()) }
            .map { m -> m.groupValues.drop(1).first { it.isNotEmpty() } }.toSet()
        assertTrue(used.size > 80, "only found ${used.size}")
        assertEquals(emptySet(), used - Strings.table.keys)
    }

    @Test fun stringsAreUnescaped() {
        assertEquals("Remove \"x\" from your download history for good?", str("delete_info_msg", "x"))
        assertFalse(str("download_notification_desc").startsWith("\""))
    }

    @Test fun findsLinksInPastedText() {
        assertEquals("https://youtu.be/abc?t=1", matchUrl("look: https://youtu.be/abc?t=1 wow"))
        assertEquals("", matchUrl("--exec calc"))
    }

    @Test fun videoOptions() {
        val o = DownloadUtil.downloadOptions(DownloadPreferences(videoResolution = 3, videoFormat = FORMAT_COMPATIBILITY))
        assertEquals("proto,vcodec:h264,ext,res:1080", o.valueAfter("-S"))
        assertTrue("--no-playlist" in o && "-x" !in o)
    }

    @Test fun audioOptions() {
        val o = DownloadUtil.downloadOptions(DownloadPreferences(extractAudio = true, convertAudio = true, audioConvertFormat = CONVERT_MP3), 4)
        assertTrue("-x" in o)
        assertEquals("mp3", o.valueAfter("--audio-format"))
        assertEquals("4", o.valueAfter("--playlist-items"))
    }

    @Test fun choosingFormatsOverridesType() {
        val a = Format(formatId = "140", vcodec = "none", acodec = "mp4a")
        val v = Format(formatId = "137", vcodec = "avc1", acodec = "none")
        val both = DownloadPreferences(extractAudio = true).withFormats(listOf(v, a), "", emptyList(), VideoInfo())
        assertEquals("137+140", both.formatIdString); assertFalse(both.extractAudio)
        assertTrue(DownloadPreferences().withFormats(listOf(a), "", emptyList(), VideoInfo()).extractAudio)
    }

    @Test fun configQuotingSurvivesQuotes() = assertEquals("'it'\"'\"'s \"x\"'", YtDlp.quote("it's \"x\""))

    @Test fun parsesProgressAndInfo() {
        val t = DownloadTask("https://e.com", DownloadPreferences())
        Downloader.onLine(t, DownloadUtil.PROGRESS_MARK + "50|100|NA|10.0|5")
        assertEquals(0.5f, t.progress)
        Downloader.onLine(t, DownloadUtil.PROGRESS_MARK + "50|NA|NA|NA|NA")
        assertEquals(-1f, t.progress)
        Downloader.onLine(t, DownloadUtil.INFO_MARK + "{\"id\":\"1\",\"title\":\"T\",\"duration\":10}")
        assertEquals("T", t.title); assertEquals(10, t.duration)
    }
}