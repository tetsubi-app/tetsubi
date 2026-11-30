package gg.dekiru.musicplayer.ui.nowplaying

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Picks an accent colour from album art for Now Playing's progress line: a
 * vivid colour that stands out against the art's main colour (the yellow
 * highlight on mostly-red art). A port of iOS `ArtPalette`; [MINIMUM_BRIGHTNESS]
 * is 0.15 on both, so dark covers still get an accent.
 */
object ArtPalette {

    /** An sRGB colour, each channel 0..1. */
    data class Rgb(val red: Double, val green: Double, val blue: Double) {
        /** HSB brightness, 0..1. */
        val brightness: Double get() = max(red, max(green, blue))

        /** HSB saturation, 0 (grey) .. 1 (pure colour). */
        val saturation: Double
            get() = brightness.let { top -> if (top == 0.0) 0.0 else (top - min(red, min(green, blue))) / top }

        /** HSB hue, 0..1 (red = 0, green ≈ 0.33, blue ≈ 0.67). */
        val hue: Double
            get() {
                val top = brightness
                val range = top - min(red, min(green, blue))
                if (range <= 0) return 0.0
                var h = when (top) {
                    red -> (green - blue) / range
                    green -> 2 + (blue - red) / range
                    else -> 4 + (red - green) / range
                }
                h /= 6
                return if (h < 0) h + 1 else h
            }

        /** How far apart two hues are round the colour wheel: 0 (same) .. 1 (opposite). */
        fun hueDistance(other: Rgb): Double {
            val d = abs(hue - other.hue)
            return min(d, 1 - d) * 2
        }

        /** Relative luminance as WCAG defines it: 0 (black) .. 1 (white). */
        val luminance: Double
            get() {
                fun linear(c: Double) = if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
                return 0.2126 * linear(red) + 0.7152 * linear(green) + 0.0722 * linear(blue)
            }

        /** This colour with [amount] (0..1) of [other] mixed in, as drawing [other] over it at that opacity. */
        fun mixed(other: Rgb, amount: Double): Rgb =
            Rgb(red + (other.red - red) * amount, green + (other.green - green) * amount, blue + (other.blue - blue) * amount)

        /** The same hue, lifted to at least [minimum] brightness. */
        fun brightened(minimum: Double): Rgb {
            val top = brightness
            if (top <= 0 || top >= minimum) return this
            val k = minimum / top
            return Rgb(red * k, green * k, blue * k)
        }
    }

    /** A colour in the image and the share of the image it covers (0..1). */
    data class Swatch(val color: Rgb, val share: Double)

    /** Side length the art is shrunk to before counting. */
    const val SAMPLE_SIZE = 40
    /** Smallest share of the image a colour needs to be picked (ignores specks). */
    const val MINIMUM_SHARE = 0.02
    /**
     * Colours greyer or darker than this aren't picked. Brightness is low (0.15, as on iOS; it was 0.3) because the pick is
     * lifted to [DISPLAY_BRIGHTNESS] anyway: a moody red/black cover has no red above 0.3 and got no accent.
     */
    const val MINIMUM_SATURATION = 0.3
    const val MINIMUM_BRIGHTNESS = 0.15
    /** The picked colour is lifted to at least this brightness so it shows up. */
    const val DISPLAY_BRIGHTNESS = 0.8
    /** Number of hue families vivid colours are grouped into (30° each). */
    const val HUE_FAMILIES = 12

    /** The accent from ARGB pixels (any size; Now Playing passes the art shrunk to 40×40). Null if none suits. */
    fun accentColor(argb: IntArray): Rgb? = accentColor(swatches(argb))

    /**
     * Picks the accent from swatches listed most common first. Vivid swatches
     * are grouped by hue first, so a colour split over many shades counts as
     * one; then the family that best combines contrast with the main colour,
     * vividness and size wins.
     */
    fun accentColor(swatches: List<Swatch>): Rgb? {
        val main = swatches.firstOrNull()?.color ?: return null
        val vivid = swatches.drop(1).filter {
            it.color.saturation >= MINIMUM_SATURATION && it.color.brightness >= MINIMUM_BRIGHTNESS
        }
        val families = vivid.groupBy { (it.color.hue * HUE_FAMILIES).toInt() % HUE_FAMILIES }.values.map { members ->
            val share = members.sumOf { it.share }
            fun avg(channel: (Rgb) -> Double) = members.sumOf { channel(it.color) * it.share } / share
            Swatch(Rgb(avg { it.red }, avg { it.green }, avg { it.blue }), share)
        }
        val best = families.filter { it.share >= MINIMUM_SHARE }.maxByOrNull { score(it, main) }
        return best?.color?.brightened(DISPLAY_BRIGHTNESS)
    }

    /** Contrast with the main colour counts most; vividness next; size only a little. */
    fun score(swatch: Swatch, main: Rgb): Double {
        val c = swatch.color
        val contrast = (1 - main.saturation) + main.saturation * c.hueDistance(main)
        return contrast * contrast * c.saturation * c.brightness * sqrt(swatch.share)
    }

    // Light covers

    /**
     * What a cover asks of the screen behind and around it: the accent, and how much the blurred
     * cover behind the pages must be dimmed. A port of iOS `ArtPalette.Tone`, with the same numbers.
     */
    data class Tone(
        /** The accent, already lightened where the dimmed backdrop needs it. Null: none (brand blue). */
        val accent: Rgb?,
        /** Opacity (0..[MAXIMUM_BACKDROP_DIM]) of the app's navy drawn over the blurred cover. 0 for a dark cover. */
        val backdropDim: Double,
    )

