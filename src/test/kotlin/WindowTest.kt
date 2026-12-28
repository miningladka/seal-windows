import com.junkfood.seal.main
import com.junkfood.seal.util.*
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable
import java.awt.Frame
import java.awt.Rectangle
import java.awt.Toolkit
import javax.swing.SwingUtilities
import kotlin.concurrent.thread
import kotlin.math.abs
import kotlin.test.*

/** Opens the real window and switches layouts. It appears on screen, so it only runs with SEAL_WINDOW=1. */
@EnabledIfEnvironmentVariable(named = "SEAL_WINDOW", matches = "1")
class WindowTest {
    @Test fun switchesLayout() {
        Prefs.set(PORTRAIT, false)
        thread(isDaemon = true) { main() }
        fun frame() = Frame.getFrames().first { it.isShowing && it.title == "Seal" }
        val limit = System.currentTimeMillis() + 15_000
        while (Frame.getFrames().none { it.isShowing && it.title == "Seal" }) { check(System.currentTimeMillis() < limit); Thread.sleep(100) }
        Thread.sleep(1500)
        val screen = frame().graphicsConfiguration.bounds.let {
            val i = Toolkit.getDefaultToolkit().getScreenInsets(frame().graphicsConfiguration)
            Rectangle(it.x + i.left, it.y + i.top, it.width - i.left - i.right, it.height - i.top - i.bottom)
        }
        fun switch(portrait: Boolean): Rectangle {
            SwingUtilities.invokeAndWait { Prefs.set(PORTRAIT, portrait) }
            Thread.sleep(1500)
            return frame().bounds
        }
        val wide = frame().bounds
        val phone = switch(true)
        SwingUtilities.invokeAndWait { Prefs.set(UI_SCALE, 125) }
        Thread.sleep(1500)
        val bigPhone = frame().bounds
        val back = switch(false)
        SwingUtilities.invokeAndWait { Prefs.set(UI_SCALE, 150) }
        Thread.sleep(1000)
        assertEquals(back, frame().bounds, "scaling must not resize the wide window")
        SwingUtilities.invokeAndWait { Prefs.set(UI_SCALE, 100) }
        println("bigPhone=$bigPhone")
        assertEquals(535, bigPhone.width)
        println("screen=$screen\nwide=$wide\nphone=$phone\nback=$back")
        assertTrue(wide.width > wide.height && phone.height > phone.width)
        assertTrue(abs(wide.centerX - screen.centerX) < 40, "opens centred")
        for (b in listOf(wide, phone, bigPhone, back)) assertTrue(screen.contains(b), "$b is outside $screen")
        assertEquals(wide.size, back.size)
    }
}