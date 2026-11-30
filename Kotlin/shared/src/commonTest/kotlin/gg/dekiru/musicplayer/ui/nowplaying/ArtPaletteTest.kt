package gg.dekiru.musicplayer.ui.nowplaying

import gg.dekiru.musicplayer.ui.nowplaying.ArtPalette.Rgb
import gg.dekiru.musicplayer.ui.nowplaying.ArtPalette.Swatch
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The same cases as iOS `ArtPaletteTests`, so both apps pick the same colour. */
class ArtPaletteTest {

    /** Pixels in horizontal bands, 100 wide: (r, g, b, rows). */
    private fun image(vararg bands: IntArray): IntArray =
        bands.flatMap { (r, g, b, rows) -> List(rows * 100) { (0xFF shl 24) or (r shl 16) or (g shl 8) or b } }.toIntArray()

    @Test
    fun picksTheContrastingHighlightNotTheSecondCommonest() {
        // Like the SCREW UP cover: mostly red, dark shadows, a yellow highlight.
        val accent = ArtPalette.accentColor(image(intArrayOf(200, 45, 25, 55), intArrayOf(40, 15, 10, 30), intArrayOf(220, 210, 40, 15)))
        assertNotNull(accent)
        assertTrue(accent.green > 0.7, "should be the yellow")
        assertTrue(accent.blue < 0.3)
    }

    @Test
    fun smallSpecksAreIgnored() {
        assertNull(ArtPalette.accentColor(listOf(Swatch(Rgb(0.1, 0.15, 0.8), 0.99), Swatch(Rgb(0.95, 0.5, 0.1), 0.01))))
    }

    @Test
    fun greyOnlyArtHasNoAccent() {
        assertNull(ArtPalette.accentColor(image(intArrayOf(30, 30, 30, 60), intArrayOf(200, 200, 200, 40))))
    }

    @Test
    fun darkAccentIsBrightened() {
        val accent = ArtPalette.accentColor(listOf(Swatch(Rgb(0.9, 0.9, 0.9), 0.7), Swatch(Rgb(0.4, 0.05, 0.05), 0.3)))
        assertNotNull(accent)
        assertTrue(abs(accent.brightness - ArtPalette.DISPLAY_BRIGHTNESS) < 0.001)
        assertTrue(accent.red > accent.green)
    }

    // Synthetic covers, SAMPLE_SIZE square, as the app shrinks the real art to.

    private fun argb(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r shl 16) or (g shl 8) or b

    /** A square cover: [base] fills the image except the first [share] of pixels (a band), which are [band]. */
    private fun cover(base: Int, band: Int, share: Double, side: Int = ArtPalette.SAMPLE_SIZE): IntArray =
        IntArray(side * side) { if (it < (side * side * share).toInt()) band else base }

    private fun hueNear(accent: ArtPalette.Rgb?, hue: Double, tolerance: Double = 0.06): Boolean =
        accent != null && minOf(abs(accent.hue - hue), 1 - abs(accent.hue - hue)) <= tolerance

    @Test
    fun redOnBlackIsRedAtAnyShare() {
        for (share in listOf(0.03, 0.10, 0.20, 0.35)) {
            val accent = ArtPalette.accentColor(cover(argb(8, 8, 10), argb(210, 25, 30), share))
            assertTrue(hueNear(accent, 0.0), "red band $share of the cover: $accent")
            assertTrue(accent!!.brightness >= ArtPalette.DISPLAY_BRIGHTNESS - 1e-9)
        }
    }

    @Test
    fun darkRedOnBlackIsALiftedRed() {
        // A moody cover: near-black with deep reds that never get bright (the Punisher case).
        for (share in listOf(0.10, 0.20, 0.35)) {
            val accent = ArtPalette.accentColor(cover(argb(12, 10, 10), argb(70, 12, 14), share))
            assertTrue(hueNear(accent, 0.0), "dark red band $share of the cover: $accent")
            assertTrue(accent!!.brightness >= ArtPalette.DISPLAY_BRIGHTNESS - 1e-9)
        }
    }

