package dev.sodam.android

import org.junit.Assert.*
import org.junit.Test

class LiveLyricsTest {
    private val lines = listOf(Line(800, "第一句"), Line(2400, "副歌"), Line(4800, "副歌"), Line(8000, "尾聲"))
    private fun frame(ms: Long) = lines.liveFrame(lines.activeLine(ms))

    @Test fun introThenSeekAndReplay() {
        assertTrue(frame(0).intro)
        assertEquals("第一句", frame(799).next)
        assertEquals("尾聲", frame(8100).expanded)
        assertEquals("第一句\n下一句　副歌", frame(800).expanded)
        assertFalse(frame(800).intro)
    }

    @Test fun repeatedRefrainAdvancesPreview() {
        assertEquals(frame(2400).current, frame(4800).current)
        assertNotEquals(frame(2400), frame(4800))
        assertEquals("尾聲", frame(4800).next)
    }

    @Test fun chipPreservesCombinedCharacters() {
        assertEquals("1234e\u0301", shortLine("  1234e\u0301x "))
        assertEquals("晚安", shortLine("  晚安  "))
    }

    @Test fun refreshFollowsSpeedAndBoundsRapidUpdates() {
        assertEquals(1015L, nextRefresh(2000, 2f))
        assertEquals(4015L, nextRefresh(2000, 0.5f))
        assertEquals(220L, nextRefresh(1, 1f))
        assertEquals(30000L, nextRefresh(60000, 1f))
    }
}
