package gg.dekiru.musicplayer.data.models

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** "How long have you got?": the windows, the rounding, the order and the wording (the same cases as iOS). */
class LengthSearchTest {

    private val fifteen = LengthSearch.presets[0]
    private val thirty = LengthSearch.presets[1]
    private val hour = LengthSearch.presets[3]

    private fun album(id: String, seconds: Long?, name: String = id) =
        JellyfinAlbum(id = id, name = name, albumArtists = listOf(JellyfinPerson(name = "Band")), runTimeTicks = seconds?.let { it * 10_000_000 })

    private fun playlist(id: String, seconds: Long, name: String = id) = JellyfinPlaylist(id = id, name = name, runTimeTicks = seconds * 10_000_000)

    @Test
    fun theWindows() {
        assertEquals(
            listOf(Triple(15, 10, 20), Triple(30, 25, 35), Triple(45, 38, 52), Triple(60, 52, 68), Triple(90, 75, 105)),
            LengthSearch.presets.map { Triple(it.target, it.min, it.max) },
        )
        assertTrue(LengthSearch.presets.none { it.custom })
        assertEquals(LengthWindow(32, 29, 35, custom = true), LengthSearch.custom(32))
        // The slider's ends.
        assertEquals(LengthWindow(5, 2, 8, custom = true), LengthSearch.custom(1))
        assertEquals(LengthWindow(120, 117, 123, custom = true), LengthSearch.custom(500))
        // A custom 30 is not the 30 min button.
        assertFalse(LengthSearch.custom(30) == thirty)
    }

    @Test
    fun roundsToTheNearestMinuteHalvesUp() {
        assertEquals(24, LengthSearch.minutes(24 * 60 + 29))
        assertEquals(25, LengthSearch.minutes(24 * 60 + 30))
        assertEquals(35, LengthSearch.minutes(35 * 60 + 29))
        assertEquals(36, LengthSearch.minutes(35 * 60 + 30))
        assertEquals(0, LengthSearch.minutes(29))
        assertEquals(1, LengthSearch.minutes(30))
    }

    @Test
    fun bothEndsOfTheWindowAreIn() {
        assertFalse(LengthSearch.contains(thirty, 24 * 60 + 29))
        assertTrue(LengthSearch.contains(thirty, 24 * 60 + 30), "24m30s is 25")
        assertTrue(LengthSearch.contains(thirty, 35 * 60 + 29))
        assertFalse(LengthSearch.contains(thirty, 35 * 60 + 30), "35m30s is 36")
        assertTrue(LengthSearch.contains(LengthSearch.custom(32), 29 * 60L))
        assertTrue(LengthSearch.contains(LengthSearch.custom(32), 35 * 60L))
        assertFalse(LengthSearch.contains(LengthSearch.custom(32), 36 * 60L))
    }

    @Test
    fun nothingWithoutALengthIsIncluded() {
        assertFalse(LengthSearch.contains(LengthSearch.custom(5), 0))
        val found = LengthSearch.albums(listOf(album("none", null), album("zero", 0), album("ok", 15 * 60)), fifteen)
        assertEquals(listOf("ok"), found.map { it.id })
        assertEquals(1, LengthSearch.count(listOf(0L, 15 * 60L, 40 * 60L), fifteen))
    }

    @Test
    fun nearestFirstThenByNameThenById() {
        val found = LengthSearch.albums(
            listOf(
                album("far", 34 * 60),
                album("z", 31 * 60, name = "beta"),
                album("out", 40 * 60),
                album("y", 29 * 60, name = "Alpha"),
                album("exact", 30 * 60),
                album("b", 29 * 60, name = "alpha"),
                album("a", 31 * 60, name = "ALPHA"),
                album("near", 30 * 60 + 20),
            ),
            thirty,
        )
        // 0 s, 20 s, then the four a minute away: the alphas (any case) by ID, then beta; 4 minutes last.
        assertEquals(listOf("exact", "near", "a", "b", "y", "z", "far"), found.map { it.id })
    }

    @Test
    fun playlistsFollowTheSameRule() {
        val found = LengthSearch.playlists(listOf(playlist("long", 70 * 60), playlist("b", 61 * 60), playlist("a", 58 * 60), playlist("empty", 0)), hour)
        assertEquals(listOf("b", "a"), found.map { it.id })
    }

