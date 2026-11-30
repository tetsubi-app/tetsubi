package gg.dekiru.musicplayer.ui.nowplaying

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The store the backdrop, Now Playing and the mini player share: one answer per picture, worked out once. */
class ArtToneStoreTest {
    private val tone = ArtPalette.Tone(ArtPalette.Rgb(1.0, 0.2, 0.1), 0.4)

    @Test
    fun aPictureIsWorkedOutOnceHoweverManyAsk() = runTest {
        val store = ArtToneStore()
        var worked = 0
        val answers = List(3) { async { store.tone("a") { worked++; delay(10); tone } } }.awaitAll()
        assertEquals(listOf(tone, tone, tone), answers)
        assertEquals(1, worked)
        assertEquals(tone, store.cached("a"))
        assertEquals(tone, store.tone("a") { error("already known") })
    }

    @Test
    fun aPictureThatCannotBeHadIsNotRememberedAndIsTriedAgain() = runTest {
        val store = ArtToneStore()
        assertNull(store.tone("a") { null })
        assertNull(store.cached("a"))
        assertNull(store.cached(null))
        assertEquals(tone, store.tone("a") { tone })
    }

    @Test
    fun onlyTheLastFewAreKept() = runTest {
        val store = ArtToneStore()
        for (i in 0..ArtToneStore.KEPT) store.tone("p$i") { tone }
        assertNull(store.cached("p0"))
        assertEquals(tone, store.cached("p1"))
        assertEquals(tone, store.cached("p${ArtToneStore.KEPT}"))
    }
}
