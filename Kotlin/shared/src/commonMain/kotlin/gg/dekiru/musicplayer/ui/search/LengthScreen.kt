package gg.dekiru.musicplayer.ui.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import gg.dekiru.musicplayer.data.api.JellyfinApi
import gg.dekiru.musicplayer.data.models.JellyfinAlbum
import gg.dekiru.musicplayer.data.models.JellyfinPlaylist
import gg.dekiru.musicplayer.data.models.LengthSearch
import gg.dekiru.musicplayer.data.models.LengthWindow
import gg.dekiru.musicplayer.data.models.totalDurationSeconds
import gg.dekiru.musicplayer.data.network.NetworkState
import gg.dekiru.musicplayer.downloads.DownloadManager
import gg.dekiru.musicplayer.playback.PlayerController
import gg.dekiru.musicplayer.ui.TetsubiColors
import gg.dekiru.musicplayer.ui.components.AlbumCard
import gg.dekiru.musicplayer.ui.components.Banner
import gg.dekiru.musicplayer.ui.components.BannerKind
import gg.dekiru.musicplayer.ui.components.EmptyState
import gg.dekiru.musicplayer.ui.components.FilterChip
import gg.dekiru.musicplayer.ui.components.LoadingSpinner
import gg.dekiru.musicplayer.ui.components.LocalPlayPrompt
import gg.dekiru.musicplayer.ui.components.PageControls
import gg.dekiru.musicplayer.ui.components.PageHeader
import gg.dekiru.musicplayer.ui.components.PageTitle
import gg.dekiru.musicplayer.ui.components.PlayIcon
import gg.dekiru.musicplayer.ui.components.PrimaryButton
import gg.dekiru.musicplayer.ui.components.SeekSlider
import gg.dekiru.musicplayer.ui.downloads.collectActive
import gg.dekiru.musicplayer.ui.downloads.collectDownloaded
import gg.dekiru.musicplayer.ui.downloads.collectPlaylists
import gg.dekiru.musicplayer.ui.downloads.coverPath
import gg.dekiru.musicplayer.ui.downloads.rememberIsDownloaded
import gg.dekiru.musicplayer.ui.home.OFFLINE_MESSAGE
import gg.dekiru.musicplayer.ui.layout.CardGrid
import gg.dekiru.musicplayer.ui.layout.PageScaffold
import gg.dekiru.musicplayer.ui.layout.fullWidthItem
import gg.dekiru.musicplayer.ui.playlist.PlaylistsModel
import gg.dekiru.musicplayer.ui.tetsubiType
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlin.math.roundToInt

/** The slider's button when the count isn't known (the library couldn't be fetched). */

/**
 * The times to pick from, as pills that wrap: 15 min, 30 min, 45 min, 1 hour, 90 min and "Other…"
 * (the slider). [selected] is blue-tinted; with a custom time selected the last pill shows it ("32 min").
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LengthPills(selected: LengthWindow?, onPick: (LengthWindow) -> Unit, onOther: () -> Unit, modifier: Modifier = Modifier) {
    FlowRow(
        modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (preset in LengthSearch.presets) FilterChip(LengthSearch.pillLabel(preset), preset == selected, { onPick(preset) })
        val custom = selected?.takeIf { it.custom }
        FilterChip(custom?.let(LengthSearch::pillLabel) ?: LengthSearch.OTHER, custom != null, onOther)
    }
}

/** Keeps the model's downloads and connection in step while its page or slider shows. */
@Composable
private fun LengthSources(model: LengthModel, downloads: DownloadManager?, network: StateFlow<NetworkState>) {
    val active by downloads.collectActive()
    val downloaded by downloads.collectDownloaded()
    val playlists by downloads.collectPlaylists()
    LaunchedEffect(model, active, downloaded, playlists) {
        model.downloadsChanged(downloaded.filter { it.albumId !in active }, playlists)
    }
    LaunchedEffect(model, network) { network.map { it.online }.distinctUntilChanged().collect(model::networkChanged) }
}

