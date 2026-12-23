package dev.sodam.android

import org.junit.Assert.*
import org.junit.Test

class SearchTest {
    private val song = Track("10000000001", "童年", "甲")
    private val version = Track("10000000002", "童年（抖音版）", "乙")
    private val clip = Track("dy:10000000003", "童年", "丙", "https://example.org/ephemeral")
    private val other = Track("10000000004", "晴天", "丁")
    @Test fun importedClipsThenOnlyMatchingEditions() {
        assertEquals(listOf(clip, version, song), rankSongs("童年", listOf(other, clip), listOf(song, version),
            listOf(song, version, version.copy(id = "10000000008", title = "別的歌 抖音版"))))
        assertEquals(listOf(clip), rankSongs("童年", listOf(clip), emptyList(), emptyList()))
        assertTrue(rankSongs("未知", listOf(clip), emptyList(), listOf(version)).isEmpty())
    }

    @Test fun onlyOneRecordingPerSongAndNoPlayedSiblings() {
        val items = listOf(clip, version, song, song.copy(id = "10000000005", title = "童 年 (DJ Remix)"),
            song.copy(id = "10000000006", title = "童年 - 抖音热播版"), other)
        assertEquals(listOf(clip, other), searchQueue(items, 0, emptyList()))
        assertEquals(listOf(song, other), searchQueue(items, 2, listOf(clip)))
        assertEquals(listOf(clip), searchQueue(items, 0, listOf(other.copy(id = "10000000007", title = "晴天（翻唱版）"))))
        assertEquals(listOf(other), searchQueue(items, 5, listOf(clip)))
        assertTrue(searchQueue(items, -1, emptyList()).isEmpty())
    }

    @Test fun keepDifferentSongsAndAvoidSecretUrls() {
        assertNotEquals(song.songKey(), song.copy(title = "我的童年").songKey())
        assertNotEquals(song.copy(title = "Vol. 1").songKey(), song.copy(title = "Vol. 2").songKey())
        assertEquals(clip.copy(cover = ""), Track.from(clip.json()))
        assertFalse(clip.json().toString().contains("ephemeral"))
        assertThrows(MusicError::class.java) { Track.from(clip.copy(id = "dy:garbage").json()) }
    }

    @Test fun destinationIsAnMp3Leaf() {
        assertEquals("錄音.mp3", Track("local:x", "錄音.mp4", "").mp3Name())
        assertEquals("歌 名 - 甲 乙.mp3", Track("dy:1234567890", "歌/名", "甲:乙").mp3Name())
    }
}
