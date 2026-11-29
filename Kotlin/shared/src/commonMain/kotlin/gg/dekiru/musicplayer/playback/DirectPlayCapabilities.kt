package gg.dekiru.musicplayer.playback

import gg.dekiru.musicplayer.data.settings.Preferences

/**
 * What Android's player plays as the original file: FLAC, MP3, AAC, Opus and WAV (every phone and tablet
 * decodes them) and, since audioDEK (the app's own ALAC decoder, `:audiodek`), ALAC on every device,
 * whatever the chipset's MediaCodec offers. Until then ALAC was direct only where MediaCodec listed a
 * decoder (a Qualcomm phone's `c2.qti.alac.*` failed on real files; a MediaTek tablet has none) and was
 * otherwise converted by the server. Pure, so it is tested.
 */
object DirectPlayCapabilities {
    /** Formats every Android device decodes with MediaCodec. */
    val baseline: Set<AudioFormat> = setOf(AudioFormat.FLAC, AudioFormat.MP3, AudioFormat.AAC, AudioFormat.OPUS, AudioFormat.WAV)

    /** The baseline and ALAC: audioDEK is always there. */
    val android: Set<AudioFormat> = baseline + AudioFormat.ALAC

    /**
     * [android], and ALAC only if no direct ALAC stream has failed to decode on this device since the
     * app was last updated ([AlacDirectFailure], saved between launches).
     */
    fun forDevice(failure: AlacDirectFailure): Set<AudioFormat> = if (failure.failed) baseline else android
}

/**
 * Direct ALAC switches itself off only when the decoder looks broken here, not for one bad file.
 * audioDEK is the same on every device, so a failed decode is nearly always the file (a corrupt
 * frame, a cookie it cannot use): that track plays converted ([DirectPlayFallback]) and nothing else
 * changes. Only when the decoder fails on [GIVE_UP_AFTER] different tracks with no direct ALAC track
 * sounding in between does the app stop trying direct ALAC (every later ALAC track is converted
 * from the start, no wasted start each time) until the app's build changes. Saved as
 * `playback.alacDirectFailed=<build number>`. Until audioDEK, when a device's own decoder did the
 * work, one failure was enough: there it meant the device.
 */
class AlacDirectFailure(private val preferences: Preferences, private val build: Int) {
    /** Direct ALAC has been given up on this build. */
    val failed: Boolean get() = preferences.getString(KEY) == build.toString()

    /** The tracks the decoder failed on since a direct ALAC track last sounded (kept for this run only). */
    private val failedItems = mutableSetOf<String>()

    /** The decoder failed on a direct ALAC track. Returns [failed]: true once it has given up. */
    fun decoderFailed(itemId: String): Boolean {
        failedItems += itemId
        if (failedItems.size >= GIVE_UP_AFTER) record()
        return failed
    }

    /** A direct ALAC track made a sound: the decoder works here, so earlier failures were those files. */
    fun played() = failedItems.clear()

    fun record() = preferences.putString(KEY, build.toString())

    companion object {
        const val KEY = "playback.alacDirectFailed"

        /** This many different tracks failing in a row is the decoder, not the files. */
        const val GIVE_UP_AFTER = 3
    }
}

/**
 * A direct stream that fails to decode (a decoder that is listed but won't
 * start, a format the extractor can't read) is played again as the converted
 * stream, once: the item then has no [EngineItem.directFallbackUrl], so a
 * second failure is reported as any other.
 */
object DirectPlayFallback {
    /**
     * Media3 `PlaybackException` codes for "this stream can't be read or
     * decoded here": container malformed (3001) or unsupported (3003), decoder
     * init failed (4001), query failed (4002), decoding failed (4003), format
     * exceeds capabilities (4004) and format unsupported (4005). Network
     * errors (2xxx) are not here: a dropped direct stream resumes by byte range.
     */
    val DECODE_ERROR_CODES: Set<Int> = setOf(3001, 3003, 4001, 4002, 4003, 4004, 4005)

    /**
     * Those of them that are the decoder's (4001-4005), which count towards giving up direct ALAC
     * ([AlacDirectFailure]). A container error is not: it is also what a response that is no audio
     * at all gives (a Wi-Fi sign-in page), and says nothing about the decoder.
     */
    val DECODER_ERROR_CODES: Set<Int> = setOf(4001, 4002, 4003, 4004, 4005)

    /** Whether `item`'s failure should be answered by playing its converted stream (never while casting: the receiver has its own stream). */
    fun shouldFallBack(errorCode: Int, item: EngineItem?, casting: Boolean): Boolean =
        !casting && item != null && item.directFallbackUrl != null && !item.seeksByRestart && errorCode in DECODE_ERROR_CODES

    /**
     * What to log about a failed decode, names only: the decoder (from a "Decoder failed: <name>" message
     * somewhere in the cause chain, or the codec info's own name) and the exception classes in the chain.
     */
    fun describeFailure(messages: List<String?>, classNames: List<String>, codecName: String? = null): String {
        val decoder = codecName ?: messages.firstNotNullOfOrNull { m -> m?.let { DECODER_NAME.find(it)?.groupValues?.get(1) } } ?: "unknown"
        val chain = classNames.distinct().joinToString(">").ifEmpty { "none" }
        return "decoder=$decoder causes=$chain"
    }

    private val DECODER_NAME = Regex("""Decoder failed: ([A-Za-z0-9._\-]+)""")

    /** `item` playing its converted stream (nothing left to fall back to). */
    fun converted(item: EngineItem): EngineItem = item.copy(url = item.directFallbackUrl ?: item.url, directFallbackUrl = null)
}
