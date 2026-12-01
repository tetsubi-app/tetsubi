// MARK: - LengthSearchTests — albums and playlists by running time

import XCTest
@testable import JellyfinMusicCore

final class LengthSearchTests: XCTestCase {

    private func album(_ id: String, _ name: String, seconds: Int?, artist: String = "Artist") -> JellyfinAlbum {
        JellyfinAlbum(id: id, name: name, serverId: nil, premiereDate: nil, productionYear: nil,
                      albumArtists: [JellyfinPerson(id: nil, name: artist, serverId: nil)], album: nil,
                      imageTags: nil, runTimeTicks: seconds.map { Int64($0) * 10_000_000 },
                      type: "MusicAlbum", userData: nil)
    }

    private func playlist(_ id: String, _ name: String, seconds: Int) -> JellyfinPlaylist {
        JellyfinPlaylist(id: id, name: name, songCount: 3, runTimeTicks: Int64(seconds) * 10_000_000)
    }

    private var thirty: LengthTarget { LengthTarget.presets[1] }

    // MARK: Windows

    func testPresetWindows() {
        XCTAssertEqual(LengthTarget.presets.map(\.minutes), [15, 30, 45, 60, 90])
        XCTAssertEqual(LengthTarget.presets.map(\.window), [10...20, 25...35, 38...52, 52...68, 75...105])
        XCTAssertFalse(LengthTarget.presets.contains(where: \.isCustom))
    }

    func testCustomWindowIsThreeEitherSide() {
        XCTAssertEqual(LengthTarget.custom(32).window, 29...35)
        XCTAssertEqual(LengthTarget.custom(5).window, 2...8)
        XCTAssertEqual(LengthTarget.custom(120).window, 117...123)
        // A slider time on a button's number keeps the slider's window.
        XCTAssertEqual(LengthTarget.custom(30).window, 27...33)
        XCTAssertNotEqual(LengthTarget.custom(30), thirty)
    }

    func testCustomIsKeptWithinTheSlider() {
        XCTAssertEqual(LengthTarget.custom(1).minutes, 5)
        XCTAssertEqual(LengthTarget.custom(500).minutes, 120)
        XCTAssertEqual(LengthTarget.customDefault, 30)
    }

    // MARK: Rounding

    func testMinutesRoundHalvesUp() {
        XCTAssertEqual(LengthSearch.minutes(seconds: 24 * 60 + 29), 24)
        XCTAssertEqual(LengthSearch.minutes(seconds: 24 * 60 + 30), 25)
        XCTAssertEqual(LengthSearch.minutes(seconds: 35 * 60 + 29), 35)
        XCTAssertEqual(LengthSearch.minutes(seconds: 35 * 60 + 30), 36)
        XCTAssertEqual(LengthSearch.minutes(seconds: 29), 0)
    }

    func testWindowEdges() {
        XCTAssertFalse(LengthSearch.includes(seconds: 24 * 60 + 29, target: thirty))
        XCTAssertTrue(LengthSearch.includes(seconds: 24 * 60 + 30, target: thirty))
        XCTAssertTrue(LengthSearch.includes(seconds: 35 * 60 + 29, target: thirty))
        XCTAssertFalse(LengthSearch.includes(seconds: 35 * 60 + 30, target: thirty))
        // 52 minutes is in both 45 min and 1 hour.
        XCTAssertTrue(LengthSearch.includes(seconds: 52 * 60, target: LengthTarget.presets[2]))
        XCTAssertTrue(LengthSearch.includes(seconds: 52 * 60, target: LengthTarget.presets[3]))
    }

    func testNoLengthIsNeverIncluded() {
        XCTAssertFalse(LengthSearch.includes(seconds: 0, target: .custom(5)))
        let found = LengthSearch.albums([album("a", "None", seconds: nil), album("b", "Zero", seconds: 0),
                                         album("c", "Short", seconds: 4 * 60)], target: .custom(5))
        XCTAssertEqual(found.map(\.id), ["c"])
    }

    // MARK: Order

    func testNearestFirstThenNameThenId() {
        let aim = 30 * 60
        let albums = [
            album("5", "zebra", seconds: aim + 60),
            album("4", "Apple", seconds: aim - 60),
            album("3", "Exact", seconds: aim),
            album("2", "apple", seconds: aim + 60),
            album("1", "Apple", seconds: aim + 60),
            album("0", "Far", seconds: aim + 300),
            album("9", "Out", seconds: aim + 600)
        ]
        // The same distance: by name whatever the case, then by id.
        XCTAssertEqual(LengthSearch.albums(albums, target: thirty).map(\.id), ["3", "1", "2", "4", "5", "0"])
    }

    func testDistanceIsInSecondsNotMinutes() {
        let aim = 30 * 60
        let albums = [album("a", "A", seconds: aim + 20), album("b", "B", seconds: aim - 10)]
        XCTAssertEqual(LengthSearch.albums(albums, target: thirty).map(\.id), ["b", "a"])
    }

