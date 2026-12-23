package dev.sodam.android

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import kotlin.random.Random

enum class Station(val label: String) { FEED("汽水推薦"), PLAYLIST("隨機聽") }

// The web guest feed accepts no personal identifiers. Keep exposure/history on the device.
internal object Radio {
    private const val WEB = "https://api.qishui.com/luna/pc/"
    private const val GUEST = "aid=386088&device_platform=web&channel=pc_web"
    private val fallback = listOf("7172404159571083268", "7200303561195061287", "7195446751825002507",
        "7418492468842659852", "7314927039176245282", "7512291627135402036")

    fun feedRequest(round: Int): Request {
        val body = JSONObject().put("played_media", JSONArray())
            .put("is_first_request", round == 0).put("is_did_first_request", round == 0)
            .put("feed_counts", JSONObject().put("mix_session_count", round))
        return Request.Builder().url(WEB + "feed/song-tab?" + GUEST)
            .post(body.toString().toRequestBody("application/json".toMediaType())).build()
    }

    suspend fun batch(round: Int, previous: List<Track>): List<Track> = withContext(Dispatchers.IO) {
        val avoid = previous.mapTo(mutableSetOf()) { it.id }
        val titles = previous.mapTo(mutableSetOf()) { it.songKey() }
        fun fetch(request: Request, source: Station): List<Track> = try {
            Catalog.links.newCall(request).execute().use { response ->
                select(JSONObject(response.boundedText(2_000_000)), source, avoid).filter { titles.add(it.songKey()) }
            }
        } catch (_: java.io.IOException) {
            emptyList()
        } catch (_: org.json.JSONException) {
            emptyList()
        }
        val feed = fetch(feedRequest(round), Station.FEED)
        if (feed.size >= 2) return@withContext feed
        val list = Request.Builder().url(WEB + "playlist/detail?" + GUEST +
            "&cursor=0&count=30&playlist_id=" + fallback.random()).build()
        feed.forEach { avoid.add(it.id) }
        feed + fetch(list, Station.PLAYLIST)
    }

    fun select(json: JSONObject, source: Station, avoid: Set<String>, random: Random = Random.Default): List<Track> {
        val items = json.optJSONArray(if (source == Station.FEED) "items" else "media_resources")
            ?: return emptyList()
        val seen = avoid.toMutableSet()
        val songs = mutableListOf<Track>()
        val limited = mutableListOf<Track>()
        for (i in 0 until items.length()) {
            val item = items.optJSONObject(i) ?: continue
            if (item.optString("type") != "track") continue
            val data = item.optJSONObject("entity")?.optJSONObject("track_wrapper")?.optJSONObject("track")
                ?: continue
            val id = data.optString("id")
            val title = data.optString("name").trim()
            if (!Share.isId(id) || title.isBlank() || !seen.add(id)) continue
            val artists = data.optJSONArray("artists") ?: JSONArray()
            val artist = (0 until artists.length()).mapNotNull { artists.optJSONObject(it)?.optString("name") }
                .filter(String::isNotBlank).joinToString("、").ifBlank { "未知歌手" }
            val cover = artwork(data.optJSONObject("album")?.optJSONObject("url_cover"))
            val song = Track(id, title, artist, cover, (data.optLong("duration") / 1000).coerceIn(0, 86400), source)
            // Download and higher-quality membership flags don't indicate a playback restriction.
            if (data.optJSONObject("label_info")?.optBoolean("only_vip_playable") == true) limited += song
            else songs += song
        }
        return (songs.shuffled(random) + limited.shuffled(random)).take(12)
    }

    private fun artwork(image: JSONObject?): String {
        if (image == null) return ""
        val path = image.optString("uri")
        val template = image.optString("template_prefix")
        val base = image.optJSONArray("urls")?.optString(0)?.toHttpUrlOrNull() ?: return ""
        if (!base.isHttps || !base.host.endsWith(".douyinpic.com") || base.port != 443 ||
            base.username.isNotEmpty() || base.password.isNotEmpty()) return ""
        if (path.isBlank() || base.encodedPath.contains(path)) return base.toString()
        val suffix = if (template.isNotBlank()) "~$template-resize:960:960.png" else "~c5_375x375.jpg"
        return base.newBuilder().addPathSegments(path.trimStart('/') + suffix).build().toString()
    }
}

internal fun Response.boundedText(max: Long): String {
    val stream = body?.source() ?: throw MusicError("找不到歌曲資料。")
    if (!isSuccessful || stream.request(max + 1)) throw MusicError("無法讀取歌曲資料。")
    return stream.readUtf8()
}
