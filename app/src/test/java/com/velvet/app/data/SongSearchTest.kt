package com.velvet.app.data

import com.velvet.core.ItemKind
import com.velvet.core.SongItem
import com.velvet.core.classifiedKind
import com.velvet.core.isPlayableSong
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SongSearchTest {

    private fun song(id: String, title: String, kind: ItemKind = ItemKind.SONG) =
        SongItem(id = id, title = title, subtitle = "Song • Artist • 3:54", kind = kind)

    @Test fun `compact query ignores spaces case and punctuation`() {
        assertEquals("naparabang", SongSearch.compactQuery("Na Para Bang"))
        assertEquals("naparabang", SongSearch.compactQuery("  napa-ra-bang! "))
    }

    @Test fun `spacing correction picks the same letters with spaces`() {
        val picked = SongSearch.pickSpacingCorrection(
            "naparabang",
            listOf("na para bang lyrics", "na para bang", "naparabang cover"),
        )
        assertEquals("na para bang", picked)
    }

    @Test fun `spacing correction ignores suggestions that add words or short queries`() {
        assertNull(SongSearch.pickSpacingCorrection("naparabang", listOf("na para bang lyrics")))
        assertNull(SongSearch.pickSpacingCorrection("na", listOf("na na")))
    }

    @Test fun `exact title matches but a longer lookalike title does not`() {
        val lookalike = song("a", "Na Para Bang Teka Lang (feat. Shanne)")
        val exact = song("b", "Na Para Bang")
        assertFalse(SongSearch.hasTitleMatch(listOf(lookalike), "naparabang"))
        assertTrue(SongSearch.hasTitleMatch(listOf(lookalike, exact), "naparabang"))
    }

    @Test fun `exact matches win over partial matches and base duplicates are skipped`() {
        val base = listOf(song("base", "Na Para Bang (Acoustic Version)"))
        val candidates = listOf(
            song("1", "Na Para Bang Teka Lang"),
            song("2", "Na Para Bang"),
            song("base", "Na Para Bang"),
            song("3", "Na Para Bang (Acoustic Version)"),
        )
        val picks = SongSearch.pickTitleMatches(candidates, "naparabang", base)
        assertEquals(listOf("2"), picks.map { it.id })
    }

    @Test fun `partial matches are used when there is no exact title`() {
        val picks = SongSearch.pickTitleMatches(
            listOf(song("1", "Na Para Bang"), song("2", "Other")),
            "napara",
            emptyList(),
        )
        assertEquals(listOf("1"), picks.map { it.id })
    }

    @Test fun `non-playable rows are never returned`() {
        val picks = SongSearch.pickTitleMatches(
            listOf(song("1", "Na Para Bang"), song("", "Na Para Bang")),
            "naparabang",
            emptyList(),
        )
        assertEquals(listOf("1"), picks.map { it.id })
    }

    @Test fun `views and plays counts are read from the subtitle`() {
        assertEquals(18_000_000L, SongSearch.popularity(SongItem(id = "a", title = "t", subtitle = "Video \u2022 SHEAN \u2022 18M views")))
        assertEquals(1_300_000L, SongSearch.popularity(SongItem(id = "a", title = "t", subtitle = "Video \u2022 SHEAN \u2022 1.3M views")))
        assertEquals(61L, SongSearch.popularity(SongItem(id = "a", title = "t", subtitle = "Playlist \u2022 x \u2022 61 views")))
        assertEquals(2_500L, SongSearch.popularity(SongItem(id = "a", title = "t", subtitle = "Song \u2022 x \u2022 2.5K plays")))
        assertEquals(0L, SongSearch.popularity(SongItem(id = "a", title = "t", subtitle = "Song \u2022 Artist \u2022 3:54")))
    }

    @Test fun `trending official video with the exact title goes first as a song`() {
        val items = listOf(
            SongItem(id = "cover", title = "Ako Ang Bagyo", subtitle = "Song \u2022 RockCoustic Nation"),
            SongItem(
                id = "trend", title = "ako ang bagyo", subtitle = "Video \u2022 SHEAN \u2022 18M views",
                musicVideoType = "MUSIC_VIDEO_TYPE_OMV",
            ),
            SongItem(id = "low", title = "ako ang bagyo", subtitle = "Video \u2022 SHEAN \u2022 1.3M views", musicVideoType = "MUSIC_VIDEO_TYPE_OMV"),
            SongItem(id = "artist", title = "SHEAN", subtitle = "Artist \u2022 22.6M monthly audience", kind = ItemKind.ARTIST),
        )
        val ranked = SongSearch.rankTitleResults(items, "akoangbagyo")
        assertEquals(listOf("trend", "low", "cover", "artist"), ranked.map { it.id })
        assertEquals(ItemKind.SONG, ranked.getOrNull(0)!!.classifiedKind)
        assertTrue(ranked.first().isPlayableSong)
    }

    @Test fun `official video without views stays hidden and other results keep their order`() {
        val items = listOf(
            SongItem(id = "v", title = "Song", subtitle = "Video \u2022 X", musicVideoType = "MUSIC_VIDEO_TYPE_OMV"),
            SongItem(id = "s", title = "Song", subtitle = "Song \u2022 X"),
        )
        val ranked = SongSearch.rankTitleResults(items, "song")
        assertEquals(listOf("v", "s"), ranked.map { it.id })
        assertEquals(ItemKind.MUSIC_VIDEO, ranked.first().classifiedKind)
    }
}
