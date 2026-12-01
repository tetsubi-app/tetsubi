package gg.dekiru.musicplayer.android.widget

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The widget's measurements for its real size: it grows with the cells and nothing spills over. */
class WidgetLayoutTest {

    /** Everything in the small layout fits inside the widget. */
    private fun assertSmallFits(width: Float, height: Float, fontScale: Float = 1f) {
        val l = WidgetLayout.of(width, height, fontScale)
        assertFalse(l.medium, "$width×$height")
        assertTrue(l.padding * 2 + l.art + l.gap + l.play <= width + 0.01f, "row fits $width×$height: $l")
        val text = l.titleSp * fontScale * WidgetLayout.LINE + (if (l.showTimes) l.timesSp * fontScale * WidgetLayout.LINE else 0f)
        assertTrue(l.padding * 2 + l.art + l.gap + text <= height + 0.01f, "column fits $width×$height: $l")
    }

    /** Everything in the medium layout fits inside the widget. */
    private fun assertMediumFits(width: Float, height: Float, fontScale: Float = 1f, skips: Boolean = true, phone: Boolean = false) {
        val l = WidgetLayout.of(width, height, fontScale, skips, phone)
        assertTrue(l.medium, "$width×$height")
        assertTrue(l.padding * 2 + l.art <= height + 0.01f, "art fits $width×$height: $l")
        val column = width - 2 * l.padding - l.art - l.gap
        val buttons = if (skips) l.play + 2 * l.skip + 2 * l.buttonGap else l.play
        assertTrue(buttons <= column + 0.01f, "buttons fit $width×$height: $l")
        val lines = l.titleSp * fontScale * WidgetLayout.LINE +
            (if (l.showArtist) l.secondarySp * fontScale * WidgetLayout.LINE else 0f) +
            (if (l.showAlbum) l.secondarySp * fontScale * WidgetLayout.LINE else 0f) +
            (if (l.showTimes) l.timesSp * fontScale * WidgetLayout.LINE else 0f) +
            (if (l.showDuration) l.timesSp * fontScale * WidgetLayout.LINE else 0f)
        assertTrue(lines + l.play <= height - 2 * l.padding + 0.01f, "lines fit $width×$height: $l")
    }

    @Test
    fun aBigSquareCellGetsBigArtAndText() {
        // The Pad's 2×2: about 256 dp square.
        val l = WidgetLayout.of(256f, 256f)
        assertFalse(l.medium)
        // The art fills it; room for everything under the title (artist, album, finish), no duration.
        assertTrue(l.showArtist && l.showAlbum && l.showTimes, "all lines: $l")
        assertFalse(l.showDuration)
        assertTrue(l.titleSp >= 18f, "title ${l.titleSp}")
        assertTrue(l.play >= 60f, "button ${l.play}")
        assertTrue(l.showTimes)
        assertSmallFits(256f, 256f)
    }

    @Test
    fun aPhonesSmallWidgetStaysAsBefore() {
        val l = WidgetLayout.of(110f, 110f)
        assertFalse(l.medium)
        assertEquals(13f, l.titleSp)
        assertSmallFits(110f, 110f)
        assertSmallFits(150f, 150f)
        assertSmallFits(180f, 120f)
        assertSmallFits(120f, 180f)
        // Large text.
        assertSmallFits(110f, 110f, fontScale = 1.3f)
    }

    @Test
    fun wideIsMedium() {
        assertTrue(WidgetLayout.of(250f, 110f).medium)
        assertTrue(WidgetLayout.of(512f, 256f).medium)
        // A big square or a narrow strip stays small.
        assertFalse(WidgetLayout.of(256f, 256f).medium)
        assertFalse(WidgetLayout.of(180f, 100f).medium)
    }

    @Test
    fun aBigMediumHasTheArtTheFullHeightAndEveryLine() {
        // The Pad's 4×2.
        val l = WidgetLayout.of(512f, 256f)
        assertEquals(256f - 2 * l.padding, l.art, 0.01f)
        assertTrue(l.showArtist && l.showAlbum && l.showTimes)
        assertTrue(l.titleSp >= 20f)
        assertMediumFits(512f, 256f)
    }

    @Test
    fun aShortMediumLeavesOutTheAlbumFirst() {
        val l = WidgetLayout.of(250f, 110f)
        assertTrue(l.showArtist)
        assertFalse(l.showAlbum)
        assertMediumFits(250f, 110f)
        assertMediumFits(250f, 110f, skips = false)
        assertMediumFits(300f, 130f)
        assertMediumFits(360f, 180f)
        assertMediumFits(250f, 110f, fontScale = 1.3f)
    }

    @Test
    fun phonesAndTabletsAreToldApartByTheWidgetAndTheDevice() {
        // Phones: the reported 394 dp 4×2, and the narrowest common phone.
        assertTrue(WidgetLayout.isPhone(394f, 394))
        assertTrue(WidgetLayout.isPhone(360f, 360))
        // The Pad's 4×2 is only 512 dp wide, but it's a tablet.
        assertFalse(WidgetLayout.isPhone(512f, 800))
        // Any widget this wide keeps the tablet's layout.
        assertFalse(WidgetLayout.isPhone(600f, 411))
    }