    func testPlaylists() {
        let lists = [playlist("p1", "Walk", seconds: 33 * 60), playlist("p2", "Long", seconds: 80 * 60),
                     playlist("p3", "Run", seconds: 29 * 60), playlist("p4", "Empty", seconds: 0)]
        XCTAssertEqual(LengthSearch.playlists(lists, target: thirty).map(\.id), ["p3", "p1"])
    }

    // MARK: Multi-disc

    func testMergedAlbumIsAsLongAsItsDiscsTogether() {
        let merged = DiscGrouping.merge([
            album("d1", "Opera (Disc 1)", seconds: 14 * 60),
            album("d2", "Opera (Disc 2)", seconds: 15 * 60),
            album("s", "Single", seconds: 14 * 60)
        ])
        XCTAssertEqual(merged.map(\.displayName), ["Opera", "Single"])
        XCTAssertEqual(merged[0].lengthSeconds, 29 * 60)
        XCTAssertEqual(merged[1].lengthSeconds, 14 * 60)
        // 29 minutes together: in "30 min"; the single 14 minute album is not.
        XCTAssertEqual(LengthSearch.albums(merged, target: thirty).map(\.id), ["d1"])
        // Neither disc alone counts for "15 min"; the single album does.
        XCTAssertEqual(LengthSearch.albums(merged, target: LengthTarget.presets[0]).map(\.id), ["s"])
    }

    func testMergedAlbumWithADiscOfUnknownLength() {
        let merged = DiscGrouping.merge([album("d1", "Opera (Disc 1)", seconds: 14 * 60),
                                         album("d2", "Opera (Disc 2)", seconds: nil)])
        XCTAssertEqual(merged[0].lengthSeconds, 14 * 60)
    }

    func testDownloadedAlbumsTakeTheirLengthAndMergeDiscs() {
        let albums = LibraryViewModel.downloadedAlbums(
            ids: ["d1", "d2", "s"],
            info: { id in
                switch id {
                case "d1": ("Opera (Disc 1)", "Artist")
                case "d2": ("Opera (Disc 2)", "Artist")
                default: ("Single", "Artist")
                }
            },
            durations: ["d1": 840.6, "d2": 900.2])
        XCTAssertEqual(albums.map(\.displayName), ["Opera", "Single"])
        XCTAssertEqual(albums[0].lengthSeconds, 1740)
        XCTAssertEqual(albums[1].lengthSeconds, 0)
    }

    // MARK: Decoding

