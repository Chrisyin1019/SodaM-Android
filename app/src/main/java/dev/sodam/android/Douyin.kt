package dev.sodam.android

import android.os.Build
import android.os.SystemClock
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import org.json.JSONObject
import org.json.JSONTokener
import java.io.IOException

/** Public, mobile share pages only. No cookies, account state, download API or third-party parser. */
internal object Douyin {
    private val pages = setOf("www.douyin.com", "douyin.com", "v.douyin.com", "www.iesdouyin.com", "iesdouyin.com")
    private val video = Regex("""^/(?:share/)?video/(\d{10,24})/?$""")
    private val router = Regex("""window\._ROUTER_DATA\s*=\s*""")
    private val mobile by lazy {
        "Mozilla/5.0 (Linux; Android " + Build.VERSION.RELEASE + ") AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/142.0.0.0 Mobile Safari/537.36"
    }
    const val UNAVAILABLE = "抖音分享頁暫時沒有提供可播放的影片，請試試其他連結。"

    const val GALLERY = "這是抖音圖集，目前支援單支影片的原聲。"

    fun accepts(url: HttpUrl) = url.host in pages && url.isHttps && url.port == 443 &&
        url.username.isEmpty() && url.password.isEmpty()

    fun idOf(url: HttpUrl): String? {
        if (!accepts(url)) return null
        return video.matchEntire(url.encodedPath)?.groupValues?.get(1)
    }

    private fun request(url: HttpUrl) = Request.Builder().url(url).header("User-Agent", mobile)

    private fun expand(original: HttpUrl): String {
        var next = original
        repeat(4) {
            if (!accepts(next)) throw MusicError(UNAVAILABLE)
            idOf(next)?.let { return it }
            if (next.encodedPath.startsWith("/share/note/")) throw MusicError(GALLERY)
            if (next.host != "v.douyin.com" || !next.encodedPath.matches(Regex("/[A-Za-z0-9_-]{3,90}/?"))) {
                throw MusicError("請分享單支抖音影片的連結。")
            }
            next = Catalog.links.newCall(request(next).build()).execute().use { reply ->
                if (!reply.isRedirect) throw MusicError(UNAVAILABLE)
                reply.header("Location")?.let(next::resolve) ?: throw MusicError(UNAVAILABLE)
            }
        }
        throw MusicError(UNAVAILABLE)
    }

    data class Clip(val track: Track, val stream: HttpUrl, val offline: Boolean)
    private data class Cached(val clip: Clip, val created: Long)
    @Volatile private var last: Cached? = null

    fun find(url: HttpUrl): Track = page(expand(url)).track

    private fun page(id: String): Clip {
        if (!Share.isId(id)) throw MusicError(UNAVAILABLE)
        val share = "https://www.iesdouyin.com/share/video/$id/".toHttpUrlOrNull()!!
        val html = Catalog.links.newCall(request(share).build()).execute().use { it.boundedText(1_500_000) }
        val clip = parse(html, id) ?: throw MusicError(UNAVAILABLE)
        last = Cached(clip, SystemClock.elapsedRealtime())
        return clip
    }

    fun parse(html: String, id: String): Clip? {
        if (!Share.isId(id)) return null
        val offset = router.find(html)?.range?.last?.plus(1) ?: return null
        val root = try {
            JSONTokener(html.substring(offset)).nextValue() as? JSONObject
        } catch (_: org.json.JSONException) {
            null
        }
        val info = root?.optJSONObject("loaderData")?.optJSONObject("video_(id)/page")
            ?.optJSONObject("videoInfoRes") ?: return null
        if (info.optInt("status_code", -1) != 0) return null
        val item = info.optJSONArray("item_list")?.optJSONObject(0) ?: return null
        if (item.optString("aweme_id") != id) return null
        if ((item.optJSONArray("images")?.length() ?: 0) > 0) throw MusicError(GALLERY)
        val data = item.optJSONObject("video") ?: return null
        val stream = data.optJSONObject("play_addr")?.optJSONArray("url_list")?.optString(0)
            ?.toHttpUrlOrNull()?.takeIf {
                it.host == "aweme.snssdk.com" && it.encodedPath == "/aweme/v1/playwm/" && it.isHttps &&
                    it.port == 443 && it.username.isEmpty() && it.password.isEmpty()
            } ?: return null
        // The share caption often doesn't mention the song. Preserve the audio credit
        // shown on the public page for local search, independently of the Qishui catalog.
        val music = item.optJSONObject("music")
        val credit = music?.optString("title").orEmpty().take(240)
        val audio = when {
            "原声中的歌曲：" in credit -> credit.substringAfter("原声中的歌曲：").substringBeforeLast('）').substringBeforeLast('-')
            credit.startsWith("@") || "创作的原声" in credit -> ""
            else -> credit.removeSuffix("一" + music?.optString("author").orEmpty())
        }.trim().take(120)
        val caption = item.optString("desc").substringBefore('#').lineSequence().first().trim()
        val title = caption.substringBefore(' ').takeIf { it.length >= 8 && caption.length > 36 }
            .orEmpty().ifBlank { caption.take(96) }
            .ifBlank { item.optJSONObject("music")?.optString("title").orEmpty().take(96) }
        val artist = item.optJSONObject("author")?.optString("nickname").orEmpty()
        val cover = data.optJSONObject("cover")?.optJSONArray("url_list")?.optString(0)
            ?.toHttpUrlOrNull()?.takeIf {
                it.isHttps && it.host.endsWith(".douyinpic.com") && it.port == 443 &&
                    it.username.isEmpty() && it.password.isEmpty()
            }?.toString().orEmpty()
        val track = Track("dy:$id", title.ifBlank { "抖音影片" }, artist.ifBlank { "抖音原聲" },
            cover, (data.optLong("duration") / 1000).coerceIn(0, 86400), music = audio)
        val allowed = item.optJSONObject("video_control")?.optBoolean("allow_download", true) != false &&
            item.optJSONObject("aweme_control")?.optBoolean("can_download", true) != false &&
            !item.optBoolean("prevent_download")
        return Clip(track, stream, allowed)
    }

    // Keep the share page's original watermarked stream. Only accept its first-party HTTPS CDN.
    fun cdn(url: HttpUrl): HttpUrl? {
        if (url.username.isNotEmpty() || url.password.isNotEmpty() ||
            url.port != HttpUrl.defaultPort(url.scheme)) return null
        if (!url.host.endsWith(".douyinvod.com") && !url.host.endsWith(".ixigua.com")) return null
        return url.newBuilder().scheme("https").port(443).build()
    }

    @Throws(IOException::class)
    fun resolve(id: String): Pair<String, Boolean> {
        val clip = last?.takeIf { it.clip.track.id == "dy:$id" && SystemClock.elapsedRealtime() - it.created < 90_000 }
            ?.clip ?: page(id)
        val req = request(clip.stream).header("Range", "bytes=0-1023")
            .header("Referer", "https://www.iesdouyin.com/").build()
        return Catalog.links.newCall(req).execute().use { reply ->
            val location = reply.header("Location")?.let(clip.stream::resolve)
            if (!reply.isRedirect || location == null) throw MusicError(UNAVAILABLE)
            val url = cdn(location)?.toString() ?: throw MusicError(UNAVAILABLE)
            url to clip.offline
        }
    }

    fun headers() = mapOf("User-Agent" to mobile, "Referer" to "https://www.iesdouyin.com/")
}
