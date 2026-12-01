package gg.dekiru.musicplayer.ui.search

import gg.dekiru.musicplayer.data.api.FakeServer
import gg.dekiru.musicplayer.data.api.FakeServer.Companion.json
import gg.dekiru.musicplayer.data.models.DiscGrouping
import gg.dekiru.musicplayer.data.models.JellyfinAlbum
import gg.dekiru.musicplayer.data.models.LengthSearch
import gg.dekiru.musicplayer.downloads.DownloadedAlbum
import gg.dekiru.musicplayer.downloads.DownloadedPlaylist
import gg.dekiru.musicplayer.downloads.PlaylistManifest
import gg.dekiru.musicplayer.downloads.PlaylistManifestTrack
import gg.dekiru.musicplayer.playback.settle
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Search ▸ "How long have you got?": where the albums come from, the slider's count, offline, "Surprise me". */
@OptIn(ExperimentalCoroutinesApi::class)
class LengthModelTest {

    private val thirty = LengthSearch.presets[1]

    /** A 29 and a 33 minute album, a two-disc album of 14 + 16 minutes, a 50 minute one; a 31 minute playlist and a long one. */
    private fun server(failing: Boolean = false) = FakeServer { request ->
        val q = request.url.parameters
        when {
            failing -> json("", HttpStatusCode.InternalServerError)
            q["IncludeItemTypes"] == "Playlist" -> json(
                """{"Items":[{"Id":"p1","Name":"Walk","ChildCount":8,"CumulativeRunTimeTicks":18600000000},
                    {"Id":"p2","Name":"Long","ChildCount":90,"CumulativeRunTimeTicks":216000000000}]}""",
            )
            q["IncludeItemTypes"] == "MusicAlbum" -> json(
                """{"Items":[{"Id":"a33","Name":"Thirty-three","RunTimeTicks":19800000000},
                    {"Id":"d1","Name":"Set (Disc 1)","RunTimeTicks":8400000000},
                    {"Id":"a29","Name":"Twenty-nine","CumulativeRunTimeTicks":17400000000},
                    {"Id":"d2","Name":"Set (Disc 2)","RunTimeTicks":9600000000},
                    {"Id":"a50","Name":"Fifty","RunTimeTicks":30000000000}]}""",
            )
            else -> json("""{"Items":[]}""")
        }
    }

    /** What the model is given, changed by the tests as they go. */
    private class World(var online: Boolean, var library: List<JellyfinAlbum>, var handed: List<JellyfinAlbum>? = null)

    private class Setup(val server: FakeServer, val model: LengthModel, private val world: World) {
        var online by world::online
        val handed get() = world.handed
    }

    private fun TestScope.setup(failing: Boolean = false, online: Boolean = true, library: List<JellyfinAlbum> = emptyList()): Setup {
        val server = server(failing)
        val world = World(online, library)
        val model = LengthModel(
            server.api(token = "t", userId = "u1"), backgroundScope, { world.online },
            libraryAlbums = { world.library }, onFetched = { world.handed = it }, random = Random(1),
        )
        return Setup(server, model, world)
    }

    private fun albumRequests(s: Setup) = s.server.requests.count { it.url.parameters["IncludeItemTypes"] == "MusicAlbum" }

    @Test
    fun fetchesTheLibraryOnceAndMergesDiscs() = runTest {
        val s = setup()
        s.model.show(thirty)
        assertTrue(s.model.isLoading)
        settle()
        assertFalse(s.model.isLoading)
        // The two discs make one 30 minute album, the nearest; then a minute away, then three.
        assertEquals(listOf("d1", "a29", "a33"), s.model.albums.map { it.id })
        assertEquals("Set", s.model.albums.first().displayName)
        assertEquals(listOf("p1"), s.model.playlists.map { it.id })
        assertEquals(5, s.handed?.size, "the Library gets the list too")
        val asked = s.server.requests.first { it.url.parameters["IncludeItemTypes"] == "MusicAlbum" }
        assertTrue(asked.url.parameters["Fields"].orEmpty().contains("CumulativeRunTimeTicks"))

        // Another time: no new fetch of the library, and the page follows.
        s.model.show(LengthSearch.presets[2])
        assertFalse(s.model.isLoading)
        settle()
        assertEquals(1, albumRequests(s))
        assertEquals(listOf("a50"), s.model.albums.map { it.id })
        assertEquals(emptyList(), s.model.playlists)
    }

