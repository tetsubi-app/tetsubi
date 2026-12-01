package gg.dekiru.musicplayer.ui

import gg.dekiru.musicplayer.data.models.JellyfinArtist
import gg.dekiru.musicplayer.ui.layout.DensityState
import gg.dekiru.musicplayer.ui.layout.LocalDensityState
import gg.dekiru.musicplayer.ui.layout.BackdropLayer
import gg.dekiru.musicplayer.ui.layout.LocalBackdrop
import gg.dekiru.musicplayer.ui.layout.LocalWindowClass
import gg.dekiru.musicplayer.ui.layout.backdropSource
import gg.dekiru.musicplayer.ui.layout.WindowClass
import gg.dekiru.musicplayer.ui.shell.BottomTabBar
import gg.dekiru.musicplayer.ui.shell.NavRail
import gg.dekiru.musicplayer.ui.shell.RailWidth
import gg.dekiru.musicplayer.ui.shell.Sidebar
import gg.dekiru.musicplayer.ui.shell.SidebarPlaylists
import gg.dekiru.musicplayer.ui.shell.SidebarWidth
import gg.dekiru.musicplayer.ui.shell.Tab
import androidx.compose.foundation.layout.fillMaxHeight
import gg.dekiru.musicplayer.ui.components.LocalPlayPrompt
import gg.dekiru.musicplayer.ui.components.LocalPlayer
import gg.dekiru.musicplayer.ui.components.PlayPrompt
import gg.dekiru.musicplayer.ui.components.PlayPromptDialog
import androidx.compose.runtime.CompositionLocalProvider
import gg.dekiru.musicplayer.ui.library.ArtistModel
import gg.dekiru.musicplayer.ui.library.ArtistScreen
import gg.dekiru.musicplayer.ui.library.LibraryModel
import gg.dekiru.musicplayer.ui.library.LibraryScreen
import gg.dekiru.musicplayer.ui.library.LibraryTab
import gg.dekiru.musicplayer.ui.search.LengthModel
import gg.dekiru.musicplayer.ui.search.LengthScreen
import gg.dekiru.musicplayer.ui.search.SearchHistory
import gg.dekiru.musicplayer.ui.search.SearchModel
import gg.dekiru.musicplayer.ui.search.SearchScreen
import gg.dekiru.musicplayer.ui.settings.EqualizerModel
import gg.dekiru.musicplayer.ui.settings.EqualizerScreen
import gg.dekiru.musicplayer.ui.settings.SettingsScreen
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import gg.dekiru.musicplayer.ui.downloads.DownloadsScreen
import gg.dekiru.musicplayer.ui.components.AlbumBackdrop
import gg.dekiru.musicplayer.ui.nowplaying.NowPlayingBar
import gg.dekiru.musicplayer.ui.nowplaying.NowPlayingScreen
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.backhandler.BackHandler
import gg.dekiru.musicplayer.AppSession
import gg.dekiru.musicplayer.data.api.JellyfinApi
import gg.dekiru.musicplayer.data.models.JellyfinAlbum
import gg.dekiru.musicplayer.data.models.JellyfinPlaylist
import gg.dekiru.musicplayer.data.models.LengthWindow
import gg.dekiru.musicplayer.ui.playlist.AddToPlaylistModel
import gg.dekiru.musicplayer.ui.playlist.AddToPlaylistSheet
import gg.dekiru.musicplayer.ui.playlist.PlaylistModel
import gg.dekiru.musicplayer.ui.playlist.PlaylistNoticeBanner
import gg.dekiru.musicplayer.ui.playlist.QueueNoticeBanner
import gg.dekiru.musicplayer.ui.playlist.PlaylistScreen
import gg.dekiru.musicplayer.ui.playlist.PlaylistsModel
import gg.dekiru.musicplayer.ui.album.AlbumModel
import gg.dekiru.musicplayer.ui.album.AlbumScreen
import gg.dekiru.musicplayer.ui.home.AlbumList
import gg.dekiru.musicplayer.ui.home.AlbumListModel
import gg.dekiru.musicplayer.ui.home.AlbumListScreen
import gg.dekiru.musicplayer.ui.home.HomeModel
import gg.dekiru.musicplayer.ui.home.HomeScreen
import gg.dekiru.musicplayer.ui.recent.RecentlyPlayedModel
import gg.dekiru.musicplayer.ui.recent.RecentlyPlayedScreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/** The notices over the page (added to a playlist, playing next) stay a banner in a very wide window. */
private val NoticeMaxWidth = 1600.dp

