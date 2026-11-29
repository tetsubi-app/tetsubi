// MARK: - MacShell — the Mac's navigation shell: one view at every window width

import SwiftUI

/// What the shell puts beside (or under) the tabs (docs/redesign.md section 2).
public enum ShellNavigation: Equatable, Sendable {
    /// Compact: the bottom `CompactTabBar`.
    case bar
    /// Medium: the 80 pt rail.
    case rail
    /// Expanded: the 240 pt sidebar.
    case sidebar
}

/// What the rail and the sidebar can pick: a destination, or a playlist to open.
public enum ShellPick: Hashable, Sendable {
    case tab(AppTab)
    case playlist(JellyfinPlaylist)
}

/// The shell's rules: pure, so they can be tested.
public enum MacShellLogic {
    public static let railWidth: CGFloat = 80
    public static let sidebarWidth: CGFloat = 240

    public static func navigation(for windowClass: WindowWidthClass) -> ShellNavigation {
        switch windowClass {
        case .compact: .bar
        case .medium: .rail
        case .expanded: .sidebar
        }
    }

    /// The width of what sits beside the tabs, before `UIScale`.
    public static func navigationWidth(for windowClass: WindowWidthClass) -> CGFloat {
        switch navigation(for: windowClass) {
        case .bar: 0
        case .rail: railWidth
        case .sidebar: sidebarWidth
        }
    }

    /// How far a page's header bar runs out past the page on each side. The
    /// tabs' column fills the window beside the rail or sidebar, but a page
    /// in it is centred and no wider than `maxContentWidth`; the bar still
    /// spans the column. Nothing until the column is wider than a page.
    public static func headerBarOverflow(windowWidth: CGFloat, navigationWidth: CGFloat,
                                         maxContentWidth: CGFloat = WindowWidthClass.maxContentWidth) -> CGFloat {
        max(0, (windowWidth - navigationWidth - maxContentWidth) / 2)
    }

    /// The tabs to keep built: every tab that has been selected, and the one
    /// selected now. A tab is first built when it is first selected (so launch
    /// loads one page, not five) and then kept, with its pages, scroll
    /// position and typed text.
    public static func alive(_ alive: Set<AppTab>, selected: AppTab) -> Set<AppTab> {
        alive.union([selected])
    }

    /// A pick in the rail or the sidebar. A destination is selected, or popped
    /// to its root when it is already open. A playlist becomes Library's only
    /// page, so picking several, or one twice, never stacks pages.
    public static func apply(_ pick: ShellPick, selection: inout AppTab, paths: inout [AppTab: NavigationPath]) {
        switch pick {
        case .tab(let tab):
            let result = CompactTabBarLogic.tap(tab, current: selection)
            if result.popsToRoot { paths[tab] = NavigationPath() }
            selection = result.selection
        case .playlist(let playlist):
            paths[.library] = NavigationPath([playlist])
            selection = .library
        }
    }
}

#if os(macOS)
/// The Mac's shell. It is the same view at every window width: the rail or
/// sidebar beside the tabs comes and goes with the width, but the tabs keep
/// their place in the view tree, so resizing the window across 600 pt (or
/// 1024) rebuilds nothing. The system's sidebar `TabView` can't do this: its
/// sidebar cannot be hidden in a narrow window.
///
/// Each visited tab stays built in a `ZStack`, with only the selected one
/// visible and usable, so switching tabs keeps their state too. The one mini
/// player is docked under the tabs rather than inside each tab's stack.
struct MacShell<TabContent: View>: View {
    @Binding var selection: AppTab
    @Binding var paths: [AppTab: NavigationPath]
    let playlists: [JellyfinPlaylist]
    let serverName: String
    let online: Bool
    let player: PlayerManager?
    @ViewBuilder let content: (AppTab) -> TabContent

    @Environment(\.windowWidthClass) private var windowClass
    /// The tabs selected so far; see `MacShellLogic.alive`.
    @State private var alive: Set<AppTab> = []

    var body: some View {
        // The tabs are always the last child here, whatever comes before
        // them, so their identity does not depend on the width.
        HStack(spacing: 0) {
            switch MacShellLogic.navigation(for: windowClass) {
            case .bar:
                EmptyView()
            case .rail:
                ShellRail(selection: selection, onPick: pick)
            case .sidebar:
                ShellSidebar(selection: selection, playlists: playlists,
                             serverName: serverName, online: online, onPick: pick)
            }
            VStack(spacing: 0) {
                tabs
                if let player { DockedMiniPlayer(manager: player) }
            }
        }
        .onChange(of: selection, initial: true) { _, selected in
            alive = MacShellLogic.alive(alive, selected: selected)
        }
    }

    private var tabs: some View {
        // The selected tab is counted here as well as in `onChange`, so it is
        // on screen in the same update that selects it.
        let built = MacShellLogic.alive(alive, selected: selection)
        return ZStack {
            ForEach(AppTab.allCases, id: \.self) { tab in
                if built.contains(tab) {
                    content(tab).shellTab(isSelected: tab == selection)
                }
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
    }

    private func pick(_ pick: ShellPick) {
        MacShellLogic.apply(pick, selection: &selection, paths: &paths)
    }
}

private extension View {
    /// A tab kept out of sight is not drawn, clicked, read by VoiceOver or
    /// given the keyboard (disabled controls take no focus), and sits under
    /// the selected one.
    func shellTab(isSelected: Bool) -> some View {
        self
            .opacity(isSelected ? 1 : 0)
            .allowsHitTesting(isSelected)
            .accessibilityHidden(!isSelected)
            .disabled(!isSelected)
            .zIndex(isSelected ? 1 : 0)
            .environment(\.isSelectedTab, isSelected)
    }
}
#endif