    @Test
    fun usesTheLibrarysAlbumsWhenItHasThem() = runTest {
        val library = DiscGrouping.merge(listOf(JellyfinAlbum(id = "lib", name = "From the Library", runTimeTicks = 30 * 60 * 10_000_000L)))
        val s = setup(library = library)
        s.model.show(thirty)
        assertFalse(s.model.isLoading, "nothing to wait for")
        assertEquals(listOf("lib"), s.model.albums.map { it.id })
        settle()
        assertEquals(0, albumRequests(s))
        assertEquals(listOf("p1"), s.model.playlists.map { it.id }, "playlists are still fetched")
    }

    @Test
    fun theSlidersCountAndItsLastTime() = runTest {
        val s = setup()
        assertNull(s.model.customMinutes)
        s.model.load()
        assertNull(s.model.albumCount(30), "not known while loading")
        settle()
        assertEquals(3, s.model.albumCount(30), "27 to 33: the set, 29 and 33")
        assertEquals(1, s.model.albumCount(50))
        assertEquals(0, s.model.albumCount(100))
        s.model.show(LengthSearch.custom(32))
        assertEquals(32, s.model.customMinutes)
        assertEquals(listOf("a33", "d1", "a29"), s.model.albums.map { it.id })
        // A button afterwards keeps the slider's last time.
        s.model.show(thirty)
        assertEquals(32, s.model.customMinutes)
    }

    @Test
    fun aFailedFetchShowsTheDownloadsAsOffline() = runTest {
        val s = setup(failing = true)
        s.model.downloadsChanged(listOf(downloaded("d1", "Kept", 29 * 60.0)), emptyList())
        s.model.show(thirty)
        settle()
        assertFalse(s.model.isLoading)
        assertTrue(s.model.isOffline, "the server didn't answer: the downloads, as offline")
        assertEquals(listOf("d1"), s.model.albums.map { it.id })
        assertEquals(1, s.model.albumCount(30))
    }

    private fun downloaded(id: String, title: String, seconds: Double) =
        DownloadedAlbum(id, title, "Band", null, "original", 0, 0, seconds, emptyList(), "/x")

    private fun downloadedPlaylist(id: String, seconds: Double, complete: Boolean = true) = DownloadedPlaylist(
        PlaylistManifest(id, id, downloadedAt = if (complete) 1 else null, tracks = listOf(PlaylistManifestTrack("t", "Song", durationSeconds = seconds))),
        "/p", 0, complete,
    )

    @Test
    fun offlineShowsTheDownloadsByTheirTracksLength() = runTest {
        val s = setup(online = false)
        s.model.downloadsChanged(
            listOf(
                downloaded("x1", "Live (Disc 1)", 14 * 60.0), downloaded("x2", "Live (Disc 2)", 15 * 60.0),
                downloaded("y", "Short", 12 * 60.0), downloaded("z", "No length", 0.0),
            ),
            listOf(downloadedPlaylist("mix", 31 * 60.0), downloadedPlaylist("partial", 30 * 60.0, complete = false)),
        )
        s.model.show(thirty)
        settle()
        assertTrue(s.model.isOffline)
        assertFalse(s.model.isLoading)
        assertEquals(emptyList(), s.server.requests, "nothing is asked of the server")
        assertEquals(listOf("x1"), s.model.albums.map { it.id })
        assertEquals(listOf("mix"), s.model.playlists.map { it.id })
        assertEquals(1, s.model.albumCount(30))

        // Back online: the server's list instead.
        s.online = true
        s.model.networkChanged(true)
        settle()
        assertFalse(s.model.isOffline)
        assertEquals(listOf("d1", "a29", "a33"), s.model.albums.map { it.id })
    }

    @Test
    fun surpriseIsOneOfTheAlbumsShown() = runTest {
        val s = setup()
        s.model.show(thirty)
        settle()
        val shown = s.model.albums.map { it.id }.toSet()
        repeat(20) { assertTrue(s.model.surprise()?.id in shown) }
        s.model.show(LengthSearch.custom(110))
        assertNull(s.model.surprise())
    }
}
