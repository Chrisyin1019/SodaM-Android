package dev.sodam.android

import android.os.Build
import android.os.SystemClock
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

// All calls are blocking. Only use from IO dispatchers or the Media3 loader thread.
internal object GuestApi {
    init { System.loadLibrary("sodam") }
    private external fun request(operation: Int, input: ByteArray): ByteArray?

    private fun call(op: Int, input: String): JSONObject {
        val response = request(op, input.toByteArray()) ?: throw MusicError("無法讀取音樂資料，請稍後再試。")
        val obj = JSONObject(String(response, Charsets.UTF_8))
        if (obj.has("error")) throw MusicError(when (obj.optString("error")) {
            "query" -> "請輸入 100 字以內的歌名或歌手。"
            "search" -> "暫時無法搜尋汽水音樂，請稍後再試或貼上分享連結。"
            "restricted" -> "這首歌沒有可供訪客播放的音源。"
            "unavailable" -> "目前沒有可用的音源，請試試其他版本。"
            "detail" -> "暫時無法取得歌曲資訊，請確認網路或稍後重試。"
            else -> "無法讀取音樂資料，請稍後再試。"
        })
        return obj
    }

    fun search(query: String): List<Track> {
        val results = call(1, query).getJSONArray("tracks")
        return List(results.length()) { Track.from(results.getJSONObject(it)) }.distinctBy { it.id }
    }

    fun detail(id: String) = Track.from(call(3, id))
    fun stream(id: String): Stream {
        val data = call(2, id)
        return Stream(
            data.getString("url"),
            Details(parseLyrics(data.optString("lyrics")), data.optBoolean("preview"), data.optBoolean("offline")),
            SystemClock.elapsedRealtime() + 5 * 60_000
        )
    }
}

object Catalog {
    internal val links = OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
        .callTimeout(8, TimeUnit.SECONDS).build()

    suspend fun find(text: String, clips: List<Track> = emptyList()): List<Track> = withContext(Dispatchers.IO) {
        val query = text.trim()
        Share.douyin(query)?.let { return@withContext listOf(Douyin.find(it)) }
        val id = Share.trackId(query)
        when {
            id != null -> listOf(GuestApi.detail(id))
            Share.hasLink(query) -> listOf(GuestApi.detail(expand(query)))
            else -> {
                val keyword = if (Build.VERSION.SDK_INT >= 29 && query.any { it in '\u3400'..'\u9fff' }) {
                    runCatching { android.icu.text.Transliterator.getInstance("Traditional-Simplified").transliterate(query) }
                        .getOrDefault(query)
                } else query
                val matches = (rankSongs(query, clips, emptyList(), emptyList()) +
                    rankSongs(keyword, clips, emptyList(), emptyList())).distinctBy { it.id }
                val variants: kotlinx.coroutines.Deferred<List<Track>>? = if ("抖音" !in keyword && keyword.length <= 97) async {
                    runCatching { GuestApi.search("$keyword 抖音") }.getOrDefault(emptyList())
                } else null
                val standard = runCatching { GuestApi.search(keyword) }
                val found = matches + rankSongs(keyword, emptyList(), standard.getOrDefault(emptyList()), variants?.await().orEmpty())
                if (found.isEmpty()) standard.getOrThrow() else found
            }
        }
    }

    private fun expand(text: String): String {
        var url = Share.url(text) ?: throw MusicError("請貼上汽水單曲或抖音影片的分享連結。")
        repeat(4) {
            val request = Request.Builder().url(url).build()
            val next = links.newCall(request).execute().use { reply ->
                if (!reply.isRedirect) null else reply.header("Location")?.let(url::resolve)
            } ?: throw MusicError("請貼上汽水音樂的單曲分享連結。")
            url = Share.url(next.toString()) ?: throw MusicError("不支援這個分享網址。")
            Share.trackId(url.toString())?.let { return it }
        }
        throw MusicError("分享連結已失效，請試試搜尋歌名。")
    }

    // Only public IDs reach this cache. Never put a resolved media URL in a
    // notification, persistent history, Android saved state, or the controller timeline.
    private val cache = LruCache<String, Stream>(8)
    private val locks = Array(8) { Any() }
    private val detailState = MutableStateFlow<Map<String, Details>>(emptyMap())
    val details = detailState.asStateFlow()
    private val errors = LruCache<String, String>(10)

    @Throws(IOException::class)
    fun resolve(id: String): String = synchronized(locks[id.hashCode() and 7]) {
        cache.get(id)?.takeIf { it.expires > SystemClock.elapsedRealtime() }?.let { return it.url }
        val stream = try {
            if (id.startsWith("dy:")) {
                val (url, offline) = Douyin.resolve(id.removePrefix("dy:"))
                Stream(url, Details(emptyList(), false, offline),
                    SystemClock.elapsedRealtime() + 90_000)
            } else GuestApi.stream(id)
        } catch (e: Exception) {
            val msg = (e as? MusicError)?.message ?: if (id.startsWith("dy:")) Douyin.UNAVAILABLE else "無法取得歌曲，請稍後重試。"
            errors.put(id, msg)
            throw IOException(msg)
        }
        errors.remove(id)
        cache.put(id, stream)
        detailState.update { old -> ((old - id).entries.toList().takeLast(7).associate { it.toPair() }) + (id to stream.details) }
        stream.url
    }

    fun offlineUrl(id: String): String {
        val url = resolve(id)
        val rights = cache.get(id)?.takeIf { it.url == url }?.details
        if (rights?.offline != true || rights.preview) throw MusicError("這個音源沒有提供離線下載。")
        return url
    }

    fun errorFor(id: String) = errors.get(id)
    fun invalidate(id: String) { cache.remove(id) }
}
