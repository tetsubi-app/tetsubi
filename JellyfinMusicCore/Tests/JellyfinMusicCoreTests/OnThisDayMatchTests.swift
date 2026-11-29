import XCTest
@testable import JellyfinMusicCore

/// Home's On This Day: which albums match today's month and day.
final class OnThisDayMatchTests: XCTestCase {

    private func album(_ id: String, _ date: String) -> JellyfinAlbum {
        JellyfinAlbum(id: id, name: id, serverId: nil, premiereDate: date, productionYear: nil,
                      albumArtists: nil, album: nil, imageTags: nil, runTimeTicks: nil, type: "MusicAlbum", userData: nil)
    }

    func testMatchesTodayInEarlierYearsMostRecentFirst() {
        var utc = Calendar(identifier: .gregorian)
        utc.timeZone = TimeZone(identifier: "UTC")!
        let today = utc.date(from: DateComponents(year: 2026, month: 11, day: 10))!
        let matches = DateFilterHelper.onThisDayMatches([
            album("old", "2008-11-10T00:00:00.0000000Z"),
            album("recent", "2021-11-10T00:00:00.0000000Z"),
            album("wrongDay", "2008-11-11T00:00:00.0000000Z"),
            album("thisYear", "2026-11-10T00:00:00.0000000Z"),
        ], today: today, calendar: utc)
        XCTAssertEqual(matches.map(\.album.id), ["recent", "old"])
        XCTAssertEqual(matches.map(\.yearsAgo), [5, 18])
        XCTAssertEqual(DateFilterHelper.onThisDayLimit, 12)
    }

    /// A phone five hours behind UTC: an album released on 10 November is stored as midnight UTC, which is the
    /// evening of 9 November there. It must still match 10 November, and not 9 November.
    func testPhoneBehindUTCStillMatchesTheReleaseDay() {
        var phone = Calendar(identifier: .gregorian)
        phone.timeZone = TimeZone(secondsFromGMT: -5 * 3600)!
        let tenth = phone.date(from: DateComponents(year: 2026, month: 11, day: 10, hour: 12))!
        let ninth = phone.date(from: DateComponents(year: 2026, month: 11, day: 9, hour: 12))!
        let albums = [album("tenth", "2008-11-10T00:00:00.0000000Z"), album("ninth", "2008-11-09T00:00:00.0000000Z")]
        XCTAssertEqual(DateFilterHelper.onThisDayMatches(albums, today: tenth, calendar: phone).map(\.album.id), ["tenth"])
        XCTAssertEqual(DateFilterHelper.onThisDayMatches(albums, today: ninth, calendar: phone).map(\.album.id), ["ninth"])
    }

    /// An album with only a year counts as released on 1 January, at midnight UTC like any other release date.
    /// Wherever the phone is, it must match 1 January with the right number of years, and not 31 December.
    func testYearOnlyAlbumMatchesFirstOfJanuaryAheadOfAndBehindUTC() {
        let yearOnly = JellyfinAlbum(id: "yearOnly", name: "yearOnly", serverId: nil, premiereDate: nil,
                                     productionYear: 2008, albumArtists: nil, album: nil, imageTags: nil,
                                     runTimeTicks: nil, type: "MusicAlbum", userData: nil)
        XCTAssertEqual(yearOnly.releaseDate, Date(timeIntervalSince1970: 1_199_145_600))   // 2008-01-01T00:00:00Z
        for zone in ["Asia/Tokyo", "America/Los_Angeles"] {
            var phone = Calendar(identifier: .gregorian)
            phone.timeZone = TimeZone(identifier: zone)!
            let newYear = phone.date(from: DateComponents(year: 2026, month: 1, day: 1, hour: 12))!
            let newYearsEve = phone.date(from: DateComponents(year: 2026, month: 12, day: 31, hour: 12))!
            let matches = DateFilterHelper.onThisDayMatches([yearOnly], today: newYear, calendar: phone)
            XCTAssertEqual(matches.map(\.album.id), ["yearOnly"], zone)
            XCTAssertEqual(matches.map(\.yearsAgo), [18], zone)
            XCTAssertTrue(DateFilterHelper.onThisDayMatches([yearOnly], today: newYearsEve, calendar: phone).isEmpty, zone)
        }
    }
}