    @Test
    fun darkRedWithBlackShadowsAndDarkRedMainStillGivesRed() {
        // Mostly deep red, black shadows, a smaller brighter red: no other hue, so the red still wins.
        val pixels = IntArray(1600) { if (it < 800) argb(90, 10, 12) else if (it < 1300) argb(10, 8, 8) else argb(180, 30, 30) }
        assertTrue(hueNear(ArtPalette.accentColor(pixels), 0.0))
    }

    @Test
    fun darkBlueCoverIsALiftedBlue() {
        val accent = ArtPalette.accentColor(cover(argb(5, 8, 20), argb(25, 60, 150), 0.3))
        assertTrue(hueNear(accent, 0.62, 0.05), "$accent")
        assertTrue(accent!!.brightness >= ArtPalette.DISPLAY_BRIGHTNESS - 1e-9)
    }

    @Test
    fun darkBlueOnlyCoverIsLiftedBlue() {
        // All dark blue, nothing brighter: a lifted blue beats the brand fallback being used by accident.
        val accent = ArtPalette.accentColor(cover(argb(4, 6, 16), argb(10, 24, 70), 0.4))
        assertTrue(hueNear(accent, 0.62, 0.06), "$accent")
    }

    @Test
    fun pastelCoverGivesAPastelAccent() {
        val accent = ArtPalette.accentColor(cover(argb(240, 235, 225), argb(240, 150, 180), 0.3))
        assertNotNull(accent)
        assertTrue(accent.saturation >= ArtPalette.MINIMUM_SATURATION)
    }

    @Test
    fun greyscaleCoverHasNoAccent() {
        assertNull(ArtPalette.accentColor(cover(argb(20, 20, 20), argb(200, 200, 200), 0.4)))
    }

    @Test
    fun greenOnBlackIsGreen() {
        assertTrue(hueNear(ArtPalette.accentColor(cover(argb(5, 8, 5), argb(30, 190, 60), 0.25)), 0.36, 0.06))
    }

    @Test
    fun accentFollowsAChangingSequenceOfCovers() {
        val covers = listOf(
            cover(argb(8, 8, 10), argb(210, 25, 30), 0.2) to 0.0, // red
            cover(argb(5, 8, 20), argb(25, 60, 150), 0.3) to 0.62, // blue
            cover(argb(5, 8, 5), argb(30, 190, 60), 0.25) to 0.36, // green
            cover(argb(12, 10, 10), argb(70, 12, 14), 0.2) to 0.0, // dark red
        )
        val accents = covers.map { (pixels, hue) -> ArtPalette.accentColor(pixels).also { assertTrue(hueNear(it, hue), "$hue: $it") } }
        assertTrue(accents.zipWithNext().all { (a, b) -> a != b })
    }

    @Test
    fun resolutionReportsWhyThereIsNoAccent() {
        assertEquals("noBitmap", resolveArtAccent(null).reason)
        val grey = resolveArtAccent(cover(argb(20, 20, 20), argb(200, 200, 200), 0.4))
        assertEquals("noSuitableColour", grey.reason)
        assertNull(grey.color)
        assertEquals(1600, grey.sampled)
        assertEquals("ok", resolveArtAccent(cover(argb(8, 8, 10), argb(210, 25, 30), 0.2)).reason)
    }

    @Test
    fun logLineHasIdentifiersAndNumbersOnly() {
        val red = resolveArtAccent(cover(argb(8, 8, 10), argb(255, 0, 0), 0.5))
        val line = artAccentLine("abc123", fromFile = false, red)
        assertTrue(line.startsWith("art accent: item=abc123 source=server result=#"), line)
        assertTrue(line.endsWith("reason=ok sampled=1600 dim=0.00"), line)
        assertEquals(
            "art accent: item=x source=file result=none reason=noBitmap sampled=0 dim=0.00",
            artAccentLine("x", fromFile = true, resolveArtAccent(null)),
        )
    }