    @Test
    fun aMultiDiscAlbumIsAsLongAsAllItsDiscs() {
        val merged = DiscGrouping.merge(
            listOf(
                album("d1", 14 * 60, name = "Mellon Collie (Disc 1)"),
                album("single", 15 * 60, name = "Gish"),
                album("d2", 15 * 60 + 40, name = "Mellon Collie (Disc 2)"),
            ),
        )
        val set = merged.first()
        assertEquals("Mellon Collie", set.displayName)
        assertEquals(29 * 60 + 40, set.totalDurationSeconds)
        assertEquals(15 * 60, merged.last().totalDurationSeconds)
        // Each disc alone is about 15 minutes; the album is about 30.
        assertEquals(listOf("single"), LengthSearch.albums(merged, fifteen).map { it.id })
        assertEquals(listOf("d1"), LengthSearch.albums(merged, thirty).map { it.id })
        assertEquals("30 min", LengthSearch.lengthText(set.totalDurationSeconds))
    }

    @Test
    fun anAlbumsLengthFallsBackToItsTracksTotal() {
        val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
        fun decode(text: String) = json.decodeFromString(JellyfinAlbum.serializer(), text)
        assertEquals(1800, decode("""{"Id":"a","CumulativeRunTimeTicks":18000000000}""").durationSeconds)
        assertEquals(1800, decode("""{"Id":"a","RunTimeTicks":0,"CumulativeRunTimeTicks":18000000000}""").durationSeconds)
        assertEquals(60, decode("""{"Id":"a","RunTimeTicks":600000000,"CumulativeRunTimeTicks":18000000000}""").durationSeconds)
        assertEquals(0, decode("""{"Id":"a"}""").durationSeconds)
    }

    @Test
    fun lengthText() {
        assertEquals("29 min", LengthSearch.lengthText(29 * 60))
        assertEquals("29 min", LengthSearch.lengthText(29 * 60 + 29))
        assertEquals("30 min", LengthSearch.lengthText(29 * 60 + 30))
        assertEquals("59 min", LengthSearch.lengthText(59 * 60))
        assertEquals("1h", LengthSearch.lengthText(59 * 60 + 30))
        assertEquals("1h", LengthSearch.lengthText(3600))
        assertEquals("1h 4m", LengthSearch.lengthText(64 * 60))
        assertEquals("2h", LengthSearch.lengthText(7200))
        assertEquals("2h 3m", LengthSearch.lengthText(7200 + 170))
    }

    @Test
    fun pillsAndTitles() {
        assertEquals(listOf("15 min", "30 min", "45 min", "1 hour", "90 min"), LengthSearch.presets.map(LengthSearch::pillLabel))
        assertEquals(
            listOf("About 15 minutes", "About 30 minutes", "About 45 minutes", "About 1 hour", "About 90 minutes"),
            LengthSearch.presets.map(LengthSearch::pageTitle),
        )
        assertEquals("32 min", LengthSearch.pillLabel(LengthSearch.custom(32)))
        assertEquals("32 minutes", LengthSearch.pageTitle(LengthSearch.custom(32)))
        assertEquals("60 min", LengthSearch.pillLabel(LengthSearch.custom(60)))
        assertEquals("60 minutes", LengthSearch.pageTitle(LengthSearch.custom(60)))
        assertEquals("Other…", LengthSearch.OTHER)
        assertEquals("How long have you got?", LengthSearch.SECTION_TITLE)
        assertEquals("Surprise me", LengthSearch.SURPRISE)
    }

    @Test
    fun summaryLine() {
        assertEquals("25 to 35 min", LengthSearch.rangeText(thirty))
        assertEquals("14 albums · 2 playlists · 25 to 35 min", LengthSearch.summary(14, 2, thirty))
        assertEquals("1 album · 1 playlist · 25 to 35 min", LengthSearch.summary(1, 1, thirty))
        assertEquals("3 albums · 10 to 20 min", LengthSearch.summary(3, 0, fifteen))
        assertEquals("2 playlists · 52 to 68 min", LengthSearch.summary(0, 2, hour))
        assertEquals("29 to 35 min", LengthSearch.summary(0, 0, LengthSearch.custom(32)))
    }

    @Test
    fun emptyAndSliderWording() {
        assertEquals("Nothing between 10 and 20 minutes.", LengthSearch.emptyMessage(fifteen))
        assertEquals("Nothing between 29 and 35 minutes.", LengthSearch.emptyMessage(LengthSearch.custom(32)))
        assertEquals("I have 32 minutes", LengthSearch.sheetTitle(32))
        assertEquals("Shows 29 to 35 min, nearest first", LengthSearch.sheetCaption(32))
        assertEquals("Show 9 albums", LengthSearch.showButton(9))
        assertEquals("Show 1 album", LengthSearch.showButton(1))
        assertEquals("Nothing that long", LengthSearch.showButton(0))
    }
}
