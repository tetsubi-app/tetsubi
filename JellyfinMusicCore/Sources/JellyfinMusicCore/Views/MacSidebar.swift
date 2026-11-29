// MARK: - MacSidebar — the Mac shell's sidebar (expanded) and rail (medium)

import SwiftUI

#if os(macOS)
/// Expanded windows: the 240 pt sidebar. The brand row, the five destinations
/// (the open one blue-tinted with blue text), the first few playlists (a tap
/// opens one on Library) and the connection row at the bottom.
struct ShellSidebar: View {
    let selection: AppTab
    let playlists: [JellyfinPlaylist]
    let serverName: String
    let online: Bool
    let onPick: (ShellPick) -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            SidebarBrandRow().padding(.horizontal, Spacing.s)
            VStack(spacing: Spacing.xs) {
                ForEach(AppTab.allCases, id: \.self) { tab in
                    destination(tab)
                }
            }
            .padding(.top, Spacing.m)
            if !playlists.isEmpty {
                Text("Playlists")
                    .font(TetsubiType.caption).foregroundStyle(TetsubiColors.textSecondary)
                    .padding(.leading, Spacing.m)
                    .padding(.top, Spacing.xl)
                    .padding(.bottom, Spacing.xs)
                    .accessibilityAddTraits(.isHeader)
            }
            // Takes the room left, so the connection row stays at the bottom.
            ScrollView {
                VStack(spacing: 0) {
                    ForEach(playlists) { playlist in
                        playlistRow(playlist)
                    }
                }
            }
            SidebarConnectionRow(serverName: serverName, online: online)
        }
        .padding(Spacing.m)
        .frame(width: MacShellLogic.sidebarWidth.scaled)
        .frame(maxHeight: .infinity)
        .shellNavigationSurface()
    }

    private func destination(_ tab: AppTab) -> some View {
        let selected = tab == selection
        return Button { onPick(.tab(tab)) } label: {
            HStack(spacing: Spacing.m) {
                Image(systemName: tab.systemImage)
                    .font(.system(size: 18.scaled))
                    .frame(width: 24.scaled)
                Text(LocalizedStringKey(tab.title))
                    .font(TetsubiType.rowTitle)
                    .lineLimit(1)
                Spacer(minLength: 0)
            }
            .foregroundStyle(selected ? TetsubiColors.blue : TetsubiColors.textPrimary)
            .padding(.horizontal, Spacing.m)
            .frame(height: 40.scaled)
            .background(selected ? TetsubiColors.blueTint : Color.clear,
                        in: RoundedRectangle(cornerRadius: Radii.card))
            .contentShape(RoundedRectangle(cornerRadius: Radii.card))
        }
        .buttonStyle(.plain)
        .accessibilityLabel(Text(LocalizedStringKey(tab.title)))
        .accessibilityAddTraits(selected ? [.isSelected] : [])
    }

    private func playlistRow(_ playlist: JellyfinPlaylist) -> some View {
        Button { onPick(.playlist(playlist)) } label: {
            HStack(spacing: Spacing.m) {
                Image(systemName: "music.note.list")
                    .font(.system(size: 16.scaled))
                    .foregroundStyle(TetsubiColors.textSecondary)
                    .frame(width: 24.scaled)
                Text(playlist.name)
                    .font(TetsubiType.body).foregroundStyle(TetsubiColors.textPrimary)
                    .lineLimit(1)
                Spacer(minLength: 0)
            }
            .padding(.horizontal, Spacing.m)
            .frame(height: 36.scaled)
            .contentShape(RoundedRectangle(cornerRadius: Radii.thumb))
        }
        .buttonStyle(.plain)
        .accessibilityLabel("Playlist, \(playlist.name)")
    }
}

/// Medium windows: the 80 pt rail. The disc, then the five destinations as
/// icon over label, the open one in blue on a blue-tinted pill. It scrolls
/// when the window is too short for all five.
struct ShellRail: View {
    let selection: AppTab
    let onPick: (ShellPick) -> Void

    var body: some View {
        ScrollView {
            VStack(spacing: Spacing.xs) {
                Image("DiscLogo")
                    .resizable().scaledToFill()
                    .frame(width: 32.scaled, height: 32.scaled)
                    .clipShape(Circle())
                    .padding(.bottom, Spacing.m)
                    .accessibilityHidden(true)
                ForEach(AppTab.allCases, id: \.self) { tab in
                    destination(tab)
                }
            }
            .padding(.vertical, Spacing.m)
            .frame(maxWidth: .infinity)
        }
        .frame(width: MacShellLogic.railWidth.scaled)
        .frame(maxHeight: .infinity)
        .shellNavigationSurface()
    }

    private func destination(_ tab: AppTab) -> some View {
        let selected = tab == selection
        return Button { onPick(.tab(tab)) } label: {
            VStack(spacing: 2.scaled) {
                Image(systemName: tab.systemImage)
                    .font(.system(size: 22.scaled))
                    .frame(height: 26.scaled)
                Text(LocalizedStringKey(tab.title))
                    .font(TetsubiType.navLabel)
                    .lineLimit(1)
                    .minimumScaleFactor(0.8)
            }
            .foregroundStyle(selected ? TetsubiColors.blue : TetsubiColors.textSecondary)
            .frame(width: 64.scaled, height: 56.scaled)
            .background(selected ? TetsubiColors.blueTint : Color.clear,
                        in: RoundedRectangle(cornerRadius: Radii.card))
            .contentShape(RoundedRectangle(cornerRadius: Radii.card))
        }
        .buttonStyle(.plain)
        .accessibilityLabel(Text(LocalizedStringKey(tab.title)))
        .accessibilityAddTraits(selected ? [.isSelected] : [])
    }
}

private extension View {
    /// The surface colour with a hairline down the content's side.
    func shellNavigationSurface() -> some View {
        self
            .background(TetsubiColors.surface)
            .overlay(alignment: .trailing) {
                Rectangle().fill(TetsubiColors.hairline).frame(width: 0.5)
            }
    }
}
#endif