    // Light covers: the backdrop is dimmed and the accent lightened to stand out from it (iOS `NowPlayingAccentTests`).

    private fun swatch(r: Double, g: Double, b: Double, share: Double) = Swatch(Rgb(r, g, b), share)

    @Test
    fun aDarkCoverIsNotDimmedAndKeepsItsAccent() {
        // Deep red on black.
        val swatches = listOf(swatch(0.03, 0.03, 0.03, 0.8), swatch(0.25, 0.02, 0.02, 0.2))
        val tone = ArtPalette.tone(swatches)
        assertEquals(0.0, tone.backdropDim)
        assertEquals(ArtPalette.accentColor(swatches), tone.accent)
    }

    @Test
    fun aPaleCoverIsDimmedUntilWhiteTextAndTheAccentReadOnIt() {
        // Cream with a small violet figure: the cover that showed the fault.
        val swatches = listOf(
            swatch(0.99, 0.98, 0.83, 0.72), swatch(0.69, 0.69, 0.54, 0.18),
            swatch(0.20, 0.20, 0.18, 0.07), swatch(0.50, 0.49, 0.95, 0.03),
        )
        val tone = ArtPalette.tone(swatches)
        assertTrue(tone.backdropDim >= 0.65)
        val reference = assertNotNull(ArtPalette.backdropReference(swatches))
        val backdrop = reference.mixed(ArtPalette.BACKDROP_COLOR, tone.backdropDim).luminance
        assertTrue(backdrop <= ArtPalette.MAXIMUM_BACKDROP_LUMINANCE)
        // White text on it: at least 6:1.
        assertTrue(1.05 / (backdrop + 0.05) >= 6)
        // The violet stands out from it, and is still violet (not washed out with white).
        val accent = assertNotNull(tone.accent)
        assertTrue((accent.luminance + 0.05) / (backdrop + 0.05) >= 3)
        assertTrue(accent.blue > accent.red)
        assertTrue(accent.saturation >= 0.4)
    }

    @Test
    fun aRedAccentOnALightCoverStaysRedOnADarkerBackdrop() {
        // White with red: a red is dark even at full brightness, and mixing white in made it peach.
        val swatches = listOf(swatch(0.98, 0.98, 0.98, 0.8), swatch(0.80, 0.18, 0.04, 0.2))
        val tone = ArtPalette.tone(swatches)
        val accent = assertNotNull(tone.accent)
        assertTrue(accent.red >= 0.95)
        assertTrue(accent.green <= 0.45)
        assertTrue(accent.saturation >= 0.55)
        // The backdrop is dimmed more than white text alone would need.
        assertTrue(tone.backdropDim > ArtPalette.backdropDim(swatches))
        val backdrop = ArtPalette.backdropReference(swatches)!!.mixed(ArtPalette.BACKDROP_COLOR, tone.backdropDim).luminance
        assertTrue((accent.luminance + 0.05) / (backdrop + 0.05) >= 2.5)
    }

    @Test
    fun theLighterOfTheAverageAndTheCommonestColourSetsTheDimming() {
        // Half black, half white: the commonest is black, but the blur is grey.
        val halves = listOf(swatch(0.0, 0.0, 0.0, 0.51), swatch(1.0, 1.0, 1.0, 0.49))
        assertTrue(ArtPalette.backdropDim(halves) > 0)
        // A white cover takes the most dimming there is.
        assertEquals(0.65, ArtPalette.backdropDim(listOf(swatch(1.0, 1.0, 1.0, 1.0))), 0.0001)
        assertEquals(0.0, ArtPalette.backdropDim(emptyList()))
    }

    @Test
    fun luminanceIsTheWCAGOne() {
        assertEquals(1.0, Rgb(1.0, 1.0, 1.0).luminance, 0.0001)
        assertEquals(0.0, Rgb(0.0, 0.0, 0.0).luminance, 0.0001)
        assertEquals(0.2126, Rgb(1.0, 0.0, 0.0).luminance, 0.0001)
    }