    @Test
    fun aPhonesMediumHasSmallerTextAndEveryLine() {
        val tablet = WidgetLayout.of(394f, 190f)
        val l = WidgetLayout.of(394f, 190f, phone = true)
        assertTrue(l.medium && l.twoLineTimes)
        // Stepped down from the tablet's sizes for the same widget, to at most 16, 14 and 12 sp.
        assertTrue(l.titleSp < tablet.titleSp && l.secondarySp < tablet.secondarySp && l.timesSp < tablet.timesSp, "$l vs $tablet")
        assertEquals(16f, l.titleSp)
        assertEquals(14f, l.secondarySp)
        assertEquals(12f, l.timesSp)
        // Title, artist, album, duration and finish time all beside the art.
        assertTrue(l.showArtist && l.showAlbum && l.showDuration && l.showTimes, "$l")
        assertMediumFits(394f, 190f, phone = true)
        assertMediumFits(360f, 170f, phone = true)
        assertTrue(WidgetLayout.of(360f, 170f, phone = true).let { it.showAlbum && it.showDuration && it.showTimes })
        assertMediumFits(360f, 150f, phone = true)
        assertMediumFits(300f, 120f, phone = true)
        assertMediumFits(394f, 190f, fontScale = 1.3f, phone = true)
        // The text column at 360 dp still holds "Duration: 1h 45m 05s" at 12 sp (about 0.6 em a character).
        val narrow = WidgetLayout.of(360f, 170f, phone = true)
        val column = 360f - 2 * narrow.padding - narrow.art - narrow.gap
        assertTrue("Duration: 1h 45m 05s".length * narrow.timesSp * 0.6f <= column, "column $column: $narrow")
    }

    @Test
    fun aPhonesMediumShowsTheTimesOnTwoLinesAndKeepsTheFinishTimeWhenShort() {
        val both = listOf("Duration: 24m 10s", "Ends: 09:48")
        assertEquals(both, WidgetLayout.of(394f, 190f, phone = true).mediumTimes(both))
        // Paused with the app closed: only the duration.
        assertEquals(listOf("Duration: 24m 10s"), WidgetLayout.of(394f, 190f, phone = true).mediumTimes(listOf("Duration: 24m 10s")))
        // Short of room: the duration's line goes before the finish time's.
        val short = WidgetLayout.of(394f, 190f, phone = true).copy(showDuration = false)
        assertEquals(listOf("Ends: 09:48"), short.mediumTimes(both))
        // A tablet with room beside the art: the one line.
        val line = listOf("Duration: 24m 10s   Ends: 09:48")
        val wide = WidgetLayout.of(700f, 256f)
        assertFalse(wide.twoLineTimes || wide.showDuration)
        assertEquals(line, wide.mediumTimes(line))
        assertEquals(emptyList(), wide.copy(showTimes = false).mediumTimes(line))
        // A tablet whose column is too narrow for both: a line each, so the finish time is never cut off.
        val narrow = WidgetLayout.of(512f, 256f)
        assertTrue(narrow.twoLineTimes && narrow.showDuration && narrow.showTimes, "$narrow")
        assertEquals(both, narrow.mediumTimes(both))
    }

    @Test
    fun aTabletsMediumKeepsItsTypeModestAndTheTimesAtTheSystemsSize() {
        // The Pad Mini's 4x2 as it is really laid out (615 x 291, text 1.27 times as tall).
        val l = WidgetLayout.of(615f, 291f, fontScale = 1.27f, line = 1.33f)
        assertEquals(24f, l.titleSp)
        assertEquals(16f, l.secondarySp)
        assertEquals(WidgetLayout.SYSTEM_TEXT_SP, l.timesSp)
        // Title, artist, album, the duration and the finish time all show.
        assertTrue(l.showArtist && l.showAlbum && l.showDuration && l.showTimes, "$l")
        val lines = (l.titleSp + 2 * l.secondarySp + 2 * l.timesSp) * 1.27f * 1.33f
        assertTrue(lines + l.play <= l.art, "lines $lines + play ${l.play} in art ${l.art}")
    }

    @Test
    fun aFontWithTallerLinesKeepsFewerLinesSoTheButtonsFit() {
        // The Pad Mini's 4x2 as its launcher reported it in landscape, with its own font (about 1.6 a line).
        val usual = WidgetLayout.of(483f, 178f)
        assertTrue(usual.showArtist && usual.showAlbum && usual.showTimes)
        val tall = WidgetLayout.of(483f, 178f, line = 1.7f)
        // Whatever is kept fits above the buttons, in the art's height.
        val lines = tall.titleSp * 1.7f + (if (tall.showArtist) tall.secondarySp * 1.7f else 0f) +
            (if (tall.showAlbum) tall.secondarySp * 1.7f else 0f) + (if (tall.showTimes) tall.timesSp * 1.7f else 0f)
        assertTrue(lines + tall.play <= tall.art, "lines $lines + play ${tall.play} in art ${tall.art}")
        assertFalse(tall.showAlbum, "the album line goes first")
        assertTrue(tall.showArtist)
    }

