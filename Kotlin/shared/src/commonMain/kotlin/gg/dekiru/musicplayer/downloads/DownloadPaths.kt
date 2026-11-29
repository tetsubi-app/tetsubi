package gg.dekiru.musicplayer.downloads

import gg.dekiru.musicplayer.playback.AudioFormat

/**
 * Where downloads live on disk (as `DownloadPaths` and `TrackCovers` on iOS):
 *
 * ```
 * <root>/<albumId>/01 - Title.flac      a track (".part" while downloading)
 * <root>/<albumId>/cover.jpg            the album cover, 600 px
 * <root>/<albumId>/covers/01 - Title.jpg   a track's own picture
 * <root>/<albumId>/album.json           the manifest
 * ```
 */
class DownloadPaths(root: String) {

    val root: String = root.trimEnd('/')

    fun albumDir(albumId: String): String = "$root/${sanitize(albumId)}"

    fun trackPath(albumId: String, fileName: String): String = "${albumDir(albumId)}/$fileName"

    /** Where a track is written while it downloads. */
    fun partPath(albumId: String, fileName: String): String = trackPath(albumId, fileName) + PART

    fun manifestPath(albumId: String): String = "${albumDir(albumId)}/$MANIFEST"

    fun coverPath(albumId: String): String = "${albumDir(albumId)}/$COVER"

    fun trackCoversDir(albumId: String): String = "${albumDir(albumId)}/$COVERS"

    /** A track's own picture: `covers/<file name without extension>.jpg`. */
    fun trackCoverPath(albumId: String, fileName: String): String =
        "${trackCoversDir(albumId)}/${fileName.substringBeforeLast('.')}.jpg"

    companion object {
        const val MANIFEST = "album.json"
        const val COVER = "cover.jpg"
        const val COVERS = "covers"
        const val PART = ".part"

        /** "NN - Title.ext": `NN` is the download number, at least two digits. */
        fun trackFileName(number: Int, title: String, format: AudioFormat): String =
            "${number.toString().padStart(2, '0')} - ${sanitize(title)}.${format.fileExtension}"

        /** A track ID as compared: the server writes the same ID with or without dashes, in either case. */
        fun idKey(id: String): String = id.replace("-", "").lowercase()

        /**
         * The format a finished file on disk is in, by its extension: `fallback` when the extension is its
         * own (so ALAC and AAC, both `.m4a`, keep the planned one), else the first format with that extension
         * (`.flac` is FLAC, `.m4a` is ALAC), else `fallback`. A file kept from an earlier try may not be in
         * the format planned now (an ALAC track saved as FLAC before the original was kept, or the reverse).
         */
        fun formatOfFile(fileName: String, fallback: AudioFormat): AudioFormat {
            val ext = fileName.substringAfterLast('.', "").lowercase()
            if (ext == fallback.fileExtension) return fallback
            return AudioFormat.entries.firstOrNull { it.fileExtension == ext } ?: fallback
        }

        /** A file name without its extension. */
        fun stem(fileName: String): String = fileName.substringBeforeLast('.')

        /**
         * The half-finished files (`.part`) in a folder that nothing will finish: those not for one of
         * [plannedFiles]. A track's planned file can change between tries (an ALAC track once saved as a
         * converted `.flac` is now the original `.m4a`, or the reverse), and the download then starts a
         * new part under the new name; the old one would otherwise stay, counted in the album's size.
         */
        fun staleParts(existing: List<String>, plannedFiles: Collection<String>): List<String> =
            existing.filter { it.endsWith(PART) && it.removeSuffix(PART) !in plannedFiles }

        /** Keeps letters, digits, `-`, `_`, space and `.` (as iOS: alphanumerics plus "-_ ."). */
        fun sanitize(input: String): String = buildString {
            for (c in input) if (c.isAllowed()) append(c)
        }

        private fun Char.isAllowed(): Boolean = this == '-' || this == '_' || this == ' ' || this == '.' || when (category) {
            CharCategory.UPPERCASE_LETTER, CharCategory.LOWERCASE_LETTER, CharCategory.TITLECASE_LETTER,
            CharCategory.MODIFIER_LETTER, CharCategory.OTHER_LETTER,
            CharCategory.NON_SPACING_MARK, CharCategory.COMBINING_SPACING_MARK, CharCategory.ENCLOSING_MARK,
            CharCategory.DECIMAL_DIGIT_NUMBER, CharCategory.LETTER_NUMBER, CharCategory.OTHER_NUMBER,
            -> true
            else -> false
        }
    }
}