    func testAlbumLengthFallsBackToTheCumulativeOne() throws {
        func decode(_ json: String) throws -> JellyfinAlbum {
            try JSONDecoder().decode(JellyfinAlbum.self, from: Data(json.utf8))
        }
        let both = try decode(#"{"Id":"a","Name":"A","RunTimeTicks":18000000000,"CumulativeRunTimeTicks":6000000000}"#)
        XCTAssertEqual(both.lengthSeconds, 1800)
        let cumulative = try decode(#"{"Id":"a","Name":"A","CumulativeRunTimeTicks":18000000000}"#)
        XCTAssertEqual(cumulative.lengthSeconds, 1800)
        let zero = try decode(#"{"Id":"a","Name":"A","RunTimeTicks":0,"CumulativeRunTimeTicks":18000000000}"#)
        XCTAssertEqual(zero.lengthSeconds, 1800)
        let neither = try decode(#"{"Id":"a","Name":"A","AlbumArtists":[{"Name":"X","Id":"x"}]}"#)
        XCTAssertNil(neither.runTimeTicks)
        XCTAssertEqual(neither.lengthSeconds, 0)
        XCTAssertEqual(neither.artistName, "X")
    }

    // MARK: Wording

    func testPillAndPageTitles() {
        XCTAssertEqual(LengthTarget.presets.map(\.pillTitle), ["15 min", "30 min", "45 min", "1 hour", "90 min"])
        XCTAssertEqual(LengthTarget.presets.map(\.pageTitle),
                       ["About 15 minutes", "About 30 minutes", "About 45 minutes", "About 1 hour", "About 90 minutes"])
        XCTAssertEqual(LengthTarget.custom(32).pillTitle, "32 min")
        XCTAssertEqual(LengthTarget.custom(32).pageTitle, "32 minutes")
        XCTAssertEqual(LengthTarget.custom(60).pillTitle, "60 min")
        XCTAssertEqual(LengthTarget.custom(60).pageTitle, "60 minutes")
        XCTAssertEqual(LengthSearch.otherTitle, "Other…")
        XCTAssertEqual(LengthSearch.sectionTitle, "How long have you got?")
        XCTAssertEqual(LengthSearch.surpriseTitle, "Surprise me")
    }

    func testLengthText() {
        XCTAssertEqual(LengthSearch.lengthText(seconds: 29 * 60), "29 min")
        XCTAssertEqual(LengthSearch.lengthText(seconds: 28 * 60 + 30), "29 min")
        XCTAssertEqual(LengthSearch.lengthText(seconds: 59 * 60 + 29), "59 min")
        XCTAssertEqual(LengthSearch.lengthText(seconds: 59 * 60 + 30), "1h")
        XCTAssertEqual(LengthSearch.lengthText(seconds: 60 * 60), "1h")
        XCTAssertEqual(LengthSearch.lengthText(seconds: 64 * 60), "1h 4m")
        XCTAssertEqual(LengthSearch.lengthText(seconds: 120 * 60), "2h")
        XCTAssertEqual(LengthSearch.lengthText(seconds: 105 * 60 + 10), "1h 45m")
    }

    func testSummary() {
        XCTAssertEqual(LengthSearch.rangeText(thirty), "25 to 35 min")
        XCTAssertEqual(LengthSearch.summary(albums: 14, playlists: 2, target: thirty),
                       "14 albums · 2 playlists · 25 to 35 min")
        XCTAssertEqual(LengthSearch.summary(albums: 1, playlists: 1, target: thirty),
                       "1 album · 1 playlist · 25 to 35 min")
        XCTAssertEqual(LengthSearch.summary(albums: 3, playlists: 0, target: thirty), "3 albums · 25 to 35 min")
        XCTAssertEqual(LengthSearch.summary(albums: 0, playlists: 2, target: thirty), "2 playlists · 25 to 35 min")
        XCTAssertEqual(LengthSearch.summary(albums: 0, playlists: 0, target: .custom(32)), "29 to 35 min")
    }

    func testEmptyAndSheetWording() {
        XCTAssertEqual(LengthSearch.emptyText(LengthTarget.presets[0]), "Nothing between 10 and 20 minutes.")
        XCTAssertEqual(LengthSearch.sheetTitle(minutes: 32), "I have 32 minutes")
        XCTAssertEqual(LengthSearch.sheetCaption(minutes: 32), "Shows 29 to 35 min, nearest first")
        XCTAssertEqual(LengthSearch.sheetButton(albums: 9), "Show 9 albums")
        XCTAssertEqual(LengthSearch.sheetButton(albums: 1), "Show 1 album")
        XCTAssertEqual(LengthSearch.sheetButton(albums: 0), "Nothing that long")
    }

    // MARK: View model

    @MainActor
    func testOnlineMergesDiscsAndPicksByLength() async {
        let fetched = [album("d1", "Opera (Disc 1)", seconds: 14 * 60), album("d2", "Opera (Disc 2)", seconds: 15 * 60),
                       album("x", "Other", seconds: 90 * 60)]
        let model = LengthSearchViewModel(isOnline: { true }, fetchAlbums: { fetched },
                                          fetchPlaylists: { [self.playlist("p", "Walk", seconds: 31 * 60)] },
                                          downloadedAlbums: { [self.album("local", "Local", seconds: 30 * 60)] })
        await model.run(0)
        XCTAssertTrue(model.hasLoaded)
        XCTAssertFalse(model.isOffline)
        XCTAssertFalse(model.isLoading)
        XCTAssertEqual(model.albums(for: thirty).map(\.displayName), ["Opera"])
        XCTAssertEqual(model.playlists(for: thirty).map(\.id), ["p"])
    }

    @MainActor
    func testOfflineShowsDownloadsOnly() async {
        let model = LengthSearchViewModel(isOnline: { false }, fetchAlbums: { XCTFail("asked the server"); return [] },
                                          downloadedAlbums: { [self.album("local", "Local", seconds: 30 * 60)] },
                                          downloadedPlaylists: { [self.playlist("lp", "Saved", seconds: 26 * 60)] })
        await model.run(0)
        XCTAssertTrue(model.isOffline)
        XCTAssertEqual(model.albums(for: thirty).map(\.id), ["local"])
        XCTAssertEqual(model.playlists(for: thirty).map(\.id), ["lp"])
    }

    @MainActor
    func testServerNotReachedFallsBackToDownloads() async {
        struct Unreachable: Error {}
        let model = LengthSearchViewModel(isOnline: { true }, fetchAlbums: { throw Unreachable() },
                                          fetchPlaylists: { throw Unreachable() },
                                          downloadedAlbums: { [self.album("local", "Local", seconds: 30 * 60)] })
        await model.run(0)
        XCTAssertTrue(model.isOffline)
        XCTAssertEqual(model.albums(for: thirty).map(\.id), ["local"])
    }

    @MainActor
    func testAnOlderLoadDoesNotReplaceANewerOne() async {
        let model = LengthSearchViewModel(isOnline: { true }, fetchAlbums: { [self.album("a", "A", seconds: 1800)] })
        await model.run(0)
        // Turn 7 was never started by `load()`: its answer is dropped.
        await model.run(7)
        XCTAssertEqual(model.albums.map(\.id), ["a"])
    }
}
