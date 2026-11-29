package gg.dekiru.musicplayer.ui.layout

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import org.jetbrains.skiko.GraphicsApi
import org.jetbrains.skiko.SkikoProperties

/**
 * Software rendering here means it was asked for (`skiko.renderApi` or `SKIKO_RENDER_API`). A window
 * that fell back to software by itself because the GPU would not start is not seen.
 */
@Composable
actual fun rememberBlurDevice(): BlurDevice = remember {
    val api = SkikoProperties.renderApi
    BlurDevice(androidSdk = null, softwareRendering = api == GraphicsApi.SOFTWARE_FAST || api == GraphicsApi.SOFTWARE_COMPAT)
}
