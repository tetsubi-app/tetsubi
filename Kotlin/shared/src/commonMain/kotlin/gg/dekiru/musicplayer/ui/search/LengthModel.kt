package gg.dekiru.musicplayer.ui.search

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import gg.dekiru.musicplayer.data.api.JellyfinApi
import gg.dekiru.musicplayer.data.api.JellyfinError
import gg.dekiru.musicplayer.data.models.DiscGrouping
import gg.dekiru.musicplayer.data.models.JellyfinAlbum
import gg.dekiru.musicplayer.data.models.JellyfinPlaylist
import gg.dekiru.musicplayer.data.models.LengthSearch
import gg.dekiru.musicplayer.data.models.LengthWindow
import gg.dekiru.musicplayer.data.models.totalDurationSeconds
import gg.dekiru.musicplayer.downloads.DownloadedAlbum
import gg.dekiru.musicplayer.downloads.DownloadedPlaylist
import gg.dekiru.musicplayer.ui.home.HomeModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.random.Random

/**
 * Search ▸ "How long have you got?" (as iOS): the albums and playlists about as long as the time
 * picked ([LengthSearch] is the rule). One model for the Search tab: the page shows [window], and
 * the "Other…" slider counts with it before the page opens.
 *
 * Albums are the Library's list when it has one ([libraryAlbums], discs already merged); otherwise
 * the whole library is fetched once, the first time it's needed, and handed to the Library too
 * ([onFetched]). Playlists are fetched each time the page opens (a short list that changes).
 * Offline, or when the library can't be fetched (as iOS, and as typed search): the downloaded
 * albums and the playlists available offline, under the offline banner.
 */
class LengthModel(
    private val api: JellyfinApi,
    private val scope: CoroutineScope,
    private val isOnline: () -> Boolean,
    private val libraryAlbums: () -> List<JellyfinAlbum> = { emptyList() },
    private val onFetched: (List<JellyfinAlbum>) -> Unit = {},
    private val random: Random = Random.Default,
) {
    /** The time the page is showing. */
    var window by mutableStateOf(LengthSearch.presets[1])
        private set

    /** The last time picked on the slider, where it starts next time. */
    var customMinutes by mutableStateOf<Int?>(null)
        private set

    private var noNetwork by mutableStateOf(!isOnline())

    /** The network is up but the library couldn't be fetched. */
    private var unreachable by mutableStateOf(false)

    /** No network, or no answer from the server: the downloads only. */
    val isOffline: Boolean get() = noNetwork || unreachable

    /** The library is being fetched, with nothing to show yet. */
    var isLoading by mutableStateOf(false)
        private set

    /** The library as fetched here (discs merged), when the Library had none to share. */
    private var fetched by mutableStateOf<List<JellyfinAlbum>?>(null)
    private var serverPlaylists by mutableStateOf<List<JellyfinPlaylist>>(emptyList())
    private var downloadedAlbums by mutableStateOf<List<JellyfinAlbum>>(emptyList())
    private var downloadedPlaylists by mutableStateOf<List<JellyfinPlaylist>>(emptyList())

    /** Every album there is to pick from. */
    private val allAlbums: List<JellyfinAlbum>
        get() = if (isOffline) downloadedAlbums else libraryAlbums().ifEmpty { fetched.orEmpty() }

    private val allPlaylists: List<JellyfinPlaylist> get() = if (isOffline) downloadedPlaylists else serverPlaylists

    /** The albums about [window] long, nearest first. */
    val albums: List<JellyfinAlbum> by derivedStateOf { LengthSearch.albums(allAlbums, window) }

    /** The playlists about [window] long, nearest first. */
    val playlists: List<JellyfinPlaylist> by derivedStateOf { LengthSearch.playlists(allPlaylists, window) }

    /** How many albums a custom time would show (the slider's button); null while that isn't known. */
    fun albumCount(minutes: Int): Int? {
        if (isLoading) return null
        return LengthSearch.count(allAlbums.map { it.totalDurationSeconds }, LengthSearch.custom(minutes))
    }

    /** Shows this time (a button, or the slider's), loading what's needed. */
    fun show(picked: LengthWindow) {
        window = picked
        if (picked.custom) customMinutes = picked.target
        load()
    }

    /** One of the albums shown, at random: "Surprise me". */
    fun surprise(): JellyfinAlbum? = albums.randomOrNull(random)

    /** The complete downloads, as they change: what's shown offline. */
    fun downloadsChanged(albums: List<DownloadedAlbum>, playlists: List<DownloadedPlaylist>) {
        downloadedAlbums = HomeModel.downloadedRow(albums)
        downloadedPlaylists = playlists.filter { it.isAvailableOffline }.map { it.manifest.toPlaylist() }
    }

    private var started = false
    private var job: Job? = null

    /** The connection changed: online again, what was missing is fetched (once this has been used). */
    fun networkChanged(online: Boolean) {
        if (online == !noNetwork) return
        noNetwork = !online
        unreachable = false
        if (!online) {
            job?.cancel()
            isLoading = false
        } else if (started) {
            load()
        }
    }

    /** Fetches the playlists, and the library unless there's already one. A spinner only with no albums to show. */
    fun load() {
        started = true
        noNetwork = !isOnline()
        if (noNetwork) return
        val needsAlbums = libraryAlbums().isEmpty() && fetched == null
        // Trying again while the downloads are showing: no spinner over them.
        isLoading = needsAlbums && !unreachable
        job?.cancel()
        job = scope.launch {
            coroutineScope {
                // Only the albums failing counts: the playlists are then left as they were.
                val lists = async {
                    try {
                        api.playlists()
                    } catch (e: JellyfinError) {
                        null
                    }
                }
                if (needsAlbums) {
                    try {
                        val all = api.allAlbums()
                        onFetched(all)
                        fetched = DiscGrouping.merge(all)
                        unreachable = false
                    } catch (e: JellyfinError) {
                        unreachable = true
                    }
                }
                lists.await()?.let { serverPlaylists = it }
            }
            isLoading = false
        }
    }
}
