package gg.dekiru.musicplayer.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import gg.dekiru.musicplayer.data.api.JellyfinApi
import gg.dekiru.musicplayer.ui.TetsubiColors
import gg.dekiru.musicplayer.ui.nowplaying.ArtPalette
import gg.dekiru.musicplayer.ui.nowplaying.rememberArtTone

/**
 * The PlexAmp-style "ultrablur" behind every screen while something is
 * loaded (as `AppBackgroundView` on iOS): the album art full-bleed, blurred
 * and scaled up to hide the soft edges, under a dark gradient so text stays
 * readable. The art is fetched tiny (64 px), so stretched up it is already
 * soft where `blur` does nothing (Android 8–11). Nothing when `albumId` is
 * null: the background picture shows. `localPath`: a downloaded picture,
 * used instead of the server's.
 *
 * A light cover is dimmed: navy over the blur at the cover's
 * [ArtPalette.Tone.backdropDim] (worked out from the accent's own 600 px
 * picture, not this small one, and shared with Now Playing and the mini
 * player). It is drawn in here, under `modifier`, so a caller that makes
 * this a source for the header's blur gets the dimmed cover in the bar too.
 */
@Composable
fun AlbumBackdrop(api: JellyfinApi, albumId: String?, modifier: Modifier = Modifier, localPath: String? = null) {
    val context = LocalPlatformContext.current
    // albumId: the picture shown (a track's own when it has one); a new one cross-fades.
    val shown = albumId?.let { it to localPath }
    Crossfade(shown, animationSpec = tween(400), modifier = modifier.fillMaxSize().clipToBounds(), label = "backdrop") { picture ->
        if (picture == null) return@Crossfade
        val (id, path) = picture
        val request = remember(api, id, path) { artRequest(context, api, id, 64, path) }
        // Each picture keeps its own dimming while it fades in or out. 0 until the tone is worked out, then it
        // fades in as long as the crossfade takes; a cover whose tone is already known starts dimmed.
        val dim by animateFloatAsState(
            rememberArtTone(api, id, path)?.backdropDim?.toFloat() ?: 0f, tween(400), label = "backdropDim",
        )
        Box(Modifier.fillMaxSize()) {
            AsyncImage(
                model = request,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().scale(1.4f).blur(60.dp),
            )
            // A pale cover would make a pale backdrop, and the app's white text and the accent
            // fade into one: navy over it, as much as it needs. Read while drawing, so the fade recomposes nothing.
            Box(Modifier.fillMaxSize().drawBehind { if (dim > 0f) drawRect(TetsubiColors.background, alpha = dim) })
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        listOf(TetsubiColors.background.copy(alpha = 0.7f), TetsubiColors.background.copy(alpha = 0.4f), TetsubiColors.background.copy(alpha = 0f)),
                    ),
                ),
            )
        }
    }
}
