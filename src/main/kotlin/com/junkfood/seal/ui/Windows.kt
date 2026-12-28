package com.junkfood.seal.ui

import java.awt.Desktop
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import java.io.File
import java.net.URI
import java.util.concurrent.TimeUnit
import javax.swing.JFileChooser
import javax.swing.UIManager

/** Windows shell features that stand in for Android intents, pickers and system services. */
object Windows {
    fun copy(text: String) {
        runCatching { Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(text), null) }
    }

    fun clipboardText(): String = runCatching {
        Toolkit.getDefaultToolkit().systemClipboard.getData(DataFlavor.stringFlavor) as String
    }.getOrDefault("")

    fun openUrl(url: String) {
        if (url.startsWith("https://") || url.startsWith("http://")) {
            runCatching { Desktop.getDesktop().browse(URI(url)) }
        }
    }

    /** Returns false when the file no longer exists or cannot be opened. */
    fun openFile(path: String): Boolean {
        val file = File(path)
        return file.exists() && runCatching { Desktop.getDesktop().open(file) }.isSuccess
    }

    fun showInFolder(path: String): Boolean {
        val file = File(path)
        if (!file.exists()) return false
        return runCatching { ProcessBuilder("explorer.exe", "/select,", file.absolutePath).start() }.isSuccess
    }

    fun pickFolder(current: String): String? = pick(current, JFileChooser.DIRECTORIES_ONLY)
    fun pickFile(current: String): String? = pick(current, JFileChooser.FILES_ONLY)

    private fun pick(current: String, mode: Int): String? {
        runCatching { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()) }
        val chooser = JFileChooser(File(current).takeIf { it.exists() })
        chooser.fileSelectionMode = mode
        return if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) chooser.selectedFile.absolutePath else null
    }

    /** The Windows accent colour as 0xRRGGBB. The registry stores it as 0xAABBGGRR. */
    fun accentColor(): Int? = runCatching {
        val process = ProcessBuilder(
            "reg.exe", "query", "HKCU\\Software\\Microsoft\\Windows\\DWM", "/v", "AccentColor"
        ).redirectErrorStream(true).start()
        val text = process.inputStream.bufferedReader().readText()
        process.waitFor(2, TimeUnit.SECONDS)
        val abgr = Regex("0x([0-9a-fA-F]+)").find(text)!!.groupValues[1].toLong(16).toInt()
        ((abgr and 0xFF) shl 16) or (abgr and 0xFF00) or ((abgr shr 16) and 0xFF)
    }.getOrNull()
}
