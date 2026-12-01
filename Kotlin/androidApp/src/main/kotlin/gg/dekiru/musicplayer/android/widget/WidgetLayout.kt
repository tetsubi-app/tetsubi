package gg.dekiru.musicplayer.android.widget

/**
 * The widget's measurements for its real size (`width` × `height` in dp,
 * as the home screen gives it), in the iOS widget's proportions, so a big
 * cell (the Pad's ≈256 dp squares) gets big art and text, not a phone's
 * layout in the corner.
 *
 * Small: the art about half the width at the top left, the round
 * Play/Pause at the top right, the title and the finish time at the
 * bottom. Medium (wide enough, as 4×2): the art the full height on the
 * left; title, artist, album and the times beside it, the buttons under
 * them. Text grows with the widget within limits; on a short widget the
 * album line, then the times, then the artist are left out rather than
 * cut off. Sizes are dp, text sp (`fontScale` is the device's text size
 * setting, so lines are measured as they'll be drawn).
 *
 * On a phone ([twoLineTimes]) the medium's text is smaller and the times
 * take two lines, "Duration: …" then "Ends: …": on one line the finish
 * time was cut off beside the art. Tablets keep one line and the bigger
 * text.
 */
data class WidgetLayout(
    /** The medium layout (else small). */
    val medium: Boolean,
    val padding: Float,
    val art: Float,
    val artCorner: Float,
    /** The corners to cut into the saved picture, as a share of its side (the picture is rounded before it is sent). */
    val artShare: Float = ART_CORNER,
    /** The gap between the art and what's beside or under it. */
    val gap: Float,
    val play: Float,
    val skip: Float,
    /** Between the buttons. */
    val buttonGap: Float,
    val titleSp: Float,
    val secondarySp: Float,
    val timesSp: Float,
    val showArtist: Boolean,
    val showAlbum: Boolean,
    val showTimes: Boolean,
    /**
     * "Duration: …" on its own line above the finish time ([showTimes]):
     * the medium on a phone. Never on the small size (just the finish time),
     * nor a tablet's medium (both on one line).
     */
    val showDuration: Boolean = false,
    /**
     * The duration and the finish time on two lines: the medium on a phone (with smaller text), and
     * on a tablet where the column is too narrow for both on one.
     */
    val twoLineTimes: Boolean = false,
) {
    /**
     * Which of the medium's lines of times (from `WidgetContent.Track.mediumTimeLines`)
     * fit: on a phone, short of room, the finish time is kept over the duration.
     */
    fun mediumTimes(lines: List<String>): List<String> {
        val room = (if (showTimes) 1 else 0) + (if (twoLineTimes && showDuration) 1 else 0)
        return lines.takeLast(room)
    }

    companion object {
        /** The art's corners at most, as a share of its side. */
        const val ART_CORNER = 0.1f

        /** A widget's own corner radius (dp) where the system doesn't say. */
        const val WIDGET_CORNER = 16f

        /** The art's corners at least (dp): a square picture in a round-cornered widget looks cut out. */
        const val MIN_ART_CORNER = 6f

        /**
         * The radius of a corner set `inset` inside one of radius `outer`, so the two curves run parallel
         * (the same centre): the outer radius less the gap, and at least [MIN_ART_CORNER]. With the same
         * radius on both, as it was, the gap between them is wider at the corner than along the sides.
         */
        fun insetCorner(outer: Float, inset: Float): Float = (outer - inset).coerceAtLeast(MIN_ART_CORNER)

        /**
         * A line of text's height for its size, with the font's padding: a usual value, used when the
         * device's own is not given. Devices differ (a Xiaomi tablet's font measures about 1.6), so the
         * widget passes the real one ([lineFactor]): with too small a value more lines were kept than
         * fit, and the buttons under them were pushed off the bottom.
         */
        const val LINE = 1.35f

        /** A measured line factor kept within reason. `top` and `bottom` are a font's metrics at `textSize`. */
        fun lineFactor(top: Float, bottom: Float, textSize: Float): Float =
            if (textSize <= 0f) LINE else ((bottom - top) / textSize).coerceIn(1.2f, 2.2f)

        /**
         * How a launcher that draws widgets at its own density changes what the widget has to work
         * with. Xiaomi's (HyperOS) reports the widget's size in the device's dp but lays the widget out
         * at a lower density, keeping text at its usual size: the widget then has [units] times as many
         * dp each way as reported (a 475 x 225 widget is 615 x 291 to lay out), and a line of text is
         * [text] times as tall in them. Laid out for the reported size, the content came out small in
         * the middle of the widget with its text too big for it, and the buttons under the text were
         * cut off. Both are 1 for a launcher that says nothing.
         */
        data class HostScale(val units: Float = 1f, val text: Float = 1f)

        /**
         * [HostScale] from the device's density and the two densities such a launcher puts in the
         * widget's options (`appWidgetHostDpr`, `appWidgetEffectiveDpr`); 1 and 1 when either is missing
         * or makes no sense.
         */
        fun hostScale(density: Float, hostDpr: Float?, effectiveDpr: Float?): HostScale {
            if (hostDpr == null || effectiveDpr == null || density <= 0f || hostDpr <= 0f || effectiveDpr <= 0f) return HostScale()
            val units = effectiveDpr / density
            val text = effectiveDpr / hostDpr
            if (units !in 0.5f..2.5f || text !in 0.5f..2.5f) return HostScale()
            return HostScale(units, text)
        }

        /** The system's usual text size (sp): the times on a tablet's medium widget. */
        const val SYSTEM_TEXT_SP = 14f

        /** About how wide "Duration: 1h 16m 39s   Ends: 13:24" is, in its own text size: narrower columns give each its own line. */
        const val ONE_LINE_TIMES_EMS = 17f

        /** Medium from this wide (dp), when also [WIDE] times as wide as tall. */
        const val MEDIUM_MIN_WIDTH = 200f
        const val WIDE = 1.5f

        /** A widget this wide (dp), or any widget on a device whose smallest width is this or more, keeps the tablet's medium layout. */
        const val TABLET_WIDTH = 600f

        /**
         * Whether a medium widget `widgetWidth` dp wide, on a device whose
         * smallest width is `smallestScreenWidth` dp, gets the phone's two
         * lines of times and smaller text. The Pad's 4×2 is only 512 dp wide,
         * so the device's size decides as well as the widget's.
         */
        fun isPhone(widgetWidth: Float, smallestScreenWidth: Int): Boolean =
            widgetWidth < TABLET_WIDTH && smallestScreenWidth < TABLET_WIDTH

        /** `phone`: see [isPhone]; it only changes the medium layout. */
        fun of(
            width: Float, height: Float, fontScale: Float = 1f, skips: Boolean = true, phone: Boolean = false, line: Float = LINE,
            /** The widget's own corner radius, dp. */
            corner: Float = WIDGET_CORNER,
        ): WidgetLayout =
            if (width >= MEDIUM_MIN_WIDTH && width >= height * WIDE) medium(width, height, fontScale, skips, phone, line, corner)
            else small(width, height, fontScale, line, corner)

        /**
         * Small: the art fills the widget (as iOS), play/pause at the top right,
         * and over a dark fade at the bottom the title, then as room allows the
         * artist, album and finish time (no duration); the album goes first,
         * then the artist and the finish time.
         */
        private fun small(width: Float, height: Float, fontScale: Float, line: Float, corner: Float): WidgetLayout {
            val side = minOf(width, height)
            val padding = (side * 0.08f).coerceIn(12f, 22f)
            val gap = (side * 0.04f).coerceIn(4f, 12f)
            val title = (side * 0.085f).coerceIn(13f, 24f)
            // As the medium widget on a tablet: the artist and album at most 16 sp, and the finish time at
            // most the system's own text size (they were 19 and 17 on a big 2x2, far larger than the 4x2's).
            val secondary = (title * 0.78f).coerceIn(11f, 16f)
            val times = (title * 0.7f).coerceIn(10f, SYSTEM_TEXT_SP)
            val play = (side * 0.24f).coerceIn(36f, 72f)
            val room = height - 2 * padding - play - gap
            val titleH = title * fontScale * line
            val secondaryH = secondary * fontScale * line
            val timesH = times * fontScale * line
            var showArtist = true
            var showAlbum = true
            // No duration on the small size (Jake, 2026-11-13): just the finish time.
            val showDuration = false
            var showTimes = true
            fun used() = titleH + (if (showArtist) secondaryH else 0f) + (if (showAlbum) secondaryH else 0f) +
                (if (showTimes) timesH else 0f)
            if (used() > room) showAlbum = false
            if (used() > room) showArtist = false
            if (used() > room) showTimes = false
            // Only drawn when there's no art: the placeholder at the top left, the button's height.
            val art = play
            return WidgetLayout(
                // The picture fills the widget, so its corners are the widget's own.
                medium = false, padding = padding, art = art, artCorner = art * ART_CORNER,
                artShare = (corner / side).coerceIn(0f, 0.5f), gap = gap,
                play = play, skip = 0f, buttonGap = 0f,
                titleSp = title, secondarySp = secondary, timesSp = times,
                showArtist = showArtist, showAlbum = showAlbum, showTimes = showTimes, showDuration = showDuration,
            )
        }

        private fun medium(width: Float, height: Float, fontScale: Float, skips: Boolean, phone: Boolean, line: Float, corner: Float): WidgetLayout {
            val padding = (height * 0.1f).coerceIn(12f, 26f)
            val innerH = height - 2 * padding
            val gap = (height * 0.09f).coerceIn(12f, 24f)
            val art = minOf(innerH, width * 0.42f).coerceAtLeast(24f)
            // The art sits `padding` inside the widget's corner: its own corner follows that one round.
            val artCorner = insetCorner(corner, padding).coerceAtMost(art * ART_CORNER)
            val column = width - 2 * padding - art - gap
            // A phone: five lines beside the art, so smaller (at most 16, 14 and 12 sp). A tablet: the title
            // grows with the widget to 24, the artist and album to 16, and the times are the system's own
            // text size (Jake, 2026-12-01: the type was very large, and the finish time must always show).
            val title = if (phone) (height * 0.09f).coerceIn(13f, 16f) else (height * 0.1f).coerceIn(14f, 24f)
            val secondary = if (phone) (title * 0.875f).coerceIn(12f, 14f) else (title * 0.84f).coerceIn(12f, 16f)
            val times = if (phone) (title * 0.75f).coerceIn(11f, 12f) else SYSTEM_TEXT_SP
            var play = (height * 0.25f).coerceIn(36f, 76f)
            var skip = play * 0.9f
            var buttonGap = play * 0.35f
            // The buttons fit the column's width.
            val row = if (skips) play + 2 * skip + 2 * buttonGap else play
            if (row > column) {
                val scale = (column / row).coerceAtLeast(0f)
                play = (play * scale).coerceAtLeast(32f)
                skip *= scale
                buttonGap *= scale
            }
            // The lines that fit above the buttons, leaving out the album, then (a phone) the
            // duration's own line, then the times, then the artist.
            val room = innerH - play - 4f
            val titleH = title * fontScale * line
            val secondaryH = secondary * fontScale * line
            val timesH = times * fontScale * line
            // The duration and the finish time share a line only where the column has room for both:
            // cut short, the line lost the finish time, which is the half that matters.
            val twoLines = phone || column < times * fontScale * ONE_LINE_TIMES_EMS
            var showArtist = true
            var showAlbum = true
            var showTimes = true
            var showDuration = twoLines
            fun used() = titleH + (if (showArtist) secondaryH else 0f) + (if (showAlbum) secondaryH else 0f) +
                (if (showTimes) timesH else 0f) + (if (showDuration) timesH else 0f)
            if (used() > room) showAlbum = false
            if (used() > room) showDuration = false
            if (used() > room) showTimes = false
            if (used() > room) showArtist = false
            return WidgetLayout(
                medium = true, padding = padding, art = art, artCorner = artCorner,
                artShare = (artCorner / art).coerceIn(0f, 0.5f), gap = gap,
                play = play, skip = skip, buttonGap = buttonGap,
                titleSp = title, secondarySp = secondary, timesSp = times,
                showArtist = showArtist, showAlbum = showAlbum, showTimes = showTimes,
                showDuration = showDuration, twoLineTimes = twoLines,
            )
        }
    }
}
