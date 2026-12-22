package dev.sodam.android

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class MusicTest {
    @Test fun timestampsHandleOffsetsIntroAndRepeats() {
        val lines = parseLyrics("[ar:test]\n[00:03.001]B\n[00:01.2][00:06.23]A\n[00:80.2]bad\n[00:03.001]dup")
        assertEquals(listOf(1200L, 3001L, 6230L), lines.map { it.ms })
        assertEquals(-1, lines.activeLine(1199))
        assertEquals(0, lines.activeLine(1200))
        assertEquals(1, lines.activeLine(3300))
        assertEquals(2, lines.activeLine(99999))
        assertEquals(-1, emptyList<Line>().activeLine(0))
    }
    @Test fun noLyricsAndClock() {
        assertTrue(parseLyrics("[00:01.3] \nhello").isEmpty())
        assertEquals("0:00", clockText(-1L))
        assertEquals("61:01", clockText(3661999L))
    }
    @Test fun publicShareTextAndTrackIds() {
        val id = "1234567890123456789"
        assertEquals(id, Share.trackId(id))
        assertEquals(id, Share.trackId("快聽 https://www.qishui.com/share/track?track_id=" + id + "。"))
        assertEquals(id, Share.trackId("https://qishui.douyin.com/track/" + id))
        assertNotNull(Share.url("https://qishui.douyin.com/s/sample/"))
        assertNull(Share.trackId("https://www.qishui.com/track/123"))
    }
    @Test fun neverUseArbitraryShareHosts() {
        listOf("https://www.qishui.com.example.org/", "http://qishui.com/","https://evil@qishui.com/",
            "https://qishui.com@evil.example/", "https://qishui.com:8888/", "file:///data/local").forEach {
            assertNull(Share.url(it))
        }
    }
    @Test fun lastItemWrapsOnlyForRepeatAll() {
        val song = Track("12345678901", "Song", "Singer")
        val last = Playing(queue = listOf(song))
        assertFalse(last.hasNext)
        assertFalse(last.copy(repeat = androidx.media3.common.Player.REPEAT_MODE_ONE).hasNext)
        assertTrue(last.copy(repeat = androidx.media3.common.Player.REPEAT_MODE_ALL).hasNext)
        assertFalse(Playing(repeat = androidx.media3.common.Player.REPEAT_MODE_ALL).hasNext)
    }
    @Test fun historyOnlyContainsDisplayMetadata() {
        val obj = JSONObject("""{"id":"10000000001","title":"光","artist":"月","url":"https://example.org","cover":"http://example.org"}""")
        val track = Track.from(obj)
        assertEquals("", track.cover)
        assertFalse(track.json().has("url"))
        assertEquals(track, Track.from(track.json()))
    }
}
