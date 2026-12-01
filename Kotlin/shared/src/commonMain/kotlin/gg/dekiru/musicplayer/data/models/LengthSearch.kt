package gg.dekiru.musicplayer.data.models

import kotlin.math.abs

/**
 * A running time to look for: [target] minutes, and the lengths that count as near it, [min] to
 * [max] whole minutes with both ends in. [custom]: picked on the slider, not one of the buttons.
 */
data class LengthWindow(val target: Int, val min: Int, val max: Int, val custom: Boolean = false)

/**
 * Search ▸ "How long have you got?": the albums and playlists about as long as the time you have
 * (as `LengthSearch` on iOS; the rule and the wording are the same on both).
 */
object LengthSearch {

    /** The buttons: 15 min, 30 min, 45 min, 1 hour, 90 min. */
    val presets: List<LengthWindow> = listOf(
        LengthWindow(15, 10, 20),
        LengthWindow(30, 25, 35),
        LengthWindow(45, 38, 52),
        LengthWindow(60, 52, 68),
        LengthWindow(90, 75, 105),
    )

    /** The slider's range and where it starts. */
    const val CUSTOM_MIN = 5
    const val CUSTOM_MAX = 120
    const val CUSTOM_DEFAULT = 30

    /** How far either side of a custom time still counts. */
    const val CUSTOM_MARGIN = 3

    /** A time from the slider (kept to its range): three minutes either side. */
    fun custom(minutes: Int): LengthWindow {
        val target = minutes.coerceIn(CUSTOM_MIN, CUSTOM_MAX)
        return LengthWindow(target, target - CUSTOM_MARGIN, target + CUSTOM_MARGIN, custom = true)
    }

    // The rule

    /** A length in whole minutes: to the nearest, halves up (24m30s is 25). */
    fun minutes(seconds: Long): Long = (seconds + 30) / 60

    /** Whether something [seconds] long is in the window. Nothing without a length is. */
    fun contains(window: LengthWindow, seconds: Long): Boolean =
        seconds > 0 && minutes(seconds) in window.min..window.max

    /** How many of [lengths] (seconds) are in the window. */
    fun count(lengths: Iterable<Long>, window: LengthWindow): Int = lengths.count { contains(window, it) }

    /**
     * The [items] in the window, the nearest to its target first; the same distance by name
     * (ignoring case), then by ID.
     */
    fun <T> nearest(
        items: List<T>,
        window: LengthWindow,
        seconds: (T) -> Long,
        name: (T) -> String,
        id: (T) -> String,
    ): List<T> = items.filter { contains(window, seconds(it)) }.sortedWith(
        compareBy<T> { abs(seconds(it) - window.target * 60L) }.thenBy { name(it).lowercase() }.thenBy(id),
    )

    /** The albums in the window (a multi-disc album by the length of all its discs). */
    fun albums(albums: List<JellyfinAlbum>, window: LengthWindow): List<JellyfinAlbum> =
        nearest(albums, window, { it.totalDurationSeconds }, { it.displayName }, { it.id })

    fun playlists(playlists: List<JellyfinPlaylist>, window: LengthWindow): List<JellyfinPlaylist> =
        nearest(playlists, window, { it.durationSeconds }, { it.displayName }, { it.id })

    // The wording

    const val SECTION_TITLE = "How long have you got?"
    const val OTHER = "Other…"
    const val SURPRISE = "Surprise me"
    const val NOTHING_THAT_LONG = "Nothing that long"

    /** A length as the badge shows it: "29 min", "1h 4m", "1h". */
    fun lengthText(seconds: Long): String {
        val minutes = minutes(seconds)
        if (minutes < 60) return "$minutes min"
        val rest = minutes % 60
        return if (rest == 0L) "${minutes / 60}h" else "${minutes / 60}h ${rest}m"
    }

    /** A button's label: "30 min", "1 hour"; a custom time's "32 min". */
    fun pillLabel(window: LengthWindow): String =
        if (!window.custom && window.target == 60) "1 hour" else "${window.target} min"

    /** The page's title: "About 30 minutes", "About 1 hour"; a custom time's "32 minutes". */
    fun pageTitle(window: LengthWindow): String = when {
        window.custom -> "${window.target} minutes"
        window.target == 60 -> "About 1 hour"
        else -> "About ${window.target} minutes"
    }

    /** "25 to 35 min". */
    fun rangeText(window: LengthWindow): String = "${window.min} to ${window.max} min"

    /** "14 albums · 2 playlists · 25 to 35 min"; a count of none is left out. */
    fun summary(albums: Int, playlists: Int, window: LengthWindow): String = listOfNotNull(
        albumCount(albums).takeIf { albums > 0 },
        (if (playlists == 1) "1 playlist" else "$playlists playlists").takeIf { playlists > 0 },
        rangeText(window),
    ).joinToString(" · ")

    /** "Nothing between 10 and 20 minutes." */
    fun emptyMessage(window: LengthWindow): String = "Nothing between ${window.min} and ${window.max} minutes."

    /** The slider's title: "I have 32 minutes". */
    fun sheetTitle(minutes: Int): String = "I have $minutes minutes"

    /** Under the slider: "Shows 29 to 35 min, nearest first". */
    fun sheetCaption(minutes: Int): String = "Shows ${rangeText(custom(minutes))}, nearest first"

    /** The slider's button: "Show 9 albums", "Show 1 album", or "Nothing that long" (then disabled). */
    fun showButton(albums: Int): String = if (albums > 0) "Show ${albumCount(albums)}" else NOTHING_THAT_LONG

    private fun albumCount(albums: Int): String = if (albums == 1) "1 album" else "$albums albums"
}
