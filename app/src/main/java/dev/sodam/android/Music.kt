package dev.sodam.android

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONObject
import java.io.IOException
import java.util.Locale

data class Track(
    val id: String, val title: String, val artist: String,
    val cover: String = "", val seconds: Long = 0, val station: Station? = null, val music: String = "",
) {
    val local get() = id.startsWith("local:")
    val douyin get() = id.startsWith("dy:")
    val byline get() = if (douyin && music.isNotBlank()) "$music · $artist" else artist
    val hasLyrics get() = !local && !douyin
    val douyinEdition get() = hasLyrics && ("抖音" in title || title.contains("Douyin", ignoreCase = true))
    fun json(): JSONObject = JSONObject().put("id", id).put("title", title)
        .put("artist", artist).put("cover", if (douyin) "" else cover).put("seconds", seconds).put("music", music)

    companion object {
        fun from(obj: JSONObject): Track {
            val id = obj.getString("id")
            if (!Share.isId(id) && !(id.startsWith("dy:") && Share.isId(id.removePrefix("dy:")))) throw MusicError("找不到這首歌，請確認連結。")
            return Track(
                id, obj.optString("title").ifBlank { "未命名歌曲" },
                obj.optString("artist").ifBlank { "未知歌手" },
                obj.optString("cover").takeIf { it.startsWith("https://") }.orEmpty(),
                obj.optLong("seconds").coerceIn(0L, 86400L), music = obj.optString("music").take(120)
            )
        }
    }
}

class MusicError(message: String) : IOException(message)
data class Line(val ms: Long, val text: String)
data class Details(val lines: List<Line>, val preview: Boolean, val offline: Boolean = false)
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
    private fun parse(text: String) = link.find(text)?.value?.trimEnd('.', ',', ')')?.toHttpUrlOrNull()
    fun douyin(text: String) = parse(text)?.takeIf(Douyin::accepts)
    fun supported(text: String): String? {
        val parsed = parse(text.take(4096)) ?: return null
        val qishui = url(parsed.toString())
        if (qishui != null && (trackId(qishui.toString()) != null ||
            (qishui.host == "qishui.douyin.com" && qishui.encodedPath.startsWith("/s/")))) return qishui.toString()
        if (Douyin.idOf(parsed) != null || (Douyin.accepts(parsed) && parsed.host == "v.douyin.com" &&
                parsed.encodedPath.matches(Regex("/[A-Za-z0-9_-]{3,90}/?")))) return parsed.toString()
        return null
    }
    fun url(text: String) = parse(text)?.takeIf {
        it.isHttps && it.host in hosts && it.port == 443 && it.username.isEmpty() && it.password.isEmpty()
    }
    fun trackId(text: String): String? {
        if (isId(text)) return text
        val parsed = url(text) ?: return null
        return parsed.queryParameter("track_id")?.takeIf(::isId) ?: path.find(parsed.encodedPath)?.groupValues?.get(1)
    }
}

private val punctuation = Regex("""[^\p{L}\p{N}]+""")
private val versionSuffix = Regex(
    """(?:\([^()]*\)|\[[^]]*]|【[^】]*】|[\s_·\-]+(?:dj|live|remix|cover|original)(?:\s+version)?|(?:抖音|douyin|原唱|翻唱|伴奏|加速|慢速|完整版|现场|現場|dj|原声|原聲)(?:热门|熱門|热播|熱播|热曲|熱曲)?(?:版|version)?)$"""
)
private fun String.normalized() = java.text.Normalizer.normalize(this, java.text.Normalizer.Form.NFKC).lowercase(Locale.ROOT)

// Versions often have different artists and IDs. Keep the user's explicit selection, then
// pick at most one recording of each song for automatic playback.
internal fun Track.songKey(): String {
    val name = music.ifBlank { title }.normalized()
    var core = name.trim()
    for (i in 0..3) {
        val suffix = versionSuffix.find(core) ?: break
        core = core.take(suffix.range.first).trimEnd(' ', '-', '·', '_')
    }
    val base = core.replace(punctuation, "")
    return base.ifBlank { name.replace(punctuation, "") }.ifBlank { id }
}

internal fun searchQueue(items: List<Track>, selected: Int, recent: List<Track>): List<Track> {
    val first = items.getOrNull(selected) ?: return emptyList()
    val seen = recent.mapTo(mutableSetOf()) { it.songKey() }
    seen.add(first.songKey())
    val ids = recent.mapTo(mutableSetOf()) { it.id }
    ids.add(first.id)
    return listOf(first) + items.filter { ids.add(it.id) && seen.add(it.songKey()) }
}

// Imported shares are real Douyin items. A Qishui title mentioning Douyin is only an edition.
internal fun rankSongs(query: String, clips: List<Track>, normal: List<Track>, editions: List<Track>): List<Track> {
    val words = query.normalized().replace("抖音版", " ").replace("抖音", " ")
        .replace("douyin", " ").split(Regex("""\s+""")).filter { it.isNotBlank() }
    fun relevant(item: Track): Boolean {
        val haystack = (item.title + " " + item.byline).normalized()
        return words.all { it in haystack }
    }
    val originals = clips.filter { it.douyin && relevant(it) }
    val versions = (normal + editions).filter { it.douyinEdition && relevant(it) }
    return (originals + versions + normal).distinctBy { it.id }
}
