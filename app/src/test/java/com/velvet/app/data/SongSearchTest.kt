package com.velvet.app.data

import com.velvet.core.ItemKind
import com.velvet.core.SongItem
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

    @Test fun `exact title songs go before the rest and keep their order`() {
        val items = listOf(
            song("artist", "Cup of Joe", ItemKind.ARTIST),
            song("a", "Pahina (feat. Gloc-9 & JP Bacallan)"),
            song("b", "Pahina"),
            song("c", "Sa Bawat Pahina"),
            song("d", "Pahina"),
        )
        val ranked = SongSearch.rankExactFirst(items, "pahina")
        assertEquals(listOf("b", "d", "artist", "a", "c"), ranked.map { it.id })
    }

    @Test fun `non-playable rows are never returned`() {
        val picks = SongSearch.pickTitleMatches(
            listOf(song("1", "Na Para Bang"), song("", "Na Para Bang")),
            "naparabang",
            emptyList(),
        )
        assertEquals(listOf("1"), picks.map { it.id })
    }
}