    /** The app's background navy, which the backdrop is dimmed with. */
    val BACKDROP_COLOR = Rgb(0.0, 11.0 / 255, 37.0 / 255)
    /**
     * The blurred cover behind the pages is dimmed until it is no lighter than this (a grey of about
     * 38%), so white text keeps at least 6:1 on it and a coloured accent can reach 3:1 without
     * turning white. The app is dark only: a pale cover otherwise makes a pale backdrop, and the
     * white titles, grey captions and the accent all fade into it.
     */
    const val MAXIMUM_BACKDROP_LUMINANCE = 0.12
    const val MAXIMUM_BACKDROP_DIM = 0.85
    /** Dimming and lightening go in steps of this, so both platforms land on the same value. */
    const val TONE_STEP = 0.05
    /** On a dimmed backdrop the accent should have this contrast with it. */
    const val ACCENT_CONTRAST = 3.0
    /**
     * The most white ever mixed into an accent. Little, and only as a last resort: white takes the
     * colour out (a red turned peach), so the accent is first made as bright as its hue goes and the
     * backdrop dimmed further.
     */
    const val MAXIMUM_ACCENT_LIFT = 0.25

    /**
     * The colour the blurred cover is taken to be: its average, or its commonest colour where that
     * is lighter (a pale cover with a dark figure blurs to mostly the pale).
     */
    fun backdropReference(swatches: List<Swatch>): Rgb? {
        val main = swatches.firstOrNull()?.color ?: return null
        val total = swatches.sumOf { it.share }
        if (total <= 0) return main
        fun avg(channel: (Rgb) -> Double) = swatches.sumOf { channel(it.color) * it.share } / total
        val mean = Rgb(avg { it.red }, avg { it.green }, avg { it.blue })
        return if (main.luminance > mean.luminance) main else mean
    }

    /** The least dimming (from [atLeast] up) that brings [reference] down to [luminance]. */
    fun dim(reference: Rgb, luminance: Double, atLeast: Double = 0.0): Double {
        val steps = (MAXIMUM_BACKDROP_DIM / TONE_STEP).roundToInt()
        for (step in (atLeast / TONE_STEP).roundToInt()..steps) {
            val dim = step * TONE_STEP
            if (reference.mixed(BACKDROP_COLOR, dim).luminance <= luminance) return dim
        }
        return MAXIMUM_BACKDROP_DIM
    }

    /** The least dimming that brings the backdrop down to [MAXIMUM_BACKDROP_LUMINANCE]: 0 for a dark cover. */
    fun backdropDim(swatches: List<Swatch>): Double {
        val reference = backdropReference(swatches) ?: return 0.0
        return dim(reference, MAXIMUM_BACKDROP_LUMINANCE)
    }

    /**
     * The accent and the backdrop's dimming for these swatches. A cover that needs no dimming keeps
     * its accent exactly as picked. On a lighter one the accent keeps its hue: it is made as bright
     * as that hue goes, and the backdrop is dimmed further until the two are [ACCENT_CONTRAST] apart
     * (a red or a blue is dark even at full brightness, so it gets a darker backdrop, not a paler
     * red). Only if that is still not enough is a little white mixed in.
     */
    fun tone(swatches: List<Swatch>): Tone {
        val base = backdropDim(swatches)
        val accent = accentColor(swatches) ?: return Tone(null, base)
        val reference = backdropReference(swatches)
        if (base <= 0 || reference == null) return Tone(accent, base)
        fun contrast(color: Rgb, backdrop: Double) = (color.luminance + 0.05) / (backdrop + 0.05)
        val full = accent.brightened(1.0)
        val wanted = min(MAXIMUM_BACKDROP_LUMINANCE, (full.luminance + 0.05) / ACCENT_CONTRAST - 0.05)
        val dim = dim(reference, wanted, atLeast = base)
        val backdrop = reference.mixed(BACKDROP_COLOR, dim).luminance
        if (contrast(accent, backdrop) >= ACCENT_CONTRAST) return Tone(accent, dim)
        val white = Rgb(1.0, 1.0, 1.0)
        var lifted = full
        for (step in 0..(MAXIMUM_ACCENT_LIFT / TONE_STEP).roundToInt()) {
            lifted = full.mixed(white, step * TONE_STEP)
            if (contrast(lifted, backdrop) >= ACCENT_CONTRAST) break
        }
        return Tone(lifted, dim)
    }

    /** The tone from ARGB pixels (as [accentColor]: the art shrunk to 40×40). */
    fun tone(argb: IntArray): Tone = tone(swatches(argb))

    /** The image's colours, most common first: pixels grouped into buckets (8 levels per channel), each reporting its average. */
    fun swatches(argb: IntArray): List<Swatch> {
        class Bucket { var count = 0; var r = 0; var g = 0; var b = 0 }
        val buckets = HashMap<Int, Bucket>()
        var total = 0
        for (p in argb) {
            if ((p ushr 24) and 0xFF <= 200) continue // skip see-through pixels
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            val key = ((r shr 5) shl 6) or ((g shr 5) shl 3) or (b shr 5)
            val bucket = buckets.getOrPut(key) { Bucket() }
            bucket.count++; bucket.r += r; bucket.g += g; bucket.b += b
            total++
        }
        if (total == 0) return emptyList()
        // Ties broken by bucket, so the same art always gives the same answer.
        return buckets.entries
            .sortedWith(compareByDescending<Map.Entry<Int, Bucket>> { it.value.count }.thenBy { it.key })
            .map { (_, b) ->
                val n = b.count * 255.0
                Swatch(Rgb(b.r / n, b.g / n, b.b / n), b.count.toDouble() / total)
            }
    }
}
