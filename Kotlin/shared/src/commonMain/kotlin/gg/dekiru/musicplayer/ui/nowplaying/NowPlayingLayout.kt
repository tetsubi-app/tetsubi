package gg.dekiru.musicplayer.ui.nowplaying

import gg.dekiru.musicplayer.ui.layout.WindowClass

/**
 * Now Playing's size rules (docs/redesign.md section 5), in dp, with no scaling. The window class
 * picks the layout: Compact is one column (a full-screen sheet with the queue below), Medium and
 * Expanded are two equal columns (the player on the left, the queue panel on the right). A foldable
 * opened out is Medium or wider by its width, so it gets the two columns too.
 */
object NowPlayingLayout {
    /** The cover on one column (a phone): at most 300. */
    const val COMPACT_MAX_ART = 300f

    /** The cover in the two-column layout: at most 420. */
    const val WIDE_MAX_ART = 420f
    const val MIN_ART = 140f

    /** Side room of the single column. */
    const val COMPACT_MARGIN = 16f

    fun usesTwoColumns(windowClass: WindowClass): Boolean = windowClass.isWide

    /** One column: as wide as fits between the margins, up to 300, and no more than 40% of the height. */
    fun compactArtSize(width: Float, height: Float): Float =
        maxOf(MIN_ART, minOf(width - 2 * COMPACT_MARGIN, COMPACT_MAX_ART, height * 0.4f))

    /** The narrowest a column gets in two columns: room for the round buttons (five 44s and their gaps, 284) inside its margins. */
    const val MIN_COLUMN = 320f

    /**
     * The left column's width in two columns: half the width, so the player and the queue are equal,
     * but never under 320 (a 600 to 640 window gives the queue the rest).
     */
    fun leftColumnWidth(width: Float): Float = maxOf(width / 2, MIN_COLUMN)

    /** The player column's side margins: 32, or 16 in a column under 360 so the round buttons still fit. */
    fun columnMargin(columnWidth: Float): Float = if (columnWidth >= 360f) 32f else 16f

    /**
     * The cover in two columns: as big as fits, so the title, progress and buttons below it are all
     * on screen without scrolling. [rest] is the height of everything else in the column (top bar,
     * titles, progress, buttons, gaps and margins) as measured; until it has been, a cautious guess
     * of 430 (510 with the visualiser).
     */
    fun wideArtSize(columnWidth: Float, height: Float, visualiser: Boolean, rest: Float? = null): Float {
        val others = rest ?: if (visualiser) 510f else 430f
        val byWidth = minOf(columnWidth - 2 * columnMargin(columnWidth), WIDE_MAX_ART)
        return maxOf(MIN_ART, minOf(byWidth, height - others))
    }
}
