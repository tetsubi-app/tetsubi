package gg.dekiru.musicplayer.ui.nowplaying

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import coil3.PlatformContext
import coil3.compose.LocalPlatformContext
import gg.dekiru.musicplayer.data.api.JellyfinApi
import gg.dekiru.musicplayer.logLine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * The [ArtPalette.Tone] of covers, by picture address (as `ArtToneStore` on iOS). The backdrop
 * (behind every page and behind Now Playing), Now Playing and the mini player all want the same
 * cover's tone at the same moment: it is worked out once and they share the answer.
 */
internal class ArtToneStore {
    /** The last few covers' tones. Compose state: reading [cached] in a composable keeps it up to date. */
    private val tones = mutableStateMapOf<String, ArtPalette.Tone>()
    private val order = ArrayDeque<String>()
    /** One cover at a time: whoever asks second waits, then finds the first one's answer. */
    private val working = Mutex()

    /** The tone if it is already known. */
    fun cached(key: String?): ArtPalette.Tone? = key?.let { tones[it] }

    /**
     * The tone of the picture at [key], from [workOut] if it is not known yet. Null when the picture
     * can't be had; that is not remembered, so it is tried again the next time it is asked for.
     */
    suspend fun tone(key: String, workOut: suspend () -> ArtPalette.Tone?): ArtPalette.Tone? {
        tones[key]?.let { return it }
        return working.withLock {
            tones[key] ?: workOut()?.also { tone ->
                tones[key] = tone
                order.addLast(key)
                if (order.size > KEPT) tones.remove(order.removeFirst())
            }
        }
    }

    companion object {
        val shared = ArtToneStore()
        const val KEPT = 16
    }
}

/**
 * The address of the picture a cover's tone is worked out from: the downloaded one, else the
 * server's at [ACCENT_ART_WIDTH]. Never the size a screen happens to show (the backdrop's is 64 px).
 */
internal fun artToneKey(api: JellyfinApi, itemId: String, localPath: String?): String =
    localPath ?: api.imageUrl(itemId, ACCENT_ART_WIDTH)

/**
 * The shown picture's tone ([itemId]: the track's own or the album's; [localPath]: a downloaded
 * one, used instead), through [ArtToneStore.shared]. Working it out writes one `art accent:` log line.
 */
internal suspend fun artTone(context: PlatformContext, api: JellyfinApi, itemId: String, localPath: String?): ArtPalette.Tone? {
    val url = artToneKey(api, itemId, localPath)
    return ArtToneStore.shared.tone(url) {
        val pixels = try {
            loadReadableArt(context, url, api.authorizationHeader())?.let { samplePixels(it) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        val result = withContext(Dispatchers.Default) { resolveArtAccent(pixels) }
        logLine("Tetsubi", artAccentLine(itemId, localPath != null, result))
        if (pixels == null) null else ArtPalette.Tone(result.color, result.dim)
    }
}

/** The shown picture's tone once it is known (null until then, and when the picture can't be had); asks for it to be worked out. */
@Composable
internal fun rememberArtTone(api: JellyfinApi, itemId: String, localPath: String?): ArtPalette.Tone? {
    val context = LocalPlatformContext.current
    val key = artToneKey(api, itemId, localPath)
    LaunchedEffect(key) { artTone(context, api, itemId, localPath) }
    return ArtToneStore.shared.cached(key)
}
