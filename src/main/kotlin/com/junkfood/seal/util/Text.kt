package com.junkfood.seal.util

import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

/** Reads Seal's own Android strings.xml, so wording stays identical and translations can be added later. */
object Strings {
    val table: Map<String, String> by lazy {
        val stream = checkNotNull(Strings::class.java.getResourceAsStream("/strings.xml"))
        val nodes = stream.use {
            DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(it)
        }.getElementsByTagName("string")
        buildMap {
            for (i in 0 until nodes.length) {
                val node = nodes.item(i)
                put(node.attributes.getNamedItem("name").nodeValue, unescape(node.textContent))
            }
        }
    }

    private fun unescape(raw: String): String = raw.trim()
        .replace(Regex("\\s*\\n\\s*"), " ")
        .removeSurrounding("\"")
        .replace("\\n", "\n").replace("\\\"", "\"").replace("\\'", "'")
}

fun str(key: String, vararg args: Any): String {
    val text = Strings.table[key] ?: error("Missing string: $key")
    return if (args.isEmpty()) text else text.format(*args)
}

fun Double?.toFileSizeText(): String = when {
    this == null || this <= 0 -> str("unknown")
    this >= 1024.0 * 1024 * 1024 -> str("filesize_gb", this / (1024.0 * 1024 * 1024))
    else -> str("filesize_mb", this / (1024.0 * 1024))
}

fun Int.toDurationText(): String =
    if (this >= 3600) "%d:%02d:%02d".format(Locale.US, this / 3600, (this % 3600) / 60, this % 60)
    else "%02d:%02d".format(Locale.US, this / 60, this % 60)

fun String?.toHttpsUrl(): String = this?.replaceFirst(Regex("^http:"), "https:") ?: ""

private val urlPattern =
    Regex("https?://[\\w\\-_]+(\\.[\\w\\-_]+)+(:\\d+)?([\\w\\-.,@?^=%&:/~+#!]*[\\w\\-@?^=%&/~+#])?")

/** First link in [s], or an empty string. */
fun matchUrl(s: String): String = urlPattern.find(s)?.value ?: ""

fun String.isNumberInRange(range: IntRange): Boolean =
    isNotEmpty() && length < 10 && all { it in '0'..'9' } && toInt() in range
