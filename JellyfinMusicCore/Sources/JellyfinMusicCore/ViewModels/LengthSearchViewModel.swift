// MARK: - LengthSearchViewModel — every album and playlist with its length, for "How long have you got?"

import Foundation
import Observation

/// Holds the whole album list (discs merged, as the Library shows them) and
/// the playlists, and picks from them by length (`LengthSearch`). Fetched
/// when the page first opens and again, quietly, each time it opens after
/// that. Offline, or when the server can't be reached: the downloads only.
@Observable
@MainActor
public final class LengthSearchViewModel {

    // MARK: Published state

    /// Every album, discs merged; a merged album's length is its discs' total.
    public private(set) var albums: [JellyfinAlbum] = []
    public private(set) var playlists: [JellyfinPlaylist] = []
    /// True until the first list arrives.
    public private(set) var isLoading = false
    public private(set) var hasLoaded = false
    /// What's held is the downloads only.
    public private(set) var isOffline = false

    // MARK: Dependencies

    private let isOnline: @MainActor () -> Bool
    private let fetchAlbums: () async throws -> [JellyfinAlbum]
    private let fetchPlaylists: () async throws -> [JellyfinPlaylist]
    private let downloadedAlbums: () async -> [JellyfinAlbum]
    private let downloadedPlaylists: @MainActor () -> [JellyfinPlaylist]
    /// Only the newest load's answer is kept.
    private var loadCount = 0

    // MARK: Init

    public convenience init(api: JellyfinAPI) {
        self.init(
            isOnline: { NetworkMonitor.shared.isConnected },
            fetchAlbums: {
                try await withCheckedThrowingContinuation { cont in
                    api.allMusicAlbums { cont.resume(with: $0) }
                }
            },
            fetchPlaylists: {
                try await withCheckedThrowingContinuation { cont in
                    api.playlists { cont.resume(with: $0) }
                }
            },
            downloadedAlbums: { await Self.downloadedAlbumsOnDisk() },
            downloadedPlaylists: { PlaylistDownloadPaths.offlinePlaylists() }
        )
    }

    /// The network and the lists are replaceable for tests.
    init(isOnline: @escaping @MainActor () -> Bool,
         fetchAlbums: @escaping () async throws -> [JellyfinAlbum],
         fetchPlaylists: @escaping () async throws -> [JellyfinPlaylist] = { [] },
         downloadedAlbums: @escaping () async -> [JellyfinAlbum] = { [] },
         downloadedPlaylists: @escaping @MainActor () -> [JellyfinPlaylist] = { [] }) {
        self.isOnline = isOnline
        self.fetchAlbums = fetchAlbums
        self.fetchPlaylists = fetchPlaylists
        self.downloadedAlbums = downloadedAlbums
        self.downloadedPlaylists = downloadedPlaylists
    }

    /// The downloaded albums (discs merged), each with its length read from its files.
    nonisolated static func downloadedAlbumsOnDisk() async -> [JellyfinAlbum] {
        let ids = DownloadPaths.downloadedAlbumIDs().sorted()
        var durations: [String: TimeInterval] = [:]
        for id in ids {
            if let seconds = await DownloadPaths.albumDuration(albumID: id) { durations[id] = seconds }
        }
        return LibraryViewModel.downloadedAlbums(ids: ids, durations: durations)
    }

    // MARK: Loading

    /// Loads the lists if they haven't been yet (the slider sheet's count).
    public func loadIfNeeded() {
        if !hasLoaded, !isLoading { load() }
    }

    /// Call as the page opens and when the network changes. The spinner
    /// shows only while there is nothing to show yet.
    public func load() {
        loadCount += 1
        let turn = loadCount
        if !hasLoaded { isLoading = true }
        Task { await run(turn) }
    }

    /// One load; `load()` starts it. Tests await it.
    func run(_ turn: Int) async {
        if isOnline() {
            // Both at once. Playlists that can't be listed just don't show;
            // the albums decide whether the server was reached.
            async let listed = (try? await fetchPlaylists()) ?? []
            let fetched = try? await fetchAlbums()
            let playlists = await listed
            if let fetched {
                finish(turn, albums: DiscGrouping.merge(fetched), playlists: playlists, offline: false)
                return
            }
        }
        let local = await downloadedAlbums()
        finish(turn, albums: local, playlists: downloadedPlaylists(), offline: true)
    }

    private func finish(_ turn: Int, albums: [JellyfinAlbum], playlists: [JellyfinPlaylist], offline: Bool) {
        guard turn == loadCount else { return }
        self.albums = albums
        self.playlists = playlists
        isOffline = offline
        hasLoaded = true
        isLoading = false
    }

    // MARK: Picking

    /// The albums about `target` long, nearest first.
    public func albums(for target: LengthTarget) -> [JellyfinAlbum] {
        LengthSearch.albums(albums, target: target)
    }

    /// The playlists about `target` long, nearest first.
    public func playlists(for target: LengthTarget) -> [JellyfinPlaylist] {
        LengthSearch.playlists(playlists, target: target)
    }
}
