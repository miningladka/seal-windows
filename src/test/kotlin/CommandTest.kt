import com.junkfood.seal.*
import com.junkfood.seal.util.*
import com.junkfood.seal.util.DownloadUtil.DownloadPreferences
import kotlinx.coroutines.*
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.*

class CommandTest {
    @Test fun templatesSurviveRestart() {
        val dir = createTempDirectory().toFile()
        try {
            val file = File(dir, "templates.json")
            val store = TemplateStore(file)
            assertEquals(1, store.items.size)
            val mine = CommandTemplate(name = "Mine", template = "-x\n--audio-format \"mp3\"")
            store.save(mine)
            store.save(mine.copy(name = "Renamed"))
            store.remove(store.items.first())
            assertEquals(listOf(mine.copy(name = "Renamed")), TemplateStore(file).items.toList())
            store.remove(store.items.first())
            assertTrue(TemplateStore(file).items.isEmpty(), "the example must not come back after being deleted")
        } finally { dir.deleteRecursively() }
    }

    @Test fun progressReplacesOneLogLine() {
        val task = CommandTask(CommandTemplate(name = "t", template = ""), listOf("u"))
        listOf(
            "[info] start", "[download]   1.0% of 4.00MiB at 1MiB/s ETA 00:04", "[download]  50.0% of 4.00MiB at 1MiB/s ETA 00:02",
            "", "[download] Destination: 100% real.mp4", "[download] 100% of 4.00MiB in 00:04"
        ).forEach(task::append)
        assertEquals(4, task.log.size, task.log.toList().toString())
        assertEquals(1f, task.progress)
    }

    @Test fun splitsLinks() = assertEquals(listOf("https://a.b/1", "https://a.b/2"), Commands.splitUrls(" https://a.b/1\n https://a.b/2 "))
}

/** Runs real templates. Set SEAL_LIVE=1. */
@EnabledIfEnvironmentVariable(named = "SEAL_LIVE", matches = "1")
class CommandLiveTest {
    private val url = "https://media.w3.org/2010/05/sintel/trailer.mp4"
    private val dir = File(AppDirs.data, "Commands ü").apply { deleteRecursively(); mkdirs() }

    private suspend fun run(template: String, vararg urls: String): CommandTask {
        val task = Commands.start(CommandTemplate(name = "test", template = template), urls.toList())
        withTimeout(60_000) { while (task.status.isActive) delay(50) }
        return task
    }

    @Test fun runsTemplates() = runBlocking {
        // The folder is passed as -P in the template because Prefs is shared with the other test JVMs.
        val path = dir.path.replace("\\", "/")
        val good = async(Dispatchers.Default) {
            run("# my comment\n-P \"$path\"\n--no-mtime -x --audio-format mp3\n-o \"it's ünï.%(ext)s\"", url)
        }
        val badOption = async(Dispatchers.Default) { run("--not-a-real-option", url) }
        val badQuote = async(Dispatchers.Default) { run("-o \"unclosed", url) }

        assertEquals(Status.Completed, good.await().status, good.await().log.joinToString("\n"))
        assertTrue(File(dir, "it's ünï.mp3").length() > 100_000, dir.list()!!.toList().toString())
        assertTrue(good.await().log.any { it.startsWith("[ExtractAudio]") })
        for (bad in listOf(badOption.await(), badQuote.await())) {
            println("${bad.status}: ${bad.log.toList()}")
            assertEquals(Status.Error, bad.status)
            assertTrue(bad.log.isNotEmpty())
        }

        val slow = Commands.start(CommandTemplate(name = "slow", template = "-P \"$path\" -r 50K -o slow.%(ext)s"), listOf(url))
        withTimeout(40_000) { while (slow.progress <= 0f) delay(50) }
        Commands.cancel(slow)
        withTimeout(5_000) { while (slow.status.isActive) delay(50) }
        assertEquals(Status.Canceled, slow.status)
        assertFalse(File(dir, "slow.mp4").exists())
    }

}
