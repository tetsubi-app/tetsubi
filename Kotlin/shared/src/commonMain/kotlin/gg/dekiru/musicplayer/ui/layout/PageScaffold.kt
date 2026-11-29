package gg.dekiru.musicplayer.ui.layout

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import gg.dekiru.musicplayer.ui.TetsubiColors

// The pinned page header (docs/redesign.md section 4): one place for every screen.

/**
 * The height of the pinned header over the page being drawn, status bar included; zero outside a
 * [PageScaffold]. A scroller that runs beneath the header ([underPageHeader]) adds it to the top of
 * its content padding, so at rest its first row sits just below the header.
 */
val LocalPageHeaderInset = compositionLocalOf { 0.dp }

private enum class PageSlot { Header, Content }

/** The order of what a bar can have behind it, as drawn: the picture, the album art, the page. */
object BackdropLayer {
    const val BACKGROUND = 0f
    const val ALBUM_ART = 1f
    const val PAGE = 2f
}

/**
 * A page: [header] (the [PageHeader][gg.dekiru.musicplayer.ui.components.PageHeader] and anything else that does not scroll: tabs, a search field,
 * a banner) pinned at the top, and [content] below it.
 *
 * The header is a translucent bar that runs up behind the status bar. [content] is laid out below
 * it, so a spinner, an empty state or the A-Z strip start under the header with no extra work. The
 * page's scrollers ([CardGrid], [ListGrid],
 * [DetailPage][gg.dekiru.musicplayer.ui.components.DetailPage], or anything with
 * [underPageHeader]) reach up beneath the header instead, and what scrolls there shows through it:
 * blurred where [LocalBackdrop] is provided ([HeaderBlur] decides), through the tint alone elsewhere.
 *
 * The page keeps clear of the system bars at the top and the sides itself; the bottom is each
 * scroller's, as before.
 */
@Composable
fun PageScaffold(
    header: @Composable ColumnScope.() -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    // Null where the rule says not to blur: the same pinned bar, with the stronger tint.
    val backdrop = LocalBackdrop.current
    val blur = backdrop != null
    val sides = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)
    val top = WindowInsets.safeDrawing.only(WindowInsetsSides.Top)
    SubcomposeLayout(modifier.fillMaxSize()) { constraints ->
        // The header first: the content needs its height in the same frame, or the page would
        // start under the header and jump down.
        val headerPlaceable = subcompose(PageSlot.Header) {
            Column(
                Modifier.fillMaxWidth()
                    // Read before the content by TalkBack, though it is drawn after it.
                    .semantics { isTraversalGroup = true; traversalIndex = -1f }
                    // A tap on the bar must not reach the card showing through it.
                    .pointerInput(Unit) {}
                    .then(if (backdrop != null) Modifier.backdropBlur(backdrop) else Modifier)
                    .background(if (blur) TetsubiColors.barBlurred else TetsubiColors.bar)
                    .windowInsetsPadding(top).windowInsetsPadding(sides),
                content = header,
            )
        }.first().measure(constraints.copy(minHeight = 0))
        val inset = headerPlaceable.height.toDp()
        val contentPlaceable = subcompose(PageSlot.Content) {
            CompositionLocalProvider(LocalPageHeaderInset provides inset) {
                Box(
                    Modifier.fillMaxSize().semantics { isTraversalGroup = true }
                        .backdropSource(backdrop, layer = BackdropLayer.PAGE)
                        .windowInsetsPadding(sides).consumeWindowInsets(top)
                        .padding(top = inset),
                    content = content,
                )
            }
        }.first().measure(constraints)
        layout(constraints.maxWidth, constraints.maxHeight) {
            contentPlaceable.place(0, 0)
            headerPlaceable.place(0, 0)
        }
    }
}

/**
 * For a page's scroller that fills its space: makes it taller by the pinned header and starts it at
 * the top of the page, so what it scrolls passes beneath the header. Add [LocalPageHeaderInset] to the top of its content
 * padding. Nothing between the scroller and the [PageScaffold] may clip, or the part beneath the
 * header is cut off. Does nothing outside a [PageScaffold].
 */
@Composable
fun Modifier.underPageHeader(): Modifier {
    val inset = LocalPageHeaderInset.current
    if (inset <= 0.dp) return this
    return layout { measurable, constraints ->
        val extra = if (constraints.hasBoundedHeight) inset.roundToPx() else 0
        val placeable = measurable.measure(
            constraints.copy(
                minHeight = if (constraints.hasFixedHeight) constraints.minHeight + extra else constraints.minHeight,
                maxHeight = if (extra > 0) constraints.maxHeight + extra else constraints.maxHeight,
            ),
        )
        layout(placeable.width, (placeable.height - extra).coerceAtLeast(0)) { placeable.place(0, -extra) }
    }
}

/** [LocalPageHeaderInset], for the top content padding of a scroller with [underPageHeader]. */
@Composable
fun pageHeaderInset(): Dp = LocalPageHeaderInset.current
