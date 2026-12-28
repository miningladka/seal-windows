import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.graphics.toComposeImageBitmap
import com.junkfood.seal.*
import com.junkfood.seal.ui.*
import com.junkfood.seal.util.*
import com.junkfood.seal.util.DownloadUtil.DownloadPreferences
import kotlinx.coroutines.*
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable
import java.io.File
import kotlin.test.*

/** Uses LibriVox's public-domain recording of Aesop's Fables. */
@EnabledIfEnvironmentVariable(named = "SEAL_LIVE", matches = "1")
class PlaylistLiveTest {
    private val url = "https://archive.org/details/aesop_fables_volume_one_librivox"

    @Test fun downloadsOnePlaylistItem() = runBlocking {
        val dir = File(AppDirs.data, "playlist").apply { deleteRecursively(); mkdirs() }
        // Private mode keeps this JVM from writing the history file that LiveTest uses.
        val prefs = DownloadPreferences(videoDirectory = dir.path, audioDirectory = dir.path, extractAudio = true,
            downloadPlaylist = true, subdirectoryPlaylistTitle = true, privateMode = true)
        val list = DownloadUtil.fetchInfo(url, prefs) as PlaylistResult
        println("${list.title}: ${list.entries?.size} entries, item 2 = ${list.entries?.get(1)?.title}")
        assertTrue(list.entries!!.size > 5)
        val task = DownloadTask(url, prefs, playlistItem = 2)
        Downloader.enqueue(task)
        withTimeout(60_000) { while (task.status.isActive) delay(50) }
        println("${task.status} ${task.title} ${task.error} ${task.files}")
        assertEquals(Status.Completed, task.status)
        val file = File(task.files.single())
        assertTrue(file.length() > 50_000)
        assertNotEquals(dir, file.parentFile, "should be in a folder named after the playlist")
    }

    @Test fun loadsThumbnailOverHttps() {
        val scene = ImageComposeScene(180, 180) {
            SealTheme { Thumbnail("https://archive.org/services/img/aesop_fables_volume_one_librivox", Modifier.fillMaxSize()) }
        }
        try {
            var time = 0L
            var colours = 0
            while (colours < 50 && time < 200) {
                val map = scene.render(time * 100_000_000L).toComposeImageBitmap().toPixelMap()
                colours = (20 until 160 step 4).flatMap { x -> (20 until 160 step 4).map { y -> map[x, y] } }.toSet().size
                time++; Thread.sleep(100)
            }
            assertTrue(colours >= 50, "thumbnail never appeared, colours=$colours")
        } finally { scene.close() }
    }
}