/**
 * "Other…": a sheet with a slider from 5 to 120 minutes, starting at the last custom time (else 30).
 * The title, the range and the button's count of albums follow the slider; the button shows that time.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LengthSheet(
    model: LengthModel,
    downloads: DownloadManager?,
    network: StateFlow<NetworkState>,
    onShow: (LengthWindow) -> Unit,
    onDismiss: () -> Unit,
) {
    LengthSources(model, downloads, network)
    // The count needs the albums, which nothing may have loaded yet.
    LaunchedEffect(model) { model.load() }
    var minutes by rememberSaveable { mutableStateOf(model.customMinutes ?: LengthSearch.CUSTOM_DEFAULT) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = TetsubiColors.background,
        contentColor = Color.White,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(LengthSearch.sheetTitle(minutes), style = tetsubiType.sectionTitle, color = TetsubiColors.textPrimary, modifier = Modifier.semantics { heading() })
            SeekSlider(
                value = minutes.toFloat(),
                onValueChange = { minutes = it.roundToInt().coerceIn(LengthSearch.CUSTOM_MIN, LengthSearch.CUSTOM_MAX) },
                onValueChangeFinished = {},
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Minutes" },
                valueRange = LengthSearch.CUSTOM_MIN.toFloat()..LengthSearch.CUSTOM_MAX.toFloat(),
            )
            Text(LengthSearch.sheetCaption(minutes), style = tetsubiType.caption, color = TetsubiColors.textSecondary)
            Row(
                Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onDismiss) { Text("Cancel", style = tetsubiType.rowTitle, color = TetsubiColors.blue) }
                val count = model.albumCount(minutes)
                PrimaryButton(
                    LengthSearch.showButton(count ?: 0),
                    onClick = { onShow(LengthSearch.custom(minutes)) },
                    enabled = !model.isLoading && count != 0,
                    working = model.isLoading,
                )
            }
        }
    }
}

/**
 * Search ▸ "How long have you got?" ▸ a time (as iOS): Back and the card size in the pinned header
 * with the title ("About 30 minutes"); then the pills (another one switches the page in place),
 * "Surprise me" with what was found, the albums in the app's grid, each cover with its length, and
 * the playlists as rows with theirs. Offline: the downloads that are about that long.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LengthScreen(
    api: JellyfinApi,
    model: LengthModel,
    onOpen: (JellyfinAlbum) -> Unit,
    onOpenPlaylist: (JellyfinPlaylist) -> Unit,
    onBack: () -> Unit,
    network: StateFlow<NetworkState>,
    player: PlayerController? = null,
    downloads: DownloadManager? = null,
    /** The app's playlists, for the rows' pictures; without it no playlists are shown. */
    playlists: PlaylistsModel? = null,
) {
    LengthSources(model, downloads, network)
    val isDownloaded = rememberIsDownloaded(downloads)
    val prompt = LocalPlayPrompt.current
    var asking by remember { mutableStateOf(false) }
    val window = model.window
    // Another time starts at the top.
    val gridState = key(window) { rememberLazyGridState() }

    PageScaffold(header = {
        PageHeader(null, onBack = onBack) { PageControls(density = true) }
        PageTitle(LengthSearch.pageTitle(window))
    }) {
        val albums = model.albums
        val found = model.playlists.takeIf { playlists != null }.orEmpty()
        CardGrid(state = gridState) { metrics ->
            if (model.isOffline) {
                fullWidthItem("offline") { Banner(OFFLINE_MESSAGE, kind = BannerKind.Offline, horizontalPadding = 0.dp) }
            }
            fullWidthItem("length-controls") {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    LengthPills(window, onPick = model::show, onOther = { asking = true })
                    FlowRow(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        itemVerticalAlignment = Alignment.CenterVertically,
                    ) {
                        PrimaryButton(
                            LengthSearch.SURPRISE,
                            onClick = { model.surprise()?.let { playAlbum(it, player, prompt, onOpen) } },
                            enabled = albums.isNotEmpty(),
                            icon = { PlayIcon(16.dp, Color.White) },
                        )
                        Text(
                            LengthSearch.summary(albums.size, found.size, window),
                            style = tetsubiType.body, color = TetsubiColors.textSecondary,
                        )
                    }
                }
            }
            when {
                model.isLoading -> fullWidthItem("loading") { LoadingSpinner() }
                albums.isEmpty() && found.isEmpty() -> fullWidthItem("none") { EmptyState(LengthSearch.emptyMessage(window)) }
                else -> {
                    items(albums, key = { "album-${it.id}" }) { album ->
                        AlbumCard(
                            api, album, metrics.cardWidth, onClick = { onOpen(album) }, localArtPath = downloads.coverPath(album),
                            isDownloaded = isDownloaded(album), lengthBadge = LengthSearch.lengthText(album.totalDurationSeconds),
                        )
                    }
                    playlistSection(api, playlists, found, metrics, "playlist", onOpenPlaylist) { LengthSearch.lengthText(it.durationSeconds) }
                }
            }
        }
    }
    if (asking) {
        LengthSheet(
            model, downloads, network,
            onShow = {
                asking = false
                model.show(it)
            },
            onDismiss = { asking = false },
        )
    }
}
