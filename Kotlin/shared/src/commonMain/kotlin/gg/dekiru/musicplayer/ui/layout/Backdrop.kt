package gg.dekiru.musicplayer.ui.layout

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.hazeBlur
import dev.chrisbanes.haze.hazeSource

// Backdrop blur: what one composable draws, redrawn blurred behind another that sits over it. This
// is the only file that uses the Haze library, so the rest of the app does not depend on its API.

/** Links the content that is blurred ([backdropSource]) with the bar that shows it ([backdropBlur]). */
@Stable
class BackdropState internal constructor(internal val haze: HazeState)

@Composable
fun rememberBackdropState(): BackdropState = remember { BackdropState(HazeState()) }

/**
 * The app's backdrop, or null where nothing is blurred ([HeaderBlur] said no, or outside the app's
 * background). [AppBackground][gg.dekiru.musicplayer.ui.AppBackground] provides it. Everything a bar
 * can have behind it is a source in this one state, the background picture included: a blur of the
 * page's content alone is see-through wherever the page is, and the sharp content would show
 * through its own blur.
 */
val LocalBackdrop = staticCompositionLocalOf<BackdropState?> { null }

/**
 * Marks what is drawn here as part of the picture a [backdropBlur] over it shows. It still draws as
 * usual. [layer] orders the sources as they are drawn on screen, lowest first.
 */
fun Modifier.backdropSource(state: BackdropState?, layer: Float = 0f): Modifier =
    if (state == null) this else hazeSource(state.haze, zIndex = layer)

/**
 * Draws the part of the [backdropSource]s' picture that lies behind this, blurred, under this
 * composable's own content. A graphics-layer effect: scrolling the source redraws it without
 * recomposing anything.
 */
fun Modifier.backdropBlur(state: BackdropState): Modifier = hazeBlur(HazeInput.Sources(state.haze), BarBlur)

/** The bar's blur: always on (the rule has already decided), no grain, and the tint is ours to draw. */
private val BarBlur = HazeBlurStyle {
    blurEnabled(true)
    blurRadius(24.dp)
    noiseFactor(0f)
}
