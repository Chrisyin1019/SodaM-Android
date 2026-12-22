package dev.sodam.android

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONObject
import java.io.IOException
import java.util.Locale

data class Track(
    val id: String, val title: String, val artist: String,
    val cover: String = "", val seconds: Long = 0,
) {
    val local get() = id.startsWith("local:")
    fun json(): JSONObject = JSONObject().put("id", id).put("title", title)
        .put("artist", artist).put("cover", cover).put("seconds", seconds)

    companion object {
        fun from(obj: JSONObject): Track {
            val id = obj.getString("id")
            if (!Share.isId(id)) throw MusicError("找不到這首歌，請確認連結。")
            return Track(
                id, obj.optString("title").ifBlank { "未命名歌曲" },
                obj.optString("artist").ifBlank { "未知歌手" },
                obj.optString("cover").takeIf { it.startsWith("https://") }.orEmpty(),
                obj.optLong("seconds").coerceIn(0L, 86400L)
            )
        }
    }
}

class MusicError(message: String) : IOException(message)
data class Line(val ms: Long, val text: String)
data class Details(val lines: List<Line>, val preview: Boolean)
data class Stream(val url: String, val details: Details, val expires: Long)

private val timestamp = Regex("""\[(\d{1,3}):([0-5]\d)(?:[.:](\d{1,3}))?]""")
fun parseLyrics(raw: String): List<Line> = raw.lineSequence().flatMap { row ->
    val words = row.substringAfterLast(']').trim()
    if (words.isEmpty()) emptySequence() else timestamp.findAll(row).map { match ->
        val (min, sec, fraction) = match.destructured
        Line(min.toLong() * 60_000 + sec.toLong() * 1000 + fraction.padEnd(3, '0').toLong(), words)
    }
}.sortedBy { it.ms }.distinctBy { it.ms }.toList()

// Last line that has started. Retain the instrumental intro before the first timestamp.
fun List<Line>.activeLine(ms: Long): Int {
    val index = binarySearchBy(ms) { it.ms }
    return if (index >= 0) index else -index - 2
}

fun clockText(ms: Long): String {
    val seconds = ms.coerceAtLeast(0) / 1000
    return String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60)
}

object Share {
    private val link = Regex("""(?i)https?://[^\s<>"，。！、）》」]+""")
    private val id = Regex("[0-9]{10,24}")
    private val path = Regex("""/(?:track|song)/([0-9]{10,24})(?:/|$)""")
    private val hosts = setOf("qishui.com", "www.qishui.com", "qishui.douyin.com", "music.douyin.com")

    fun isId(text: String) = id.matches(text)
    fun hasLink(text: String) = link.containsMatchIn(text)
    fun url(text: String) = link.find(text)?.value?.trimEnd('.', ',', ')')?.toHttpUrlOrNull()?.takeIf {
        it.isHttps && it.host in hosts && it.port == 443 && it.username.isEmpty() && it.password.isEmpty()
    }
    fun trackId(text: String): String? {
        if (isId(text)) return text
        val parsed = url(text) ?: return null
        return parsed.queryParameter("track_id")?.takeIf(::isId) ?: path.find(parsed.encodedPath)?.groupValues?.get(1)
    }
}
