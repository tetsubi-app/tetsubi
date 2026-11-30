// MARK: - ArtToneStore — the playing cover's accent and backdrop dimming, worked out once

import SwiftUI
import Observation

/// The `ArtPalette.Tone` of covers, by picture URL. The backdrop (behind every
/// page), Now Playing and the mini players all want the same cover's tone at
/// the same moment: it is worked out once and they share the answer.
@MainActor
@Observable
final class ArtToneStore {
    static let shared = ArtToneStore()

    /// The last few covers' tones (reading this in a view's body keeps it up to date).
    private(set) var tones: [URL: ArtPalette.Tone] = [:]
    @ObservationIgnored private var order: [URL] = []
    @ObservationIgnored private var loading: [URL: Task<ArtPalette.Tone?, Never>] = [:]
    private static let kept = 16

    /// The tone if it is already known.
    func cached(for request: URLRequest?) -> ArtPalette.Tone? {
        request?.url.flatMap { tones[$0] }
    }

    /// The tone of the picture at `request`, loading and working it out if
    /// need be. Nil when the picture can't be had.
    func tone(for request: URLRequest) async -> ArtPalette.Tone? {
        guard let url = request.url else { return nil }
        if let known = tones[url] { return known }
        if let running = loading[url] { return await running.value }
        let task = Task<ArtPalette.Tone?, Never> {
            guard let image = await ImageCache.load(request) else { return nil }
            return await Task.detached(priority: .utility) { ArtPalette.tone(of: image) }.value
        }
        loading[url] = task
        let tone = await task.value
        loading[url] = nil
        if let tone, tones[url] == nil {
            tones[url] = tone
            order.append(url)
            if order.count > Self.kept { tones[order.removeFirst()] = nil }
        }
        return tone
    }
}
