package gg.dekiru.musicplayer.ui.nowplaying

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The docked mini player keeps its seek bar for bars with room for it. */
class MiniPlayerLayoutTest {
    @Test
    fun theSeekBarNeedsAWideWindowAndRoomInTheBar() {
        // A 600 dp window beside the 80 dp rail: no room for a title and a slider.
        assertFalse(MiniPlayerLayout.showsSeekBar(wideWindow = true, barWidth = 520f))
        assertFalse(MiniPlayerLayout.showsSeekBar(wideWindow = true, barWidth = 679f))
        assertTrue(MiniPlayerLayout.showsSeekBar(wideWindow = true, barWidth = 680f))
        // An expanded window beside the 240 dp sidebar always has it.
        assertTrue(MiniPlayerLayout.showsSeekBar(wideWindow = true, barWidth = 1024f - 240f))
        // Compact never does, whatever its width.
        assertFalse(MiniPlayerLayout.showsSeekBar(wideWindow = false, barWidth = 900f))
    }
}
