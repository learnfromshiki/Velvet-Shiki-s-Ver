package com.velvet.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MusicVideoTest {

    private fun pick(title: String, artist: String, candidates: List<VideoCandidate>, exclude: String = ""): String? =
        pickOfficialMusicVideo(title, artist, candidates, excludeId = exclude)?.id

    @Test fun `picks the official music video over lyric, cover and live uploads`() {
        val rows = listOf(
            VideoCandidate("liTfD88dbCo", "Ed Sheeran - Shape of You (Lyrics)", "7clouds"),
            VideoCandidate("JGwWNGJdvx8", "Ed Sheeran - Shape of You (Official Music Video)", "Ed Sheeran"),
            VideoCandidate("erd3fTm-2t8", "Ed Sheeran – Shape of You (Lyrics)", "Latin City"),
            VideoCandidate("o71_MatpYV0", "Ed Sheeran - Shape Of You (Karaoke Version)", "Sing King"),
            VideoCandidate("4jh2H5qFb44", "Ed Sheeran - Shape of You", "LatinHype"),
            VideoCandidate("k0Ka-deab1s", "Ed Sheeran & Diljit Dosanjh - Shape of You x Naina (Live in Birmingham 2024)", "Ed Sheeran"),
        )
        assertEquals("JGwWNGJdvx8", pick("Shape of You", "Ed Sheeran", rows))
    }

    @Test fun `a fan upload is swapped only for an explicitly official video`() {
        val rows = listOf(
            VideoCandidate("fanupload123", "Ako ang bagyo by: shean", "ROWELX-N"),
            VideoCandidate("dJRd8dms_rM", "ako ang bagyo (unofficial video)", "shean"),
            VideoCandidate("OzKMtW1P0QE", "SHEAN - ako ang bagyo (Official Video)", "shean"),
        )
        val picked = pickOfficialMusicVideo(
            "ako ang bagyo", "SHEAN", rows, excludeId = "fanupload123", requireOfficialWording = true,
        )
        assertEquals("OzKMtW1P0QE", picked?.id)
        // Without an official upload the fan video stays in place (no swap to a lyric video).
        val lyricOnly = listOf(
            VideoCandidate("dJRd8dms_rM", "ako ang bagyo (unofficial video)", "shean"),
            VideoCandidate("sojP0N8vkQ4", "ako ang bagyo - SHEAN [Official Lyric Video]", "shean"),
        )
        assertNull(
            pickOfficialMusicVideo(
                "ako ang bagyo", "SHEAN", lyricOnly, excludeId = "fanupload123", requireOfficialWording = true,
            )
        )
    }

    @Test fun `picks the artist's official video for a local artist`() {
        val rows = listOf(
            VideoCandidate("dJRd8dms_rM", "SHEAN - ako ang bagyo (unofficial video)", "shean"),
            VideoCandidate("7cloudsxyz12", "SHEAN - ako ang bagyo (Lyrics)", "7clouds"),
            VideoCandidate("OzKMtW1P0QE", "SHEAN - ako ang bagyo (Official Video)", "shean"),
        )
        assertEquals("OzKMtW1P0QE", pick("ako ang bagyo", "SHEAN", rows))
    }

    @Test fun `accepts an official video on the artist channel without the word official`() {
        val rows = listOf(
            VideoCandidate("othervideo1", "Bagyo (Live at The Cozy Cove) - Cup of Joe", "Nine Degrees North"),
            VideoCandidate("sojP0N8vkQ4", "Bagyo - Cup of Joe [Official Lyric Video]", "Cup of Joe"),
        )
        assertEquals("sojP0N8vkQ4", pick("Bagyo", "Cup of Joe", rows))
    }

    @Test fun `returns null when only unrelated or fan uploads exist`() {
        val rows = listOf(
            VideoCandidate("nine1234567", "Bagyo (Live at The Cozy Cove) - Cup of Joe", "Nine Degrees North"),
            VideoCandidate("fan12345678", "Bagyo - Cup of Joe (cover)", "Some Fan"),
            VideoCandidate("other123456", "Bagyo", "Another Artist"),
        )
        assertNull(pick("Bagyo", "Cup of Joe", rows))
    }

    @Test fun `never returns the song's own id`() {
        val rows = listOf(
            VideoCandidate("ownarttrack", "Ed Sheeran - Shape of You (Official Music Video)", "Ed Sheeran"),
        )
        assertNull(pick("Shape of You", "Ed Sheeran", rows, exclude = "ownarttrack"))
    }

    @Test fun `only an official video title counts as the official video`() {
        assertTrue(isOfficialVideoTitle("SHEAN - ako ang bagyo (Official Video)"))
        assertTrue(isOfficialVideoTitle("Dua Lipa - Training Season (Official Music Video)"))
        assertFalse(isOfficialVideoTitle("Dua Lipa - Training Season (Lyric Video)"))
        assertFalse(isOfficialVideoTitle("ako ang bagyo (unofficial video)"))
        assertFalse(isOfficialVideoTitle("Dua Lipa - Training Season (Official Visualiser)"))
        assertFalse(isOfficialVideoTitle("Dua Lipa - Training Season (Live from the Royal Albert Hall) [Official Performance Video]"))
        assertFalse(isOfficialVideoTitle("SHEAN - ako ang bagyo (Official Video) [Sped Up]"))
        assertFalse(isOfficialVideoTitle(""))
    }

    @Test fun `a remix song keeps its own video`() {
        val rows = listOf(
            VideoCandidate("JGwWNGJdvx8", "Ed Sheeran - Shape of You (Official Music Video)", "Ed Sheeran"),
        )
        assertNull(pick("Shape of You (BKAYE Remix)", "Ed Sheeran", rows))
        assertTrue(isVariantTitle("Song (Slowed + Reverb)"))
        assertFalse(isVariantTitle("ako ang bagyo"))
    }

    @Test fun `rejects slowed, remix and sped up uploads even from the artist channel`() {
        val rows = listOf(
            VideoCandidate("slowed12345", "Ed Sheeran - Shape of You (Slowed + Reverb)", "Ed Sheeran"),
            VideoCandidate("remix123456", "Ed Sheeran - Shape of You (Official Remix)", "Ed Sheeran"),
            VideoCandidate("sped1234567", "Ed Sheeran - Shape of You (Sped Up) (Official Video)", "Ed Sheeran"),
        )
        assertNull(pick("Shape of You", "Ed Sheeran", rows))
    }

    @Test fun `parses video rows from a main YouTube search response`() {
        val json = Json { ignoreUnknownKeys = true }
        val root = json.parseToJsonElement(
            """
            {
              "contents": {
                "twoColumnSearchResultsRenderer": {
                  "primaryContents": {
                    "sectionListRenderer": {
                      "contents": [
                        {
                          "itemSectionRenderer": {
                            "contents": [
                              {
                                "videoRenderer": {
                                  "videoId": "JGwWNGJdvx8",
                                  "title": { "runs": [ { "text": "Ed Sheeran - Shape of You (Official Music Video)" } ] },
                                  "ownerText": { "runs": [ { "text": "Ed Sheeran" } ] },
                                  "lengthText": { "simpleText": "4:23" }
                                }
                              },
                              {
                                "videoRenderer": {
                                  "videoId": "liTfD88dbCo",
                                  "title": { "simpleText": "Ed Sheeran - Shape of You (Lyrics)" },
                                  "longBylineText": { "runs": [ { "text": "7clouds" } ] }
                                }
                              }
                            ]
                          }
                        }
                      ]
                    }
                  }
                }
              }
            }
            """.trimIndent()
        ) as JsonObject
        val rows = parseVideoSearch(root)
        assertEquals(2, rows.size)
        assertEquals("JGwWNGJdvx8", rows[0].id)
        assertEquals("Ed Sheeran - Shape of You (Official Music Video)", rows[0].title)
        assertEquals("Ed Sheeran", rows[0].channel)
        assertEquals(4 * 60_000L + 23_000L, rows[0].durationMs)
        assertEquals("7clouds", rows[1].channel)
        assertNull(rows[1].durationMs)
    }
}