    @Test
    fun theLineFactorComesFromTheFontWithinReason() {
        assertEquals(1.6f, WidgetLayout.lineFactor(top = -110f, bottom = 50f, textSize = 100f), 0.001f)
        assertEquals(1.2f, WidgetLayout.lineFactor(top = -80f, bottom = 20f, textSize = 100f), 0.001f)
        assertEquals(2.2f, WidgetLayout.lineFactor(top = -300f, bottom = 100f, textSize = 100f), 0.001f)
        assertEquals(WidgetLayout.LINE, WidgetLayout.lineFactor(top = -1f, bottom = 1f, textSize = 0f), 0.001f)
    }

    @Test
    fun aLauncherThatDrawsAtItsOwnDensityGivesMoreRoomAndBiggerText() {
        // The Pad Mini (HyperOS): density 2.8125, and in the widget's options hostDpr 2.86875 and effectiveDpr 3.642857.
        val scale = WidgetLayout.hostScale(2.8125f, 2.8687499f, 3.642857f)
        assertEquals(1.295f, scale.units, 0.001f)
        assertEquals(1.270f, scale.text, 0.001f)
        // Its 4x2, reported as 475 x 225, is about 615 x 291 to lay out.
        assertEquals(615f, 475f * scale.units, 1f)
        assertEquals(291f, 225f * scale.units, 1f)
        // Laid out for that, with the text that much taller, everything kept fits in the art's height.
        val l = WidgetLayout.of(475f * scale.units, 225f * scale.units, fontScale = scale.text, line = 1.33f)
        assertTrue(l.medium)
        val lines = (l.titleSp + (if (l.showArtist) l.secondarySp else 0f) + (if (l.showAlbum) l.secondarySp else 0f) +
            (if (l.showTimes) l.timesSp else 0f)) * scale.text * 1.33f
        assertTrue(lines + l.play <= l.art, "lines $lines + play ${l.play} in art ${l.art}")
        // The art takes the height there really is (291 less the padding), not the 180 the reported height gave.
        assertTrue(l.art > 230f, "art ${l.art}")
        // A launcher that says nothing, or nonsense, changes nothing.
        assertEquals(WidgetLayout.Companion.HostScale(), WidgetLayout.hostScale(2.8125f, null, null))
        assertEquals(WidgetLayout.Companion.HostScale(), WidgetLayout.hostScale(2.8125f, 2.8f, 0f))
        assertEquals(WidgetLayout.Companion.HostScale(), WidgetLayout.hostScale(2.8125f, 0.1f, 30f))
    }

    @Test
    fun theArtsCornersFollowTheWidgetsRoundInsideIt() {
        // The Pad Mini: the system's widget corner is 17.7 dp and the art sits 26 inside it, so the art's
        // corner is as small as it goes; it was 24 (a tenth of its side), rounder than the widget's own.
        val pad = WidgetLayout.of(615f, 291f, fontScale = 1.27f, line = 1.33f, corner = 17.7f)
        assertEquals(WidgetLayout.MIN_ART_CORNER, pad.artCorner)
        assertEquals(WidgetLayout.MIN_ART_CORNER / pad.art, pad.artShare, 0.0001f)
        // A rounder widget with the art closer in: the widget's radius less the gap.
        assertEquals(12f, WidgetLayout.insetCorner(outer = 28f, inset = 16f))
        val phone = WidgetLayout.of(394f, 190f, phone = true, corner = 28f)
        assertEquals(28f - phone.padding, phone.artCorner, 0.001f)
        // Never rounder than a tenth of the art's side.
        val tiny = WidgetLayout.of(250f, 110f, corner = 60f)
        assertTrue(tiny.artCorner <= tiny.art * WidgetLayout.ART_CORNER + 0.001f)
        // The small widget's picture fills it: its corners are the widget's own.
        val small = WidgetLayout.of(256f, 256f, corner = 16f)
        assertEquals(16f / 256f, small.artShare, 0.0001f)
    }

    @Test
    fun aBigSmallWidgetKeepsTheSameModestTypeAsTheMedium() {
        // The Pad Mini's 2x2 beside its 4x2: the same sizes for the same lines.
        val small = WidgetLayout.of(291f, 291f, fontScale = 1.27f, line = 1.33f)
        val medium = WidgetLayout.of(615f, 291f, fontScale = 1.27f, line = 1.33f)
        assertFalse(small.medium)
        assertEquals(medium.titleSp, small.titleSp)
        assertEquals(medium.secondarySp, small.secondarySp)
        assertEquals(WidgetLayout.SYSTEM_TEXT_SP, small.timesSp)
    }
}
