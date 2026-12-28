package com.junkfood.seal

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Notification
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberTrayState
import androidx.compose.ui.window.rememberWindowState
import com.junkfood.seal.ui.App
import com.junkfood.seal.ui.AppState
import com.junkfood.seal.util.NOTIFICATION
import com.junkfood.seal.util.PORTRAIT
import com.junkfood.seal.util.Prefs
import com.junkfood.seal.util.UI_SCALE
import com.junkfood.seal.util.str
import java.awt.Dimension
import java.awt.Toolkit
import javax.imageio.ImageIO

const val APP_VERSION = "1.13.1"

private val WIDE_SIZE = DpSize(1040.dp, 760.dp)
private val PHONE_SIZE = DpSize(428.dp, 900.dp)

private val icon by lazy {
    BitmapPainter(ImageIO.read(Downloader::class.java.getResource("/icon.png")).toComposeImageBitmap())
}

fun main() = application {
    val scope = rememberCoroutineScope()
    val state = remember { AppState(scope) }
    val tray = rememberTrayState()
    var focused by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        Downloader.finished.collect { task ->
            if (!focused && Prefs.bool(NOTIFICATION)) {
                val failed = task.status == Status.Error
                tray.sendNotification(
                    Notification(
                        str(if (failed) "download_error_msg" else "download_success_msg"), task.title,
                        if (failed) Notification.Type.Error else Notification.Type.Info
                    )
                )
            }
        }
    }
    LaunchedEffect(Unit) {
        Commands.finished.collect { task ->
            if (!focused && Prefs.bool(NOTIFICATION)) {
                val failed = task.status == Status.Error
                tray.sendNotification(
                    Notification(
                        task.template.name, str(task.status.key),
                        if (failed) Notification.Type.Error else Notification.Type.Info
                    )
                )
            }
        }
    }
    Tray(icon, tray, tooltip = "Seal")
    val portrait = Prefs.bool(PORTRAIT)
    val scale = Prefs.int(UI_SCALE)
    val windowState = rememberWindowState(size = if (portrait) PHONE_SIZE else WIDE_SIZE, position = WindowPosition(Alignment.Center))
    var wideSize by remember { mutableStateOf(WIDE_SIZE) }
    var opened by remember { mutableStateOf(false) }
    Window(::exitApplication, windowState, title = "Seal", icon = icon) {
        // The phone window grows with the GUI scale. The wide window keeps the size the user gave it.
        LaunchedEffect(portrait, if (portrait) scale else 0) {
            if (portrait && windowState.size.width > windowState.size.height) wideSize = windowState.size
            windowState.placement = WindowPlacement.Floating
            // Fit the new shape inside the screen that the window is on, clear of the taskbar.
            val screen = window.graphicsConfiguration.bounds
            val edge = Toolkit.getDefaultToolkit().getScreenInsets(window.graphicsConfiguration)
            val target = if (portrait) PHONE_SIZE * (scale / 100f) else wideSize
            val width = minOf(target.width.value.toInt(), screen.width - edge.left - edge.right)
            val height = minOf(target.height.value.toInt(), screen.height - edge.top - edge.bottom)
            // Raising the minimum size resizes the window by itself, so the old limit goes first and the new one last.
            window.minimumSize = null
            if (opened) window.setBounds(
                window.x.coerceIn(screen.x + edge.left, screen.x + screen.width - edge.right - width),
                window.y.coerceIn(screen.y + edge.top, screen.y + screen.height - edge.bottom - height),
                width, height
            ) else windowState.size = DpSize(width.dp, height.dp)
            window.minimumSize = if (portrait) Dimension(360, 560) else Dimension(640, 480)
            opened = true
        }
        LaunchedEffect(Unit) {
            window.addWindowFocusListener(object : java.awt.event.WindowFocusListener {
                override fun windowGainedFocus(e: java.awt.event.WindowEvent?) { focused = true }
                override fun windowLostFocus(e: java.awt.event.WindowEvent?) { focused = false }
            })
        }
        App(state)
    }
}