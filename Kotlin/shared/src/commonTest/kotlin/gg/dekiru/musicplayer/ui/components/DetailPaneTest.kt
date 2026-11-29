package gg.dekiru.musicplayer.ui.components

import kotlin.test.Test
import kotlin.test.assertEquals

/** A two-pane detail page's info pane (the same numbers as the iOS DetailPageTests). */
class DetailPaneTest {
    @Test
    fun theInfoPaneGrowsInABigWindowButNotPastHalfItsHeight() {
        assertEquals(320f, detailInfoPaneWidth(860f, 700f))
        assertEquals(320f, detailInfoPaneWidth(1126f, 1000f))
        assertEquals(504f, detailInfoPaneWidth(1800f, 1200f))
        assertEquals(640f, detailInfoPaneWidth(3056f, 1400f))
        // Wide but short: the cover leaves room for the title and buttons under it.
        assertEquals(450f, detailInfoPaneWidth(3056f, 900f))
        assertEquals(320f, detailInfoPaneWidth(3056f, 500f))
        // Not measured: the height is not counted.
        assertEquals(640f, detailInfoPaneWidth(3056f, 0f))
    }
}