    @Test
    fun dimAndAccentMatchTheReferenceTable() {
        // (the colour the blur is taken to be, the accent as picked) -> the dim and the accent to two decimals.
        // The same swatches give the same on iOS: both platforms must land on these.
        class Row(val name: String, val reference: Rgb, val picked: Rgb, val dim: Double, val accent: Rgb)
        val rows = listOf(
            Row("cream, violet", Rgb(0.99, 0.98, 0.83), Rgb(0.50, 0.49, 0.95), 0.75, Rgb(0.53, 0.52, 1.00)),
            Row("white, red", Rgb(0.98, 0.98, 0.98), Rgb(0.80, 0.18, 0.04), 0.80, Rgb(1.00, 0.22, 0.05)),
            Row("red, red", Rgb(0.73, 0.16, 0.03), Rgb(0.80, 0.18, 0.04), 0.40, Rgb(1.00, 0.22, 0.05)),
            Row("pink, rose", Rgb(0.98, 0.79, 0.85), Rgb(0.85, 0.50, 0.62), 0.60, Rgb(1.00, 0.59, 0.73)),
            Row("sky blue, cyan", Rgb(0.10, 0.67, 0.92), Rgb(0.12, 0.65, 0.80), 0.45, Rgb(0.15, 0.81, 1.00)),
            Row("white, blue", Rgb(1.0, 1.0, 1.0), Rgb(0.1, 0.2, 0.8), 0.85, Rgb(0.34, 0.44, 1.00)),
        )
        val near = 0.005 + 1e-9 // two decimals
        for (row in rows) {
            // The reference as the commonest colour, the accent as the one vivid colour, and a little
            // black so the average is darker than the commonest and the reference is exactly that.
            val swatches = listOf(Swatch(row.reference, 0.90), swatch(0.0, 0.0, 0.0, 0.05), Swatch(row.picked, 0.05))
            assertEquals(row.reference, ArtPalette.backdropReference(swatches), row.name)
            val picked = assertNotNull(ArtPalette.accentColor(swatches), row.name)
            assertTrue(abs(picked.red - row.picked.red) < 1e-9 && abs(picked.green - row.picked.green) < 1e-9 && abs(picked.blue - row.picked.blue) < 1e-9, "${row.name}: picked $picked")
            val tone = ArtPalette.tone(swatches)
            assertEquals(row.dim, tone.backdropDim, 1e-9, "${row.name}: dim")
            val accent = assertNotNull(tone.accent, row.name)
            assertTrue(
                abs(accent.red - row.accent.red) <= near && abs(accent.green - row.accent.green) <= near && abs(accent.blue - row.accent.blue) <= near,
                "${row.name}: accent $accent, expected ${row.accent}",
            )
        }
    }

    @Test
    fun resolutionCarriesTheToneAndTheLogLineSaysTheDim() {
        // Mostly white with a red band: dimmed, and the red made as bright as it goes.
        val light = resolveArtAccent(cover(argb(250, 250, 250), argb(204, 46, 10), 0.2))
        assertEquals(ArtPalette.tone(cover(argb(250, 250, 250), argb(204, 46, 10), 0.2)), ArtPalette.Tone(light.color, light.dim))
        assertTrue(light.dim > 0.65)
        assertTrue(artAccentLine("abc", fromFile = false, light).endsWith(" sampled=1600 dim=0.80"), artAccentLine("abc", fromFile = false, light))
        // A dark cover: no dimming, and the accent as picked.
        val dark = resolveArtAccent(cover(argb(8, 8, 10), argb(210, 25, 30), 0.2))
        assertEquals(0.0, dark.dim)
        assertEquals(ArtPalette.accentColor(cover(argb(8, 8, 10), argb(210, 25, 30), 0.2)), dark.color)
    }
}
