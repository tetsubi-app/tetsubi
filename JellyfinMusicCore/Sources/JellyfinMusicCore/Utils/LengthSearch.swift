// MARK: - LengthSearch — albums and playlists by running time ("How long have you got?")

import Foundation

/// A length to look for: one of the five buttons, or a time picked with the
/// slider. Lengths are whole minutes.
public struct LengthTarget: Hashable, Sendable, Identifiable {
    /// The time aimed at, in minutes.
    public let minutes: Int
    /// Picked with the slider ("Other…"), not one of the buttons.
    public let isCustom: Bool

    public var id: String { (isCustom ? "custom-" : "preset-") + String(minutes) }

    private init(minutes: Int, isCustom: Bool) {
        self.minutes = minutes
        self.isCustom = isCustom
    }

    /// The buttons: 15, 30, 45, 60 and 90 minutes.
    public static let presets: [LengthTarget] = [15, 30, 45, 60, 90].map { LengthTarget(minutes: $0, isCustom: false) }

    /// The slider's range and where it starts.
    public static let customRange = 5...120
    public static let customDefault = 30

    /// A slider time, kept within 5 to 120 minutes.
    public static func custom(_ minutes: Int) -> LengthTarget {
        LengthTarget(minutes: min(max(minutes, customRange.lowerBound), customRange.upperBound), isCustom: true)
    }

    /// The lengths shown, in minutes, both ends included: 15 is 10 to 20,
    /// 30 is 25 to 35, 45 is 38 to 52, an hour is 52 to 68, 90 is 75 to 105;
    /// a slider time is 3 either side.
    public var window: ClosedRange<Int> {
        if isCustom { return (minutes - 3)...(minutes + 3) }
        switch minutes {
        case 15: return 10...20
        case 30: return 25...35
        case 45: return 38...52
        case 60: return 52...68
        case 90: return 75...105
        default: return (minutes - 3)...(minutes + 3)
        }
    }

    /// On its button: "15 min", "1 hour", "90 min"; a slider time "32 min".
    public var pillTitle: String {
        !isCustom && minutes == 60 ? "1 hour" : "\(minutes) min"
    }

    /// The results page's title: "About 30 minutes", "About 1 hour"; a slider time "32 minutes".
    public var pageTitle: String {
        if isCustom { return "\(minutes) minutes" }
        return minutes == 60 ? "About 1 hour" : "About \(minutes) minutes"
    }
}

/// The rule and the wording, the same as Kotlin's `LengthSearch`.
public enum LengthSearch {

    /// The slider button's title while no slider time is shown.
    public static let otherTitle = "Other…"
    public static let sectionTitle = "How long have you got?"
    public static let surpriseTitle = "Surprise me"

    /// A length in whole minutes: seconds to the nearest minute, halves up.
    public static func minutes(seconds: Int) -> Int { (seconds + 30) / 60 }

    /// Whether something `seconds` long is shown for `target`. Nothing without a length is.
    public static func includes(seconds: Int, target: LengthTarget) -> Bool {
        seconds > 0 && target.window.contains(minutes(seconds: seconds))
    }

    /// The `items` shown for `target`, nearest its time first; the same
    /// distance by name (whatever the case), then by id.
    public static func matches<Item>(_ items: [Item], target: LengthTarget, seconds: (Item) -> Int,
                                     name: (Item) -> String, id: (Item) -> String) -> [Item] {
        let aim = target.minutes * 60
        return items
            .filter { includes(seconds: seconds($0), target: target) }
            .map { (item: $0, distance: abs(seconds($0) - aim), name: name($0).lowercased(), id: id($0)) }
            .sorted { a, b in
                if a.distance != b.distance { return a.distance < b.distance }
                if a.name != b.name { return a.name < b.name }
                return a.id < b.id
            }
            .map(\.item)
    }

    public static func albums(_ albums: [JellyfinAlbum], target: LengthTarget) -> [JellyfinAlbum] {
        matches(albums, target: target, seconds: \.lengthSeconds, name: \.displayName, id: \.id)
    }

    public static func playlists(_ playlists: [JellyfinPlaylist], target: LengthTarget) -> [JellyfinPlaylist] {
        matches(playlists, target: target, seconds: { Int($0.duration) }, name: \.name, id: \.id)
    }

    // MARK: Wording

    /// A length on a cover or a row: "29 min", from an hour "1h 4m", "1h" on the hour.
    public static func lengthText(seconds: Int) -> String {
        let total = minutes(seconds: seconds)
        if total < 60 { return "\(total) min" }
        let (h, m) = (total / 60, total % 60)
        return m == 0 ? "\(h)h" : "\(h)h \(m)m"
    }

    /// "25 to 35 min".
    public static func rangeText(_ target: LengthTarget) -> String {
        "\(target.window.lowerBound) to \(target.window.upperBound) min"
    }

    /// "14 albums · 2 playlists · 25 to 35 min"; a count of none is left out.
    public static func summary(albums: Int, playlists: Int, target: LengthTarget) -> String {
        var parts: [String] = []
        if albums > 0 { parts.append(albums == 1 ? "1 album" : "\(albums) albums") }
        if playlists > 0 { parts.append(playlists == 1 ? "1 playlist" : "\(playlists) playlists") }
        parts.append(rangeText(target))
        return parts.joined(separator: " · ")
    }

    /// "Nothing between 10 and 20 minutes."
    public static func emptyText(_ target: LengthTarget) -> String {
        "Nothing between \(target.window.lowerBound) and \(target.window.upperBound) minutes."
    }

    /// The slider sheet's title: "I have 32 minutes".
    public static func sheetTitle(minutes: Int) -> String { "I have \(minutes) minutes" }

    /// Under the slider: "Shows 29 to 35 min, nearest first".
    public static func sheetCaption(minutes: Int) -> String {
        "Shows \(rangeText(.custom(minutes))), nearest first"
    }

    /// The slider sheet's button: "Show 9 albums", "Show 1 album"; with none, "Nothing that long".
    public static func sheetButton(albums: Int) -> String {
        switch albums {
        case ..<1: "Nothing that long"
        case 1: "Show 1 album"
        default: "Show \(albums) albums"
        }
    }
}
