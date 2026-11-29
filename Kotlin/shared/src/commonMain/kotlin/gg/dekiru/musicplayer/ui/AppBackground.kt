package gg.dekiru.musicplayer.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import gg.dekiru.musicplayer.ui.layout.BackdropLayer
import gg.dekiru.musicplayer.ui.layout.HeaderBlur
import gg.dekiru.musicplayer.ui.layout.LocalBackdrop
import gg.dekiru.musicplayer.ui.layout.backdropSource
import gg.dekiru.musicplayer.ui.layout.rememberBackdropState
import gg.dekiru.musicplayer.ui.layout.rememberBlurDevice
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import gg.dekiru.musicplayer.resources.Res
import gg.dekiru.musicplayer.resources.background
import org.jetbrains.compose.resources.painterResource

/**
 * The app's background picture (purple to navy, the same image as iOS's `AppBackground`),
 * filling the screen, on navy. Like `AppBackgroundView` on iOS; the blurred
 * album-art version comes with playback (Phase A3).
 */
@Composable
fun AppBackground(modifier: Modifier = Modifier, blur: Boolean = HeaderBlur.isEnabled(rememberBlurDevice()), content: @Composable BoxScope.() -> Unit) {
    // The pinned page header blurs what is behind it where the device does that cheaply (HeaderBlur).
    val backdrop = if (blur) rememberBackdropState() else null
    Box(modifier.fillMaxSize().background(TetsubiColors.background)) {
        Image(
            painter = painterResource(Res.drawable.background),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().backdropSource(backdrop, BackdropLayer.BACKGROUND),
        )
        CompositionLocalProvider(LocalBackdrop provides backdrop) { content() }
    }
}