/** A page on a tab's back stack, with its own model (kept while you go deeper and come back). */
private sealed class Entry(val key: String, val scope: CoroutineScope)
private class AlbumEntry(key: String, val model: AlbumModel, scope: CoroutineScope) : Entry(key, scope)
private class ListEntry(key: String, val model: AlbumListModel, scope: CoroutineScope) : Entry(key, scope)
private class ArtistEntry(key: String, val model: ArtistModel, scope: CoroutineScope) : Entry(key, scope)
private class RecentEntry(key: String, val model: RecentlyPlayedModel, scope: CoroutineScope) : Entry(key, scope)
private class PlaylistPageEntry(key: String, val model: PlaylistModel, scope: CoroutineScope) : Entry(key, scope)
/** Settings ▸ Equaliser, pushed on Compact (a section of Playback on wide windows). */
private class EqualizerEntry(key: String, scope: CoroutineScope) : Entry(key, scope)
/** Search ▸ "How long have you got?" ▸ a time; the Search tab's one [LengthModel] says which. */
private class LengthEntry(key: String, scope: CoroutineScope) : Entry(key, scope)

/**
 * The signed-in app: five destinations (Home, Library, Search, Downloads, Settings) in a bottom
 * tab bar (Compact), a rail (Medium) or a sidebar (Expanded), each
 * tab with its own stack of pages (album and playlist pages, full lists). System back
 * (Android) or Escape (desktop) and the page's Back button go back; back
 * on a tab's first page goes to Home. Tapping the open tab goes to its
 * first page. Each page keeps its scroll position. While something is
 * loaded: the blurred album art behind, the Now Playing bar docked at the bottom of
 * the content (above the tab bar), and Now Playing sliding up over everything.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun SignedInApp(session: AppSession, api: JellyfinApi) {
    val scope = rememberCoroutineScope()
    val home = remember(api) { HomeModel(api, session.favorites, scope, ::today) }
    val library = remember(api) { LibraryModel(api, session.favorites, session.environment.preferences, scope) }
    // One list of playlists for Home's row and the Library's tab.
    val playlists = remember(api) { PlaylistsModel(api, session.environment.preferences, scope, downloads = { session.downloads.value }) }
    val search = remember(api) {
        SearchModel(
            api, SearchHistory(session.environment.preferences), scope, session.environment.isOnline,
            downloadedAlbums = { session.downloads.value?.localAlbums().orEmpty() },
            downloadedPlaylists = { session.downloads.value?.playlists?.availableOffline.orEmpty().map { it.manifest.toPlaylist() } },
        )
    }
    // "How long have you got?": the Library's albums when it has them, else its own fetch (shared back).
    val length = remember(api) {
        LengthModel(api, scope, session.environment.isOnline, libraryAlbums = { library.albums }, onFetched = library::receive)
    }
    val equalizer = remember(session) { EqualizerModel(session.effectsSettings, session.environment.playerEngine.audioEffects) }
    val stacks = remember(api) { Tab.entries.associateWith { mutableStateListOf<Entry>() } }
    var tab by rememberSaveable(api) { mutableStateOf(Tab.HOME) }
    val saved = rememberSaveableStateHolder()
    val counter = remember { intArrayOf(0) }
    val downloads by session.downloads.collectAsState()

    // Is there a newer release? Once per run, at most once a day (see UpdateChecker).
    LaunchedEffect(Unit) { session.updates.checkAtLaunch() }

    // Offline, the playlist lists are the downloaded ones.
    LaunchedEffect(downloads, playlists) { downloads?.playlists?.all?.collect(playlists::downloadsChanged) }

    fun childScope() = CoroutineScope(scope.coroutineContext + Job(scope.coroutineContext[Job]))

    fun open(album: JellyfinAlbum) {
        val entryScope = childScope()
        val key = "album-${counter[0]++}-${album.id}"
        val model = AlbumModel(
            album, api, session.favorites, session.artistInfo, entryScope,
            downloads = { session.downloads.value }, isOnline = session.environment.isOnline,
        )
        stacks.getValue(tab) += AlbumEntry(key, model, entryScope)
    }

    fun openList(list: AlbumList) {
        val entryScope = childScope()
        stacks.getValue(tab) += ListEntry("list-${counter[0]++}-${list.name}", AlbumListModel(list, api, session.favorites, entryScope), entryScope)
    }

    fun openRecentlyPlayed() {
        val entryScope = childScope()
        stacks.getValue(tab) += RecentEntry("recent-${counter[0]++}", RecentlyPlayedModel(api, entryScope), entryScope)
    }

    fun openArtist(artist: JellyfinArtist) {
        val entryScope = childScope()
        stacks.getValue(tab) += ArtistEntry("artist-${counter[0]++}-${artist.id}", ArtistModel(artist, api, entryScope, session.artistInfo), entryScope)
    }

    fun openLength(window: LengthWindow) {
        length.show(window)
        stacks.getValue(Tab.SEARCH) += LengthEntry("length-${counter[0]++}", childScope())
    }

    fun openEqualizer() {
        val entryScope = childScope()
        stacks.getValue(Tab.SETTINGS) += EqualizerEntry("equalizer-${counter[0]++}", entryScope)
    }

    fun openPlaylist(playlist: JellyfinPlaylist) {
        val entryScope = childScope()
        stacks.getValue(tab) += PlaylistPageEntry("playlist-${counter[0]++}-${playlist.id}", PlaylistModel(playlist, api, entryScope, playlists, downloads = { session.downloads.value }), entryScope)
    }

    // "Add to Playlist…": one sheet for the album pages, the playlist pages and Now Playing.
    val addToPlaylist = remember(api) {
        AddToPlaylistModel(api, scope) { changedId ->
            playlists.changed(changedId)
            // A page of that playlist that's open shows the new songs.
            for (stack in stacks.values) {
                for (entry in stack) if (entry is PlaylistPageEntry && entry.model.playlist.id == changedId) entry.model.load()
            }
        }
    }

    fun pop(stack: MutableList<Entry>) {
        val top = stack.removeLastOrNull() ?: return
        top.scope.cancel()
        saved.removeState(top.key)
    }

    /** A playlist was deleted: its page (wherever it is) goes, with any page opened from it. */
    fun leave(page: Entry) {
        for (stack in stacks.values) {
            if (page in stack) {
                while (stack.isNotEmpty() && stack.last() !== page) pop(stack)
                pop(stack)
            }
        }
    }

    fun back() {
        val stack = stacks.getValue(tab)
        if (stack.isNotEmpty()) pop(stack) else tab = Tab.HOME
    }

    fun select(selected: Tab) {
        // The open tab again: back to its first page.
        if (selected == tab) stacks.getValue(tab).let { while (it.isNotEmpty()) pop(it) }
        tab = selected
    }

    /**
     * A playlist picked in the sidebar: it becomes Library's only page (as on the Mac and iPad), so
     * picking one after another, or the same one again, never piles pages up.
     */
    fun openFromSidebar(playlist: JellyfinPlaylist) {
        val stack = stacks.getValue(Tab.LIBRARY)
        tab = Tab.LIBRARY
        if (SidebarPlaylists.isShowing(stack.map { (it as? PlaylistPageEntry)?.model?.playlist?.id }, playlist.id)) return
        while (stack.isNotEmpty()) pop(stack)
        openPlaylist(playlist)
    }

    DisposableEffect(api) { onDispose { stacks.values.forEach { stack -> stack.forEach { it.scope.cancel() } } } }
    BackHandler(enabled = stacks.getValue(tab).isNotEmpty() || tab != Tab.HOME) { back() }

    val player by session.player.collectAsState()
    val network by session.environment.network.state.collectAsState()
    val playing = player
    // While the keyboard is up (Search), the bars stay behind it, as on iOS.
    val keyboardUp = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val showBar = playing?.currentTrack != null && !keyboardUp

    // Play Next / Add to Queue in the cards' menus, and the Play prompt (one for the app).
    val playPrompt = remember { PlayPrompt() }
    val windowClass = LocalWindowClass.current
    val compact = windowClass == WindowClass.Compact
    val density = remember(api) { DensityState(session.environment.preferences) }
    // The rail and sidebar keep clear of the system bars; so does the mini player on wide windows.
    val consumeBottom = compact || showBar
    val navInset = when (windowClass) {
        WindowClass.Compact -> 0.dp
        WindowClass.Medium -> RailWidth
        WindowClass.Expanded -> SidebarWidth
    }
    CompositionLocalProvider(LocalPlayer provides playing, LocalPlayPrompt provides playPrompt, LocalDensityState provides density) {
    Box(Modifier.fillMaxSize()) {
        // The blurred album art while something is loaded.
        AlbumBackdrop(
            api, playing?.currentTrack?.artItemId, Modifier.backdropSource(LocalBackdrop.current, BackdropLayer.ALBUM_ART),
            localPath = playing?.currentTrack?.localArtPath,
        )
        Row(Modifier.fillMaxSize()) {
            when (windowClass) {
                WindowClass.Compact -> {}
                WindowClass.Medium -> NavRail(tab, onSelect = ::select)
                WindowClass.Expanded -> {
                    LaunchedEffect(playlists) { if (!playlists.loaded) playlists.load() }
                    Sidebar(
                        tab, onSelect = ::select, playlists = playlists.playlists, onOpenPlaylist = ::openFromSidebar,
                        serverName = api.baseUrl.removePrefix("https://").removePrefix("http://"), online = network.online,
                    )
                }
            }
            // The content area fills the room beside the navigation: grids and shelves take more columns, and
            // the panes that are lists of text keep to a readable width themselves.
            Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
                Column(
                    Modifier.fillMaxHeight().fillMaxWidth()
                        .then(if (compact) Modifier else Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.End))),
                ) {
                    // The tab bar (Compact) keeps clear of the navigation bar, so the screens don't.
                    Box(
                        Modifier.weight(1f).fillMaxWidth()
                            .then(if (consumeBottom) Modifier.consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)) else Modifier),
                    ) {
                        val top = stacks.getValue(tab).lastOrNull()
                        saved.SaveableStateProvider(top?.key ?: "root-${tab.name}") {
                            when (top) {
                                null -> when (tab) {
                                    Tab.HOME -> HomeScreen(
                                        api, home, onOpen = ::open, onMore = ::openList,
                                        network = session.environment.network.state, downloads = downloads,
                                        playlists = playlists, onOpenPlaylist = ::openPlaylist,
                                        onMorePlaylists = {
                                            // The Library's first page, on its Playlists tab.
                                            stacks.getValue(Tab.LIBRARY).let { while (it.isNotEmpty()) pop(it) }
                                            library.tab = LibraryTab.PLAYLISTS
                                            tab = Tab.LIBRARY
                                        },
                                        onMoreRecentlyPlayed = ::openRecentlyPlayed,
                                        updates = session.updates,
                                        playerUnavailable = session.environment.playerEngine.unavailableReason,
                                    )
                                    Tab.LIBRARY -> LibraryScreen(
                                        api, library, onOpen = ::open, onOpenArtist = ::openArtist,
                                        network = session.environment.network.state, downloads = downloads,
                                        playlists = playlists, onOpenPlaylist = ::openPlaylist,
                                    )
                                    Tab.SEARCH -> SearchScreen(
                                        api, search, onOpen = ::open, player = playing, downloads = downloads,
                                        network = session.environment.network.state,
                                        playlists = playlists, onOpenPlaylist = ::openPlaylist, onOpenArtist = ::openArtist,
                                        length = length, onOpenLength = ::openLength,
                                    )
                                    Tab.DOWNLOADS -> DownloadsScreen(api, downloads, playing, onOpenPlaylist = ::openPlaylist)
                                    Tab.SETTINGS -> SettingsScreen(session, api, equalizer, onOpenEqualizer = ::openEqualizer)
                                }
                                is AlbumEntry -> AlbumScreen(
                                    api, top.model, playing, onOpen = ::open, onBack = ::back, onAddToPlaylist = addToPlaylist::start,
                                    onOpenArtist = ::openArtist, isOnline = network.online,
                                )
                                is ArtistEntry -> ArtistScreen(
                                    api, top.model, onOpen = ::open, onBack = ::back,
                                    network = session.environment.network.state, downloads = downloads, player = playing,
                                )
                                is PlaylistPageEntry -> PlaylistScreen(
                                    api, top.model, playing, onOpenAlbum = ::open, onBack = ::back,
                                    isOnline = network.online, onAddToPlaylist = addToPlaylist::start, onDeleted = { leave(top) },
                                    manager = downloads,
                                )
                                is EqualizerEntry -> EqualizerScreen(
                                    equalizer, onBack = ::back,
                                    casting = session.environment.playerEngine.cast?.deviceName?.collectAsState()?.value != null,
                                )
                                is LengthEntry -> LengthScreen(
                                    api, length, onOpen = ::open, onOpenPlaylist = ::openPlaylist, onBack = ::back,
                                    network = session.environment.network.state, player = playing, downloads = downloads,
                                    playlists = playlists,
                                )
                                is RecentEntry -> RecentlyPlayedScreen(
                                    api, top.model, session.environment.preferences, onOpen = ::open, onBack = ::back,
                                    network = session.environment.network.state, downloads = downloads,
                                    homeRow = home.recentlyPlayed,
                                )
                                is ListEntry -> AlbumListScreen(
                                    api, top.model, onOpen = ::open, onBack = ::back, downloads = downloads,
                                    favourites = library.favouritesOptions,
                                )
                            }
                        }
                    }
                    if (showBar && playing != null) {
                        val insets = if (compact) WindowInsetsSides.Horizontal else WindowInsetsSides.Bottom
                        NowPlayingBar(
                            api, playing, Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(insets)),
                            cast = session.environment.playerEngine.cast, isOnline = network.online,
                        )
                    }
                    if (compact && !keyboardUp) BottomTabBar(tab, onSelect = ::select)
                }
            }
        }
        AnimatedVisibility(
            visible = playing?.isNowPlayingOpen == true,
            enter = slideInVertically { it },
            exit = slideOutVertically { it },
        ) {
            if (playing != null) {
                NowPlayingScreen(
                    api, playing, onAddToPlaylist = { addToPlaylist.start(listOf(it)) },
                    effects = session.environment.playerEngine.audioEffects, effectsSettings = session.effectsSettings,
                    cast = session.environment.playerEngine.cast, isOnline = network.online,
                    preferences = session.environment.preferences,
                    // Close Now Playing; the artist goes on the open tab, as an album would.
                    onOpenArtist = { artist ->
                        playing.isNowPlayingOpen = false
                        openArtist(artist)
                    },
                )
            }
        }
        // Over everything, Now Playing too: the sheet, and what adding did.
        AddToPlaylistSheet(addToPlaylist)
        PlaylistNoticeBanner(
            addToPlaylist,
            Modifier.align(Alignment.TopCenter).padding(start = navInset).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)).widthIn(max = NoticeMaxWidth),
        )
        // "Playing next" / "Added to queue".
        if (playing != null) {
            QueueNoticeBanner(
                playing,
                Modifier.align(Alignment.TopCenter).padding(start = navInset).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)).widthIn(max = NoticeMaxWidth),
            )
        }
        // Replace queue · Play Next · Add to Queue, when Play would replace more than the playing album.
        PlayPromptDialog(playPrompt)
    }
    }
}

@OptIn(ExperimentalTime::class)
private fun today(): LocalDate = Clock.System.todayIn(TimeZone.currentSystemDefault())
