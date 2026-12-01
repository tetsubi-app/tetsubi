// MARK: - By length — "How long have you got?": albums and playlists about as long as the time you have

import SwiftUI

// MARK: - Pills

/// The lengths in a row that wraps: 15 min, 30 min, 45 min, 1 hour, 90 min
/// and "Other…" (the slider). `selected` is blue-tinted; a slider time shows
/// on the last pill ("32 min").
struct LengthPills: View {
    var selected: LengthTarget?
    let onPick: (LengthTarget) -> Void
    let onOther: () -> Void

    @Environment(\.windowWidthClass) private var windowClass

    var body: some View {
        let custom = selected?.isCustom == true ? selected : nil
        FlowRow(spacing: Spacing.s) {
            ForEach(LengthTarget.presets) { target in
                SelectableChip(target.pillTitle, selected: target == selected) { onPick(target) }
                    .accessibilityIdentifier("LengthSearch.pill.\(target.minutes)")
            }
            SelectableChip(custom?.pillTitle ?? LengthSearch.otherTitle, selected: custom != nil, action: onOther)
                .accessibilityIdentifier("LengthSearch.pill.other")
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.horizontal, windowClass.pageMargin)
    }
}

// MARK: - Slider sheet

/// "I have 32 minutes": a slider from 5 to 120 minutes, what it will show,
/// and a button with how many albums are that long.
struct LengthPickerSheet: View {
    let model: LengthSearchViewModel
    let onShow: (LengthTarget) -> Void

    @State private var value: Double
    @Environment(\.dismiss) private var dismiss

    /// `start` is the slider time already shown, if any.
    init(model: LengthSearchViewModel, start: Int?, onShow: @escaping (LengthTarget) -> Void) {
        self.model = model
        self.onShow = onShow
        _value = State(initialValue: Double(start ?? LengthTarget.customDefault))
    }

    var body: some View {
        let minutes = Int(value.rounded())
        let target = LengthTarget.custom(minutes)
        let count = model.albums(for: target).count
        VStack(alignment: .leading, spacing: Spacing.l) {
            Text(LengthSearch.sheetTitle(minutes: minutes))
                .font(TetsubiType.sectionTitle)
                .foregroundStyle(TetsubiColors.textPrimary)
                .accessibilityAddTraits(.isHeader)
            VStack(alignment: .leading, spacing: Spacing.s) {
                // No step: a stepped slider draws a tick for each on the Mac. The value is rounded instead.
                Slider(value: $value, in: Double(LengthTarget.customRange.lowerBound)...Double(LengthTarget.customRange.upperBound))
                    .tint(TetsubiColors.blue)
                    .accessibilityLabel("Minutes")
                    .accessibilityValue("\(minutes) minutes")
                    .accessibilityIdentifier("LengthSearch.slider")
                Text(LengthSearch.sheetCaption(minutes: minutes))
                    .font(TetsubiType.caption)
                    .foregroundStyle(TetsubiColors.textSecondary)
            }
            HStack(spacing: Spacing.m) {
                Spacer(minLength: 0)
                ActionChip("Cancel") { dismiss() }
                PrimaryButton(LengthSearch.sheetButton(albums: count), enabled: count > 0,
                              working: model.isLoading) {
                    dismiss()
                    onShow(target)
                }
                .accessibilityIdentifier("LengthSearch.show")
            }
            Spacer(minLength: 0)
        }
        .padding(Spacing.xl)
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .top)
        .background(TetsubiColors.navy)
        .presentationDetents([.height(240)])
        .preferredColorScheme(.dark)
        #if os(macOS)
        .frame(width: 380.scaled, height: 220.scaled)
        #endif
        .task { model.loadIfNeeded() }
    }
}

// MARK: - Results page

/// The albums and playlists about as long as a time: "About 30 minutes".
/// The pills switch the time in place; Surprise me plays one of the albums
/// shown. Albums are on the shared grid with their length over the cover,
/// playlists are rows with theirs at the end.
struct LengthResultsPage: View {
    let api: JellyfinAPI?
    let model: LengthSearchViewModel

    @State private var target: LengthTarget
    @State private var showsPicker = false

    @Environment(\.dismiss) private var dismiss
    @Environment(\.windowWidthClass) private var windowClass

    init(api: JellyfinAPI?, model: LengthSearchViewModel, initial: LengthTarget) {
        self.api = api
        self.model = model
        _target = State(initialValue: initial)
    }

    var body: some View {
        let albums = model.albums(for: target)
        let playlists = model.playlists(for: target)
        HeaderedPage {
            PageHeader(nil, onBack: { dismiss() }) { PageControls(density: true) }
            PageTitle(target.pageTitle)
            if model.isOffline { Banner.offline }
        } content: {
            ScrollView {
                VStack(alignment: .leading, spacing: 0) {
                    LengthPills(selected: target, onPick: { target = $0 }, onOther: { showsPicker = true })
                        .padding(.top, windowClass.underHeaderGap)
                    if model.isLoading {
                        LoadingSpinner()
                    } else {
                        surpriseRow(albums: albums, playlists: playlists)
                        if albums.isEmpty, playlists.isEmpty {
                            EmptyState(LengthSearch.emptyText(target), systemImage: "clock")
                        } else {
                            results(albums: albums, playlists: playlists)
                        }
                    }
                }
                .padding(.bottom, Spacing.xl)
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
        }
        .ownsItsHeader(isDetail: true)
        .sheet(isPresented: $showsPicker) {
            LengthPickerSheet(model: model, start: target.isCustom ? target.minutes : nil) { target = $0 }
        }
        // Each time the page opens, and again when the connection changes.
        .task(id: NetworkMonitor.shared.isConnected) { model.load() }
        .onTabSelected { model.load() }
    }

    /// "Surprise me" and "14 albums · 2 playlists · 25 to 35 min"; the summary
    /// drops under the button where the two don't fit side by side.
    private func surpriseRow(albums: [JellyfinAlbum], playlists: [JellyfinPlaylist]) -> some View {
        FlowRow(spacing: Spacing.m) {
            PrimaryButton(LengthSearch.surpriseTitle, systemImage: "play.fill", enabled: !albums.isEmpty) {
                if let album = albums.randomElement() { QueueActions.play(album: album) }
            }
            .accessibilityIdentifier("LengthSearch.surprise")
            Text(LengthSearch.summary(albums: albums.count, playlists: playlists.count, target: target))
                .font(TetsubiType.body)
                .foregroundStyle(TetsubiColors.textSecondary)
                .lineLimit(1)
                .accessibilityIdentifier("LengthSearch.summary")
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.horizontal, windowClass.pageMargin)
        .padding(.vertical, Spacing.l)
    }

    @ViewBuilder
    private func results(albums: [JellyfinAlbum], playlists: [JellyfinPlaylist]) -> some View {
        if !albums.isEmpty {
            CardGridContent { metrics in
                ForEach(albums) { album in
                    AlbumCardLink(api: api, album: album, width: metrics.cardWidth,
                                  isDownloaded: LibraryOffline.isDownloaded(album),
                                  length: LengthSearch.lengthText(seconds: album.lengthSeconds))
                }
            }
        }
        if !playlists.isEmpty {
            ListGridContent {
                ForEach(playlists) { playlist in
                    PlaylistListRow(api: api, playlist: playlist,
                                    length: LengthSearch.lengthText(seconds: Int(playlist.duration)))
                }
            }
            .padding(.top, albums.isEmpty ? 0 : Spacing.l)
        }
    }
}
