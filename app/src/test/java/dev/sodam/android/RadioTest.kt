package dev.sodam.android

import okhttp3.HttpUrl.Companion.toHttpUrl
import okio.Buffer
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class RadioTest {
    private val id = "7713836262079828985"
    private val dy = "https://www.douyin.com/video/$id"
    private val play = "https://aweme.snssdk.com/aweme/v1/playwm/?video_id=test"
    private val item = """{"aweme_id":"$id","desc":"看星空 #宇宙","author":{"nickname":"天文"},
        "video":{"duration":47867,"play_addr":{"url_list":["$play"]},
        "cover":{"url_list":["https://p3-sign.douyinpic.com/cover.jpeg"]}}}"""
    private val html = """<script>window._ROUTER_DATA = {"loaderData":{"video_(id)/page":{
        "videoInfoRes":{"status_code":0,"item_list":[$item]}}}};</script>"""

    @Test fun publicClipIsBoundToOriginalShare() {
        val clip = Douyin.parse(html, id)!!
        assertEquals("看星空", clip.track.title)
        assertEquals("天文", clip.track.artist)
        assertEquals(47L, clip.track.seconds)
        assertFalse(clip.track.hasLyrics)
        assertEquals(play, clip.stream.toString())
        assertFalse(clip.track.json().toString().contains("video_id"))
        assertNull(Douyin.parse(html, "1234567890123456789"))
        assertNull(Douyin.parse(html.replace(item, ""), id))
        assertNull(Douyin.parse(html.replace("playwm", "else"), id))
        assertNull(Douyin.parse(html.replace("aweme.snssdk.com", "localhost"), id))
        assertNull(Douyin.parse("<title>Login</title>", id))
    }

    @Test fun songCreditWorksWithoutAListingOrAMatchingCaption() {
        val credited = html.replace(""""video":""",
            """"music":{"title":"@天文创作的原声一天文（原声中的歌曲：Rift Beat-HVSK）"},"video":""")
        val song = Douyin.parse(credited, id)!!.track
        assertEquals("Rift Beat", song.music)
        assertEquals(listOf(song), rankSongs("rift", listOf(song), emptyList(), emptyList()))
        val edition = Track("10000000001", "Rift Beat (抖音版)", "Someone")
        assertEquals(listOf(song), searchQueue(listOf(song, edition), 0, emptyList()))
        assertEquals(song.music, Track.from(song.json()).music)
        val refused = credited.replace(""""video":""", """"video_control":{"allow_download":false},"video":""")
        assertFalse(Douyin.parse(refused, id)!!.offline)
    }

    @Test fun photoCarouselsAreNotPlayableVideos() {
        val gallery = html.replace(""""video":""", """"images":[{}],"video":""")
        assertEquals(Douyin.GALLERY, assertThrows(MusicError::class.java) { Douyin.parse(gallery, id) }.message)
    }

    @Test fun restrictRedirectsToSecureMedia() {
        assertEquals("https://v1.douyinvod.com/file", Douyin.cdn("https://v1.douyinvod.com/file".toHttpUrl()).toString())
        assertEquals("https://v1.ixigua.com/file", Douyin.cdn("http://v1.ixigua.com/file".toHttpUrl()).toString())
        listOf("https://evil.douyinvod.com.evil.org/", "https://127.0.0.1/", "https://x.ixigua.com:9000/",
            "http://user@x.ixigua.com/").forEach { assertNull(Douyin.cdn(it.toHttpUrl())) }
    }

    @Test fun onlyRecognizedClipboardLinksTriggerPlayback() {
        assertEquals(dy, Share.supported("複製這則 $dy。"))
        assertEquals("https://v.douyin.com/abc-2_/", Share.supported("1.2 https://v.douyin.com/abc-2_/ 文字"))
        assertEquals("https://www.qishui.com/track/$id", Share.supported("https://www.qishui.com/track/$id"))
        listOf(id, "a random note", "https://www.douyin.com/login", "http://www.douyin.com/video/$id",
            "https://evil@www.douyin.com/video/$id", "https://www.douyin.com.evil.com/video/$id",
            "https://v.douyin.com/abc/def/", "https://www.qishui.com/about").forEach {
            assertNull(it, Share.supported(it))
        }
    }

    private fun entry(id: String, restricted: Boolean = false) = """{"type":"track","entity":{"track_wrapper":{
        "track":{"id":"$id","name":"白晝","artists":[{"name":"甲"},{"name":"乙"}],"duration":153123,
        "label_info":{"only_vip_playable":$restricted,"only_vip_download":true},
        "album":{"url_cover":{"uri":"tos/123","urls":["https://p3-luna.douyinpic.com/img/"],"template_prefix":"tplv-abc"}}}}}}"""

    @Test fun guestFeedUsesPublicMetadataAndSkipsDuplicates() {
        val second = "7777777777777"
        val skipped = "1111111111111"
        val data = JSONObject("""{"items":[${entry(id, true)},${entry(skipped)},${entry(second)},
            ${entry(second)},{"type":"ad"},${entry("bad-id")},null]}""")
        val songs = Radio.select(data, Station.FEED, setOf(skipped), Random(5))
        assertEquals(listOf(second, id), songs.map { it.id })
        assertEquals("甲、乙", songs.first().artist)
        assertEquals(153L, songs.first().seconds)
        assertEquals("https://p3-luna.douyinpic.com/img/tos/123~tplv-abc-resize:960:960.png", songs.first().cover)
        assertTrue(songs.all { it.station == Station.FEED })
        assertTrue(Radio.select(data, Station.PLAYLIST, emptySet()).isEmpty())
    }

    @Test fun feedRequestsDoNotUploadHistory() {
        for (round in 0..2) {
            val request = Radio.feedRequest(round)
            val buffer = Buffer()
            request.body!!.writeTo(buffer)
            val body = JSONObject(buffer.readUtf8())
            assertEquals(0, body.getJSONArray("played_media").length())
            assertNull(request.header("Cookie"))
            assertEquals(round == 0, body.getBoolean("is_first_request"))
            assertEquals(round, body.getJSONObject("feed_counts").getInt("mix_session_count"))
        }
    }

    @Test fun liveChipRespectsCodePointBoundaries() {
        assertEquals("聽歌🎵一起", shortLine("聽歌🎵一起唱"))
        assertEquals("前奏", shortLine("前奏"))
    }
}
